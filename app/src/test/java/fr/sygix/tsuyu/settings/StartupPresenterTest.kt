/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ipc.Preparation
import fr.sygix.tsuyu.persistence.KeyRefreshOutcome
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.persistence.RestartOutcome
import fr.sygix.tsuyu.settings.StartupAction.ASK_AGAIN
import fr.sygix.tsuyu.settings.StartupAction.CANCEL
import fr.sygix.tsuyu.settings.StartupAction.DISABLE
import fr.sygix.tsuyu.settings.StartupAction.ENABLE
import fr.sygix.tsuyu.settings.StartupAction.GO_TO_START
import fr.sygix.tsuyu.settings.StartupAction.OPEN_ANDROID
import fr.sygix.tsuyu.settings.StartupAction.REFRESH
import fr.sygix.tsuyu.settings.StartupAction.RENEW
import fr.sygix.tsuyu.settings.StartupAction.REPAIR
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class StartupPresenterTest {
    private data class Case(
        val state: PersistenceUi,
        val card: StartupCard,
        val actions: List<StartupAction>,
        val focus: StartupAction?,
        val phase: Phase = Phase.RUNNING,
        val paused: Boolean = false,
    )

    private val off = PersistenceUi(loading = false, enabledKnown = true)
    private val ready = off.copy(enabled = true, uid = Preparation.READY, pkg = Preparation.READY)
    private val unsupported = ready.copy(uid = Preparation.UNSUPPORTED, pkg = Preparation.UNSUPPORTED)
    private val cases = listOf(
        Case(off, StartupCard.OFF, listOf(ENABLE), ENABLE),
        Case(PersistenceUi(), StartupCard.CHECKING, emptyList(), null),
        Case(ready.copy(loading = true), StartupCard.CHECKING, listOf(REPAIR, DISABLE), REPAIR),
        Case(off.copy(loading = true), StartupCard.CHECKING, listOf(ENABLE), ENABLE),
        Case(ready, StartupCard.ON, listOf(REPAIR, DISABLE), null),
        Case(ready.copy(outcome = RestartOutcome.RUNNING), StartupCard.RESTARTED, listOf(REPAIR, DISABLE), null),
        Case(ready, StartupCard.PAUSED, listOf(GO_TO_START, DISABLE), null, Phase.STOPPED, true),
        Case(off, StartupCard.PAUSED_OFF, listOf(GO_TO_START), null, Phase.STOPPED, true),
        Case(unsupported, StartupCard.TO_CONFIRM, listOf(REPAIR, DISABLE), REPAIR),
        Case(ready.copy(uid = Preparation.UNKNOWN, pkg = Preparation.UNKNOWN), StartupCard.NOT_CHECKED, listOf(REPAIR, DISABLE), REPAIR, Phase.STOPPED),
        Case(ready.copy(pkg = Preparation.UNKNOWN), StartupCard.UNVERIFIED, listOf(REPAIR, DISABLE), REPAIR),
        Case(ready.copy(outcome = RestartOutcome.AUTHENTICATION), StartupCard.UNVERIFIED, listOf(REPAIR, DISABLE), REPAIR),
        Case(ready.copy(setup = true), StartupCard.UNVERIFIED, listOf(REPAIR, OPEN_ANDROID, DISABLE), REPAIR, Phase.SETUP),
        Case(ready.copy(error = true), StartupCard.UNVERIFIED, listOf(REPAIR, DISABLE), REPAIR),
        Case(off.copy(error = true), StartupCard.FAILED, listOf(REPAIR, OPEN_ANDROID), REPAIR),
        Case(PersistenceUi(loading = false, error = true), StartupCard.UNREAD, listOf(REFRESH), REFRESH),
        Case(off.copy(error = true, unread = true), StartupCard.UNREAD, listOf(REFRESH, ENABLE), REFRESH),
        Case(off.copy(error = true, unread = true), StartupCard.UNREAD, listOf(REFRESH, GO_TO_START), REFRESH, Phase.STOPPED, true),
        Case(ready.copy(error = true, unread = true), StartupCard.UNVERIFIED, listOf(REPAIR, DISABLE), REPAIR),
        Case(off.copy(error = true, settingsError = true), StartupCard.UNAVAILABLE, listOf(REPAIR, OPEN_ANDROID), REPAIR),
        Case(ready.copy(keyRefresh = KeyRefreshOutcome.AUTHORIZATION_REQUIRED), StartupCard.REQUIRED, listOf(RENEW, REPAIR, DISABLE), RENEW),
        Case(ready.copy(keyRefresh = KeyRefreshOutcome.FAILED), StartupCard.RENEWAL_FAILED, listOf(RENEW, REPAIR, DISABLE), RENEW),
        Case(ready.copy(loading = true, renewing = true), StartupCard.ASKING, listOf(CANCEL), CANCEL),
        Case(off.copy(loading = true), StartupCard.ASKING, listOf(ASK_AGAIN, CANCEL), ASK_AGAIN, Phase.AUTHORIZING),
        Case(off.copy(loading = true), StartupCard.STARTING, listOf(CANCEL), CANCEL, Phase.LAUNCHING),
    )

    @Test fun eachStateHasItsCardActionsAndInitialFocus() = cases.forEach { case ->
        val ui = StartupPresenter.present(case.state, StartState(case.phase), case.paused)
        assertEquals("$case", case.card, ui.card)
        assertEquals("$case", case.actions, ui.actions)
        assertEquals("$case", case.focus, ui.focus)
        assertNotEquals("$case", DISABLE, ui.focus)
    }

    @Test fun theExpiryEntryIsAnExistingChoiceOnly() = listOf(
        ready to R.string.settings_expiry_optional,
        ready.copy(expiry = 0) to R.string.settings_expiry_active,
        PersistenceUi() to null,
    ).forEach { (state, value) ->
        assertEquals("$state", value, StartupPresenter.present(state, StartState(Phase.RUNNING), false).expiry)
    }

    @Test fun removingTheExpiryIsNeverTheFirstAction() = listOf(
        Triple(ready.copy(expiry = 604_800_000), false, ExpiryUi(ExpiryCard.CHOOSE, listOf(ExpiryAction.KEEP, ExpiryAction.REMOVE))),
        Triple(ready.copy(expiry = 604_800_000, loading = true), true, ExpiryUi(ExpiryCard.READING, listOf(ExpiryAction.KEEP, ExpiryAction.REMOVE))),
        Triple(ready.copy(expiry = 0), false, ExpiryUi(ExpiryCard.OFF, listOf(ExpiryAction.KEEP))),
        Triple(ready.copy(error = true), true, ExpiryUi(ExpiryCard.UNVERIFIED, listOf(ExpiryAction.REFRESH, ExpiryAction.KEEP))),
        Triple(ready, false, ExpiryUi(ExpiryCard.UNAVAILABLE, listOf(ExpiryAction.REFRESH, ExpiryAction.KEEP))),
        Triple(PersistenceUi(), false, ExpiryUi(ExpiryCard.READING, emptyList())),
    ).forEach { (state, attempted, expected) ->
        val ui = StartupPresenter.expiry(state, attempted)
        assertEquals("$state", expected, ui)
        assertNotEquals("$state", ExpiryAction.REMOVE, ui.actions.firstOrNull())
    }
}
