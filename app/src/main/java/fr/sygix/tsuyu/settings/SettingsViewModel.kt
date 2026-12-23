/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.tsuyu.distribution.UpdateSummary
import fr.sygix.tsuyu.persistence.PersistenceController
import fr.sygix.tsuyu.start.ManualService
import fr.sygix.tsuyu.start.StartCoordinator
import fr.sygix.tsuyu.start.StartRequest
import fr.sygix.tsuyu.start.StopRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal class SettingsViewModel(
    private val coordinator: StartCoordinator,
    private val manual: ManualService,
    private val startup: PersistenceController,
    updates: Flow<UpdateSummary?>,
    work: CoroutineScope,
) : ViewModel() {
    private val starting = StartRequest(work, coordinator::cancel)
    val stopping = StopRequest(manual)

    val ui = combine(manual.state, startup.state, updates, stopping.target) { service, startup, updates, target ->
        SettingsPresenter.present(service.start, service.status, service.pause, service.binder != null, startup, updates, service.confirms(target))
    }.stateIn(viewModelScope, SharingStarted.Eagerly,
        SettingsPresenter.present(coordinator.state.value, manual.status.value, manual.pause.value, false, startup.state.value, null))

    suspend fun watch() {
        manual.refresh()
        startup.refresh()
    }

    fun act(action: ServiceAction) {
        when (action) {
            ServiceAction.STOP -> if (ui.value.stoppable) stopping.ask()
            ServiceAction.START, ServiceAction.RETRY -> starting.launch(manual::start)
            ServiceAction.CHECK -> viewModelScope.launch { watch() }
            ServiceAction.CANCEL -> starting.cancel()
            ServiceAction.ASK_AGAIN -> starting.again(manual::restart)
            ServiceAction.OPEN_ANDROID -> Unit
        }
    }

    fun opensAndroid(action: ServiceAction) =
        action == ServiceAction.OPEN_ANDROID || action == ServiceAction.START && coordinator.state.value.needsSettings

    val developer get() = coordinator.state.value.developer

    fun androidUnavailable() = coordinator.settingsFailed()
}
