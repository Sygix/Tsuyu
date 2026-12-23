/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.theme.AppState
import fr.sygix.tsuyu.update.UpdateAction.CHECK
import fr.sygix.tsuyu.update.UpdateAction.INSTALL
import fr.sygix.tsuyu.update.UpdateAction.OPEN_STARTUP
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdatesPresenterTest {
    private data class Case(
        val state: UpdateUi,
        val card: UpdateCard,
        val actions: List<UpdateAction>,
        val problem: Int? = null,
        val running: Boolean = true,
    )

    private val release = Release("v0.3.0", "0.3.0", 300099, false, "https://example.org/a.apk", 4, "a".repeat(64), "https://example.org/v0.3.0")
    private val none = UpdateUi(installed = "0.2.0", checkedAt = 1, result = UpdateController.UP_TO_DATE)
    private val offered = none.copy(offer = release, result = UpdateController.AVAILABLE)
    private val cases = listOf(
        Case(UpdateUi(installed = "0.2.0"), UpdateCard.NEVER, listOf(CHECK)),
        Case(none, UpdateCard.CURRENT, listOf(CHECK)),
        Case(none.copy(phase = UpdatePhase.CHECKING), UpdateCard.CHECKING, emptyList()),
        Case(none.copy(result = "NETWORK"), UpdateCard.CHECK_FAILED, listOf(CHECK)),
        Case(none.copy(result = "WITHDRAWN"), UpdateCard.FAILED, listOf(CHECK)),
        Case(offered, UpdateCard.AVAILABLE, listOf(INSTALL, CHECK)),
        Case(offered, UpdateCard.STOPPED, listOf(CHECK), running = false),
        Case(offered.copy(result = "NETWORK"), UpdateCard.AVAILABLE, listOf(INSTALL, CHECK), R.string.update_cause_connection),
        Case(offered.copy(result = "TIMEOUT"), UpdateCard.AVAILABLE, listOf(INSTALL, CHECK), R.string.update_cause_timeout),
        Case(offered.copy(result = "LIMITED"), UpdateCard.AVAILABLE, listOf(INSTALL, CHECK), R.string.update_cause_limited),
        Case(offered.copy(result = "NETWORK", phase = UpdatePhase.CHECKING), UpdateCard.CHECKING, emptyList()),
        Case(offered.copy(phase = UpdatePhase.DOWNLOADING), UpdateCard.DOWNLOADING, emptyList()),
        Case(offered.copy(phase = UpdatePhase.INSTALLING), UpdateCard.INSTALLING, emptyList()),
        Case(offered.copy(phase = UpdatePhase.WAITING), UpdateCard.WAITING, listOf(INSTALL, CHECK)),
        Case(offered.copy(result = "INSTALL_UNCONFIRMED"), UpdateCard.UNCONFIRMED, listOf(INSTALL, CHECK)),
        Case(offered.copy(result = "PREPARATION", auto = true), UpdateCard.NEEDS_STARTUP, listOf(OPEN_STARTUP, CHECK)),
        Case(offered.copy(result = "SERVICE", auto = true), UpdateCard.NEEDS_SERVICE, listOf(CHECK), running = false),
    )

    @Test fun eachOutcomeHasItsCardActionsAndSeparateReason() = cases.forEach { case ->
        val ui = UpdatesPresenter.present(case.state, case.running)
        assertEquals("$case", case.card, ui.card)
        assertEquals("$case", case.actions, ui.actions)
        assertEquals("$case", case.problem, ui.problem)
        assertEquals("$case", case.card != UpdateCard.INSTALLING, ui.switchable)
    }

    @Test fun theNotesFollowTheOfferedVersionThenTheCheckedOne() = listOf(
        offered to release.page,
        none to "https://github.com/Sygix/Tsuyu/releases/tag/v0.2.0",
        UpdateUi(installed = "0.2.0") to null,
    ).forEach { (state, notes) -> assertEquals(notes, UpdatesPresenter.present(state, true).notes) }

    @Test fun theTileSaysTheLastResult() = listOf(
        none to (R.string.update_tile_current to AppState.Working),
        offered to (R.string.update_available_title to AppState.Working),
        offered.copy(result = "NETWORK") to (R.string.update_available_title to AppState.ActionFailed),
        offered.copy(result = "PREPARATION", auto = true) to (R.string.update_tile_blocked to AppState.UpdateBlocked),
    ).forEach { (state, expected) ->
        val summary = UpdatesPresenter.summary(state)
        assertEquals("$state", expected, summary.text to summary.state)
    }
}
