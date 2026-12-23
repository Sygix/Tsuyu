/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.setup

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.start.ManualService
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartCoordinator
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

internal class SetupViewModel(
    private val coordinator: StartCoordinator,
    private val manual: ManualService,
    private val persistence: StateFlow<PersistenceUi>,
    private val authorizedBefore: suspend () -> Boolean,
    private val recovered: suspend () -> Unit,
    private val enableRestart: suspend () -> Unit,
) : ViewModel() {
    private val position = MutableStateFlow(SetupPosition())
    private val caller = MutableStateFlow<String?>(null)
    private var startup: Job? = null
    private var work: Job? = null

    val ui = combine(coordinator.state, position, persistence, caller, SetupPresenter::present)
        .stateIn(viewModelScope, SharingStarted.Eagerly, SetupPresenter.present(coordinator.state.value, position.value, persistence.value))

    init {
        viewModelScope.launch {
            coordinator.state.collect { state ->
                if (position.value.place != SetupPlace.STEPS) return@collect
                position.update { it.copy(planned = SetupPresenter.planned(state, it)) }
                startWhenReady()
            }
        }
    }

    fun caller(label: String?) { caller.value = label }

    fun settingsUnavailable() = coordinator.settingsFailed()

    fun act(action: SetupAction) {
        when (action) {
            SetupAction.BEGIN -> begin()
            SetupAction.UNDERSTOOD -> {
                position.update { it.copy(understood = true) }
                start()
            }
            SetupAction.ASK_AGAIN -> viewModelScope.launch {
                startup?.cancelAndJoin()
                coordinator.cancelAndJoin()
                start()
            }
            SetupAction.CANCEL -> cancel()
            SetupAction.RETRY -> retry()
            SetupAction.ENABLE_RESTART -> prepareRestart()
            SetupAction.SETTINGS, SetupAction.SHOW_REQUEST, SetupAction.LATER, SetupAction.HOME, SetupAction.RETURN -> Unit
        }
    }

    fun back(): Boolean {
        val current = position.value
        val state = coordinator.state.value
        when (SetupPresenter.back(state, current)) {
            SetupBack.LEAVES -> return false
            SetupBack.CANCELS -> cancel()
            SetupBack.PREVIOUS -> if (current.place == SetupPlace.STEPS) position.value = SetupPresenter.previous(state, current)
        }
        return true
    }

    private fun begin() {
        if (work?.isActive == true) return
        work = viewModelScope.launch {
            val begun = SetupPosition(SetupPlace.STEPS, authorizedBefore = readAuthorizedBefore())
            position.value = begun.copy(planned = SetupPresenter.planned(coordinator.state.value, begun))
            startWhenReady()
        }
    }

    private suspend fun readAuthorizedBefore() = try { withTimeout(READ_TIMEOUT_MS) { authorizedBefore() } } catch (failure: Exception) {
        currentCoroutineContext().ensureActive()
        Log.e("Tsuyu", "Earlier authorization unreadable", failure)
        false
    }

    private fun startWhenReady() {
        if (SetupPresenter.mayStart(coordinator.state.value, position.value)) start()
    }

    private fun start() {
        if (startup?.isActive == true) return
        position.update { it.copy(starting = true, interrupted = false) }
        startup = viewModelScope.launch {
            try {
                if (manual.start()) {
                    recovered()
                    position.update { it.copy(place = if (persistence.value.enabled) SetupPlace.DONE else SetupPlace.READY) }
                } else if (coordinator.state.value.phase == Phase.RUNNING) {
                    position.update { it.copy(interrupted = true) }
                }
            } finally { position.update { it.copy(starting = false) } }
        }
    }

    private fun cancel() {
        position.update { it.copy(interrupted = true) }
        coordinator.cancel()
        startup?.cancel()
    }

    private fun retry() {
        val current = position.value
        when {
            current.place == SetupPlace.RESTART_FAILED -> prepareRestart()
            current.understood || current.authorizedBefore || coordinator.state.value.phase == Phase.RUNNING -> start()
            else -> viewModelScope.launch { coordinator.refresh(clearStartFailure = true) }
        }
    }

    private fun prepareRestart() {
        if (work?.isActive == true) return
        position.update { it.copy(place = SetupPlace.PREPARING_RESTART) }
        work = viewModelScope.launch {
            enableRestart()
            val prepared = persistence.value.run { enabled && !error }
            position.update { it.copy(place = if (prepared) SetupPlace.DONE else SetupPlace.RESTART_FAILED) }
        }
    }

    private companion object { const val READ_TIMEOUT_MS = 5_000L }
}
