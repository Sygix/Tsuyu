/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.setup

import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ipc.Preparation
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.setup.SetupAction.*
import fr.sygix.tsuyu.start.Debugging
import fr.sygix.tsuyu.start.Failure
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupPresenterTest {
    private val steps = SetupPosition(SetupPlace.STEPS)
    private val understood = steps.copy(understood = true)

    private fun state(phase: Phase, debugging: Debugging = Debugging.ENABLED, developer: Boolean = true, failure: Failure? = null) =
        StartState(phase, developer, debugging, failure)

    private fun present(state: StartState, position: SetupPosition, persistence: PersistenceUi = PersistenceUi(), caller: String? = null) =
        SetupPresenter.present(state, position, persistence, caller)

    private fun planned(state: StartState, position: SetupPosition = steps) = position.copy(planned = SetupPresenter.planned(state, position))

    @Test fun eachStatePutsItsMainActionFirst() {
        val ready = state(Phase.STOPPED)
        val cases = listOf(
            Triple(ready, SetupPosition(), SetupPage.WELCOME to listOf(BEGIN)),
            Triple(state(Phase.CHECKING, Debugging.UNKNOWN), steps, SetupPage.CHECKING to emptyList()),
            Triple(state(Phase.SETUP, Debugging.DISABLED, developer = false), steps, SetupPage.DEVELOPER to listOf(SETTINGS)),
            Triple(state(Phase.SETUP, Debugging.DISABLED), steps, SetupPage.DEBUGGING to listOf(SETTINGS)),
            Triple(state(Phase.SETUP, Debugging.UNKNOWN), steps, SetupPage.DEBUGGING_UNKNOWN to listOf(SETTINGS)),
            Triple(ready, steps, SetupPage.HELP to listOf(UNDERSTOOD)),
            Triple(ready, understood.copy(starting = true), SetupPage.STARTING to listOf(CANCEL)),
            Triple(state(Phase.CONNECTING), understood.copy(starting = true), SetupPage.STARTING to listOf(CANCEL)),
            Triple(state(Phase.AUTHORIZING), understood.copy(starting = true), SetupPage.WAITING to listOf(ASK_AGAIN, CANCEL, SHOW_REQUEST)),
            Triple(state(Phase.LAUNCHING), understood.copy(starting = true), SetupPage.STARTING to listOf(CANCEL)),
            Triple(ready, understood.copy(interrupted = true), SetupPage.AUTHORIZE_AGAIN to listOf(ASK_AGAIN)),
            Triple(state(Phase.RUNNING), understood.copy(interrupted = true), SetupPage.START_FAILED to listOf(RETRY)),
            Triple(state(Phase.RUNNING), understood.copy(place = SetupPlace.READY), SetupPage.READY to listOf(ENABLE_RESTART, LATER)),
            Triple(state(Phase.RUNNING), understood.copy(place = SetupPlace.PREPARING_RESTART), SetupPage.PREPARING_RESTART to emptyList()),
            Triple(state(Phase.RUNNING), understood.copy(place = SetupPlace.RESTART_FAILED), SetupPage.RESTART_FAILED to listOf(RETRY, LATER)),
            Triple(state(Phase.RUNNING), understood.copy(place = SetupPlace.DONE), SetupPage.DONE to listOf(HOME)),
        )
        for ((state, position, expected) in cases) {
            val ui = present(state, position)
            assertEquals("$state $position", expected, ui.page to ui.actions)
            assertEquals("$state $position", expected.second.firstOrNull(), ui.focus)
        }
    }

    @Test fun eachFailureNamesItsCauseAndOffersARetry() {
        val pages = Failure.entries.associateWith { present(state(Phase.ERROR, failure = it), understood) }
        assertEquals(mapOf(
            Failure.SETTINGS to SetupPage.SETTINGS_UNAVAILABLE,
            Failure.ENDPOINT to SetupPage.DEBUGGING_MISSING,
            Failure.UNSUPPORTED to SetupPage.DEBUGGING_MISSING,
            Failure.KEY to SetupPage.PREPARATION_FAILED,
            Failure.AUTHENTICATION to SetupPage.REFUSED,
            Failure.TIMEOUT to SetupPage.TIMED_OUT,
            Failure.LAUNCH to SetupPage.START_FAILED,
            Failure.BUSY to SetupPage.BUSY,
        ), pages.mapValues { it.value.page })
        assertEquals(SETTINGS, pages.getValue(Failure.SETTINGS).focus)
        assertEquals(ASK_AGAIN, pages.getValue(Failure.AUTHENTICATION).focus)
        assertEquals(setOf(RETRY), (pages - setOf(Failure.SETTINGS, Failure.AUTHENTICATION)).values.map { it.focus }.toSet())
    }

    @Test fun aSettingsCheckThatTimesOutIsShownBeforeTheHelp() {
        assertEquals(SetupPage.TIMED_OUT, present(state(Phase.ERROR, Debugging.UNKNOWN, failure = Failure.TIMEOUT), steps).page)
    }

    @Test fun theCounterOnlyCountsTheStepsShown() {
        val nothingEnabled = planned(state(Phase.SETUP, Debugging.DISABLED, developer = false))
        val onlyDebugging = planned(state(Phase.SETUP, Debugging.DISABLED))
        val authorization = planned(state(Phase.STOPPED))
        val known = steps.copy(authorizedBefore = true)
        fun progress(state: StartState, position: SetupPosition) = present(state, position).progress
        assertEquals(SetupProgress(1, 4), progress(state(Phase.SETUP, Debugging.DISABLED, developer = false), nothingEnabled))
        assertEquals(SetupProgress(2, 4), progress(state(Phase.SETUP, Debugging.DISABLED), nothingEnabled))
        assertEquals(SetupProgress(3, 4), progress(state(Phase.STOPPED), nothingEnabled))
        assertEquals(SetupProgress(3, 4), progress(state(Phase.CONNECTING), nothingEnabled.copy(understood = true)))
        assertEquals(SetupProgress(3, 4), progress(state(Phase.AUTHORIZING), nothingEnabled.copy(understood = true)))
        assertEquals(SetupProgress(4, 4), progress(state(Phase.LAUNCHING), nothingEnabled.copy(understood = true)))
        assertEquals(SetupProgress(4, 4), progress(state(Phase.RUNNING), nothingEnabled.copy(place = SetupPlace.READY)))
        assertEquals(SetupProgress(1, 3), progress(state(Phase.SETUP, Debugging.DISABLED), onlyDebugging))
        assertEquals(SetupProgress(1, 2), progress(state(Phase.STOPPED), authorization))
        assertEquals(SetupProgress(1, 1), progress(state(Phase.CONNECTING), planned(state(Phase.STOPPED), known)))
        assertEquals(SetupProgress(1, 2), progress(state(Phase.AUTHORIZING), planned(state(Phase.AUTHORIZING), known)))
        assertNull(progress(state(Phase.STOPPED), SetupPosition()))
        assertNull(progress(state(Phase.RUNNING), nothingEnabled.copy(place = SetupPlace.DONE)))
    }

    @Test fun onlyARecordedAuthorizationSkipsTheHelpAndSaysThatAndroidAsksAgain() {
        val known = steps.copy(authorizedBefore = true)
        assertFalse(SetupPresenter.mayStart(state(Phase.STOPPED), steps))
        assertTrue(SetupPresenter.mayStart(state(Phase.STOPPED), known))
        assertTrue(present(state(Phase.AUTHORIZING), known.copy(starting = true)).askedAgain)
        assertFalse(present(state(Phase.LAUNCHING), known.copy(starting = true)).askedAgain)
        assertFalse(present(state(Phase.AUTHORIZING), understood.copy(starting = true)).askedAgain)
    }

    @Test fun waitingForAndroidSaysThatItsWindowMayBeBehindTsuyu() {
        val ui = present(state(Phase.AUTHORIZING), understood)
        assertEquals(R.string.first_launch_waiting_note, ui.page.note)
        assertTrue(SHOW_REQUEST in ui.actions)
        assertEquals(ASK_AGAIN, ui.focus)
    }

    @Test fun backReachesTheHelpWhenItWasShownThenTheWelcome() {
        val stopped = state(Phase.STOPPED)
        val refused = state(Phase.ERROR, failure = Failure.AUTHENTICATION)
        for (state in listOf(stopped, refused)) {
            val help = SetupPresenter.previous(state, understood.copy(interrupted = true))
            assertEquals(SetupPage.HELP, present(state, help).page)
            assertEquals(SetupPosition(), SetupPresenter.previous(state, help))
            assertEquals(SetupPosition(), SetupPresenter.previous(state, steps.copy(authorizedBefore = true, interrupted = true)))
        }
        assertEquals(SetupPosition(), SetupPresenter.previous(state(Phase.SETUP, Debugging.DISABLED), understood))
    }

    @Test fun theLastStepReturnsToTheOpeningApplicationAndOnlyPromisesWhatWasVerified() {
        val done = understood.copy(place = SetupPlace.DONE)
        val running = state(Phase.RUNNING)
        assertEquals(listOf(RETURN) to "SygixOs", present(running, done, caller = "SygixOs").run { actions to caller })
        assertEquals(listOf(ENABLE_RESTART, LATER) to null, present(running, done.copy(place = SetupPlace.READY), caller = "SygixOs").run { actions to caller })
        val unsupported = PersistenceUi(uid = Preparation.UNSUPPORTED, pkg = Preparation.UNSUPPORTED)
        assertEquals(SetupPage.DONE_UNCONFIRMED, present(running, done, unsupported).page)
    }
}
