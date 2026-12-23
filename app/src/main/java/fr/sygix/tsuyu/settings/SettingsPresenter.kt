/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.distribution.UpdateSummary
import fr.sygix.tsuyu.persistence.ManualPause
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.start.Failure
import fr.sygix.tsuyu.start.ManualServiceStatus
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.ServiceStep
import fr.sygix.tsuyu.start.StartState
import fr.sygix.tsuyu.start.serviceStep

internal object SettingsPresenter {
    fun present(
        start: StartState,
        manual: ManualServiceStatus,
        pause: ManualPause,
        connected: Boolean,
        startup: PersistenceUi,
        updates: UpdateSummary?,
        confirming: Boolean = false,
    ): SettingsUi {
        val paused = pause == ManualPause.ACTIVE
        val service = service(serviceStep(start, manual, paused, connected), start.failure)
        val card = StartupPresenter.card(startup, start, paused)
        val stoppable = connected && start.phase == Phase.RUNNING && service != ServiceState.STOPPING
        return SettingsUi(
            service = service,
            value = if (service == ServiceState.FAILED) cause(start.failure) else service.value,
            actions = service.actions.filter { it != ServiceAction.STOP || stoppable },
            startup = card,
            startupValue = when {
                card == StartupCard.PAUSED && startup.enabled -> R.string.settings_state_paused
                else -> card.tile
            },
            updates = updates,
            stoppable = stoppable,
            confirming = confirming && stoppable,
        )
    }

    private fun service(step: ServiceStep, failure: Failure?): ServiceState = when (step) {
        ServiceStep.STOPPING -> ServiceState.STOPPING
        ServiceStep.STOP_UNVERIFIED -> ServiceState.STOP_UNCONFIRMED
        ServiceStep.PAUSE_UNSAVED -> ServiceState.PAUSE_UNSAVED
        ServiceStep.RUNNING -> ServiceState.RUNNING
        ServiceStep.RESUME_FAILED -> ServiceState.RESUME_FAILED
        ServiceStep.AUTHORIZING -> ServiceState.ASKING
        ServiceStep.STARTING -> ServiceState.STARTING
        ServiceStep.CHECKING -> ServiceState.CHECKING
        ServiceStep.FAILED -> if (failure == Failure.SETTINGS) ServiceState.UNAVAILABLE else ServiceState.FAILED
        ServiceStep.PAUSED -> ServiceState.PAUSED
        ServiceStep.NO_DEBUGGING -> ServiceState.DEBUGGING
        ServiceStep.STOPPED -> ServiceState.STOPPED
    }

    private fun cause(failure: Failure?): Int = when (failure) {
        Failure.SETTINGS -> R.string.settings_cause_settings
        Failure.ENDPOINT, Failure.UNSUPPORTED -> R.string.settings_cause_endpoint
        Failure.KEY -> R.string.settings_cause_key
        Failure.AUTHENTICATION -> R.string.settings_cause_refused
        Failure.TIMEOUT -> R.string.settings_cause_timeout
        Failure.BUSY -> R.string.settings_cause_busy
        Failure.LAUNCH, null -> R.string.settings_cause_launch
    }
}
