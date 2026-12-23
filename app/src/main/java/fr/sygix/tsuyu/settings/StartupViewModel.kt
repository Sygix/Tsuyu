/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.tsuyu.persistence.ManualPause
import fr.sygix.tsuyu.persistence.PersistenceController
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal class StartupViewModel(private val controller: PersistenceController) : ViewModel() {
    private var renewal: Job? = null

    val ui = combine(controller.state, controller.startState, controller.pause) { state, start, pause ->
        StartupPresenter.present(state, start, pause == ManualPause.ACTIVE)
    }.stateIn(viewModelScope, SharingStarted.Eagerly,
        StartupPresenter.present(controller.state.value, controller.startState.value, controller.pause.value == ManualPause.ACTIVE))

    suspend fun watch() = controller.refresh()

    fun act(action: StartupAction) {
        when (action) {
            StartupAction.CANCEL -> {
                renewal?.cancel()
                controller.cancelStart()
            }
            StartupAction.ASK_AGAIN -> viewModelScope.launch { controller.retryAuthorization() }
            StartupAction.RENEW -> settled { renewal = viewModelScope.launch { controller.renewAuthorization() } }
            StartupAction.REPAIR, StartupAction.ENABLE -> settled { viewModelScope.launch { controller.enable() } }
            StartupAction.DISABLE -> settled { viewModelScope.launch { controller.disable() } }
            StartupAction.GO_TO_START, StartupAction.OPEN_ANDROID -> Unit
        }
    }

    val developer get() = controller.startState.value.developer

    fun androidUnavailable() = controller.settingsFailed()

    private fun settled(operation: () -> Unit) {
        if (!controller.state.value.loading) operation()
    }
}

internal class ExpiryViewModel(private val controller: PersistenceController) : ViewModel() {
    private val attempted = MutableStateFlow(false)

    val ui = combine(controller.state, attempted, StartupPresenter::expiry)
        .stateIn(viewModelScope, SharingStarted.Eagerly, StartupPresenter.expiry(controller.state.value, false))

    suspend fun watch() = controller.refresh()

    fun act(action: ExpiryAction) {
        if (controller.state.value.loading) return
        when (action) {
            ExpiryAction.REMOVE -> {
                attempted.value = true
                viewModelScope.launch { controller.disableExpiry() }
            }
            ExpiryAction.REFRESH -> viewModelScope.launch { controller.refresh(showProgress = true) }
            ExpiryAction.KEEP -> Unit
        }
    }
}
