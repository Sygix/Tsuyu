/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ipc.Preparation
import fr.sygix.tsuyu.persistence.ManualPause
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.start.Failure
import fr.sygix.tsuyu.start.ManualServiceStatus
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsPresenterTest {
    private data class Case(
        val start: StartState,
        val manual: ManualServiceStatus,
        val pause: ManualPause,
        val connected: Boolean,
        val service: ServiceState,
        val value: Int,
        val actions: List<ServiceAction>,
    )

    private val idle = ManualServiceStatus.IDLE
    private val on = ManualPause.INACTIVE
    private val cases = listOf(
        Case(StartState(Phase.RUNNING), idle, on, true, ServiceState.RUNNING, R.string.settings_state_active, listOf(ServiceAction.STOP)),
        Case(StartState(Phase.RUNNING), idle, on, false, ServiceState.RUNNING, R.string.settings_state_active, emptyList()),
        Case(StartState(Phase.RUNNING), idle, ManualPause.ACTIVE, true, ServiceState.RESUME_FAILED, R.string.settings_state_active,
            listOf(ServiceAction.RETRY, ServiceAction.STOP)),
        Case(StartState(Phase.RUNNING), ManualServiceStatus.RESUME_FAILED, on, true, ServiceState.RESUME_FAILED, R.string.settings_state_active,
            listOf(ServiceAction.RETRY, ServiceAction.STOP)),
        Case(StartState(Phase.RUNNING), ManualServiceStatus.STOPPING, on, true, ServiceState.STOPPING, R.string.settings_state_stopping, emptyList()),
        Case(StartState(Phase.RUNNING), ManualServiceStatus.SHUTDOWN_UNVERIFIED, ManualPause.ACTIVE, true, ServiceState.STOP_UNCONFIRMED,
            R.string.settings_state_unknown, listOf(ServiceAction.CHECK, ServiceAction.STOP)),
        Case(StartState(Phase.STOPPED), ManualServiceStatus.SHUTDOWN_UNVERIFIED, ManualPause.ACTIVE, false, ServiceState.STOP_UNCONFIRMED,
            R.string.settings_state_unknown, listOf(ServiceAction.CHECK)),
        Case(StartState(Phase.RUNNING), ManualServiceStatus.SAVE_FAILED, on, true, ServiceState.PAUSE_UNSAVED,
            R.string.settings_state_unknown, listOf(ServiceAction.CHECK, ServiceAction.STOP)),
        Case(StartState(Phase.STOPPED), idle, ManualPause.ACTIVE, false, ServiceState.PAUSED, R.string.settings_state_paused, listOf(ServiceAction.START)),
        Case(StartState(Phase.STOPPED), idle, on, false, ServiceState.STOPPED, R.string.settings_state_stopped, listOf(ServiceAction.START)),
        Case(StartState(Phase.CONNECTING), idle, on, false, ServiceState.STARTING, R.string.settings_state_starting, listOf(ServiceAction.CANCEL)),
        Case(StartState(Phase.AUTHORIZING), idle, ManualPause.ACTIVE, false, ServiceState.ASKING, R.string.settings_state_starting,
            listOf(ServiceAction.ASK_AGAIN, ServiceAction.CANCEL)),
        Case(StartState(Phase.SETUP), idle, ManualPause.ACTIVE, false, ServiceState.PAUSED, R.string.settings_state_paused, listOf(ServiceAction.START)),
        Case(StartState(Phase.RUNNING), ManualServiceStatus.STARTING, ManualPause.ACTIVE, true, ServiceState.STARTING, R.string.settings_state_starting,
            listOf(ServiceAction.CANCEL)),
        Case(StartState(Phase.SETUP), idle, on, false, ServiceState.DEBUGGING, R.string.settings_state_stopped, listOf(ServiceAction.OPEN_ANDROID)),
        Case(StartState(Phase.ERROR, failure = Failure.SETTINGS), idle, on, false, ServiceState.UNAVAILABLE, R.string.settings_cause_settings,
            listOf(ServiceAction.OPEN_ANDROID)),
        Case(StartState(Phase.ERROR, failure = Failure.AUTHENTICATION), idle, on, false, ServiceState.FAILED, R.string.settings_cause_refused,
            listOf(ServiceAction.RETRY)),
    )

    @Test fun eachServiceStateHasItsCardCauseAndActions() = cases.forEach { case ->
        val ui = present(case)
        assertEquals("$case", case.service, ui.service)
        assertEquals("$case", case.value, ui.value)
        assertEquals("$case", case.actions, ui.actions)
    }

    @Test fun aStopIsConfirmedOnlyWhileAVerifiedServerCanBeStopped() {
        cases.forEach { case ->
            assertEquals("$case", case.connected && case.start.phase == Phase.RUNNING && case.manual != ManualServiceStatus.STOPPING,
                present(case, confirming = true).confirming)
        }
        assertFalse(present(cases.first()).confirming)
        assertTrue(present(cases.first()).stoppable)
    }

    @Test fun detailsNamesWhatTsuyuChangedAndThePause() {
        val ready = PersistenceUi(enabled = true, enabledKnown = true, loading = false, uid = Preparation.READY, pkg = Preparation.READY)
        listOf(
            Triple(ready, on, R.string.settings_startup_on),
            Triple(ready.copy(uid = Preparation.UNSUPPORTED, pkg = Preparation.UNSUPPORTED), on, R.string.settings_startup_to_confirm),
            Triple(ready, ManualPause.ACTIVE, R.string.settings_state_paused),
            Triple(ready.copy(enabled = false), ManualPause.ACTIVE, R.string.settings_startup_off),
            Triple(ready.copy(enabled = false), on, R.string.settings_startup_off),
        ).forEach { (startup, pause, value) ->
            assertEquals("$startup $pause", value, SettingsPresenter.present(StartState(Phase.STOPPED), idle, pause, false, startup, null).startupValue)
        }
    }

    private fun present(case: Case, confirming: Boolean = false) =
        SettingsPresenter.present(case.start, case.manual, case.pause, case.connected, PersistenceUi(), null, confirming)
}
