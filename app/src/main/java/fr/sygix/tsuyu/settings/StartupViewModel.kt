/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.tsuyu.persistence.ManualPause
import fr.sygix.tsuyu.persistence.PersistenceController
import fr.sygix.tsuyu.start.StartCoordinator
import fr.sygix.tsuyu.start.StartRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal class StartupViewModel(val controller: PersistenceController, private val coordinator: StartCoordinator) : ViewModel() {
    private val operation = StartRequest(viewModelScope, coordinator::cancel)

    val ui = combine(controller.state, coordinator.state, controller.pause) { state, start, pause ->
        StartupPresenter.present(state, start, pause == ManualPause.ACTIVE)
    }.stateIn(viewModelScope, SharingStarted.Eagerly,
        StartupPresenter.present(controller.state.value, coordinator.state.value, controller.pause.value == ManualPause.ACTIVE))

    fun act(action: StartupAction) {
        when (action) {
            StartupAction.CANCEL -> operation.cancel()
            StartupAction.ASK_AGAIN -> operation.again(controller::retryAuthorization)
            StartupAction.RENEW -> once { controller.renewAuthorization() }
            StartupAction.REPAIR, StartupAction.ENABLE -> once { controller.enable() }
            StartupAction.DISABLE -> once { controller.disable() }
            StartupAction.REFRESH -> once { controller.refresh(showProgress = true) }
            StartupAction.GO_TO_START, StartupAction.OPEN_ANDROID -> Unit
        }
    }

    val developer get() = coordinator.state.value.developer

    private fun once(work: suspend () -> Unit) {
        if (!controller.state.value.loading) operation.launch(work)
    }
}

internal class ExpiryViewModel(val controller: PersistenceController) : ViewModel() {
    private val attempted = MutableStateFlow(false)
    private var operation: Job? = null

    val ui = combine(controller.state, attempted, StartupPresenter::expiry)
        .stateIn(viewModelScope, SharingStarted.Eagerly, StartupPresenter.expiry(controller.state.value, false))

    fun act(action: ExpiryAction) {
        if (controller.state.value.loading || operation?.isActive == true) return
        when (action) {
            ExpiryAction.REMOVE -> {
                attempted.value = true
                operation = viewModelScope.launch { controller.disableExpiry() }
            }
            ExpiryAction.REFRESH -> operation = viewModelScope.launch { controller.refresh(showProgress = true) }
            ExpiryAction.KEEP -> Unit
        }
    }
}
