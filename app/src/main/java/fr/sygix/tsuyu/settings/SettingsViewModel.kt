/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.tsuyu.distribution.UpdateSummary
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.persistence.ManualPause
import fr.sygix.tsuyu.persistence.PersistenceController
import fr.sygix.tsuyu.start.ManualService
import fr.sygix.tsuyu.start.ManualServiceStatus
import fr.sygix.tsuyu.start.StartCoordinator
import fr.sygix.tsuyu.start.StartState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal class SettingsViewModel(
    private val coordinator: StartCoordinator,
    private val manual: ManualService,
    private val startup: PersistenceController,
    updates: Flow<UpdateSummary?>,
    private val work: CoroutineScope,
) : ViewModel() {
    private val confirmation = MutableStateFlow<ITsuyuServer?>(null)
    private var starting: Job? = null

    private val service = combine(coordinator.state, manual.status, manual.pause, manual.server, ::Service)

    val ui = combine(service, startup.state, updates, confirmation) { service, startup, updates, target ->
        val server = service.server?.asBinder()?.takeIf { it.isBinderAlive }
        SettingsPresenter.present(
            service.start, service.status, service.pause, server != null, startup, updates,
            confirming = server != null && target?.asBinder() == server,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly,
        SettingsPresenter.present(coordinator.state.value, manual.status.value, manual.pause.value, false, startup.state.value, null))

    suspend fun watch() {
        manual.refresh()
        startup.refresh()
    }

    fun act(action: ServiceAction) {
        when (action) {
            ServiceAction.STOP -> if (ui.value.stoppable) confirmation.value = manual.server.value
            ServiceAction.START, ServiceAction.RETRY -> start()
            ServiceAction.CHECK -> viewModelScope.launch { watch() }
            ServiceAction.CANCEL -> cancel()
            ServiceAction.ASK_AGAIN -> {
                val previous = starting
                cancel()
                starting = work.launch {
                    previous?.join()
                    if (manual.restart()) startup.recovered()
                }
            }
            ServiceAction.OPEN_ANDROID -> Unit
        }
    }

    fun keepRunning() { confirmation.value = null }

    fun confirmStop() {
        val target = confirmation.value ?: return
        confirmation.value = null
        manual.stop(target)
    }

    val developer get() = coordinator.state.value.developer

    fun androidUnavailable() = coordinator.settingsFailed()

    private fun cancel() {
        coordinator.cancel()
        starting?.cancel()
    }

    private fun start() {
        if (starting?.isActive == true) return
        starting = work.launch { if (manual.start()) startup.recovered() }
    }

    private data class Service(
        val start: StartState,
        val status: ManualServiceStatus,
        val pause: ManualPause,
        val server: ITsuyuServer?,
    )
}
