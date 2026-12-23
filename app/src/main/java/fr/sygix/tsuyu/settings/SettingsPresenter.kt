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
import fr.sygix.tsuyu.start.StartState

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
        val service = service(start, manual, paused, connected)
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

    private fun service(start: StartState, manual: ManualServiceStatus, paused: Boolean, connected: Boolean): ServiceState = when {
        manual == ManualServiceStatus.STOPPING -> ServiceState.STOPPING
        manual == ManualServiceStatus.SHUTDOWN_UNVERIFIED -> ServiceState.STOP_UNCONFIRMED
        manual == ManualServiceStatus.SAVE_FAILED -> ServiceState.PAUSE_UNSAVED
        start.phase == Phase.RUNNING ->
            if (connected && (paused || manual == ManualServiceStatus.RESUME_FAILED)) ServiceState.RESUME_FAILED else ServiceState.RUNNING
        start.phase == Phase.AUTHORIZING -> ServiceState.ASKING
        start.phase == Phase.CONNECTING || start.phase == Phase.LAUNCHING -> ServiceState.STARTING
        start.phase == Phase.ERROR -> if (start.failure == Failure.SETTINGS) ServiceState.UNAVAILABLE else ServiceState.FAILED
        start.phase == Phase.SETUP -> ServiceState.DEBUGGING
        start.phase == Phase.CHECKING -> ServiceState.CHECKING
        paused -> ServiceState.PAUSED
        else -> ServiceState.STOPPED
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
