/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.home

import fr.sygix.tsuyu.LostSetting
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.applications.ClientGroup
import fr.sygix.tsuyu.applications.ClientsState
import fr.sygix.tsuyu.distribution.UpdateStatus
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.Preparation
import fr.sygix.tsuyu.persistence.KeyRefreshOutcome
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.persistence.RestartOutcome
import fr.sygix.tsuyu.persistence.RestartRecord
import fr.sygix.tsuyu.persistence.StoredPersistence
import fr.sygix.tsuyu.start.Failure
import fr.sygix.tsuyu.start.ManualServiceStatus
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartState
import fr.sygix.tsuyu.ui.theme.MascotMove
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePresenterTest {
    private val used = StoredPersistence(record = RestartRecord(event = "1:boot", outcome = RestartOutcome.RUNNING))
    private val stopped = HomeState(
        start = StartState(Phase.STOPPED), saved = used, persistence = PersistenceUi(loading = false, enabledKnown = true),
    )
    private val running = stopped.copy(start = StartState(Phase.RUNNING), serverAlive = true, clients = clients(group(1)))
    private val automatic = running.copy(
        persistence = running.persistence.copy(enabled = true, uid = Preparation.READY, pkg = Preparation.READY),
    )

    private fun group(uid: Int, consent: DiagnosticConsent = DiagnosticConsent.ALLOWED, lost: Boolean = false) =
        ClientGroup(uid, "app$uid", listOf("App $uid"), consent, connectionLost = lost)
    private fun clients(vararg groups: ClientGroup) = ClientsState.Ready(groups.toList())
    private fun HomeState.at(phase: Phase, failure: Failure? = null) = copy(start = StartState(phase, failure = failure))
    private fun HomeState.persistence(change: PersistenceUi.() -> PersistenceUi) = copy(persistence = persistence.change())
    private fun present(state: HomeState) = HomePresenter.present(state)

    @Test fun eachSituationHasItsMessageAndOneAction() {
        val firstUse = stopped.copy(saved = StoredPersistence())
        val restartFailed = automatic.persistence { copy(outcome = RestartOutcome.TIMEOUT) }.copy(serverAlive = false)
        mapOf(
            HomeState() to HomeHero.CHECKING,
            stopped.persistence { PersistenceUi() } to HomeHero.CHECKING,
            stopped.copy(saved = null) to HomeHero.CHECKING,
            stopped.copy(saved = null).persistence { copy(error = true) } to HomeHero.STOPPED,
            firstUse to HomeHero.CONFIGURE,
            firstUse.at(Phase.SETUP) to HomeHero.CONFIGURE,
            firstUse.at(Phase.ERROR, Failure.AUTHENTICATION) to HomeHero.CONFIGURE,
            firstUse.copy(lost = setOf(LostSetting.STARTUP)) to HomeHero.STOPPED,
            firstUse.copy(saved = StoredPersistence(lostBefore = true)) to HomeHero.STOPPED,
            firstUse.copy(saved = StoredPersistence(keyRefresh = KeyRefreshOutcome.CURRENT)) to HomeHero.STOPPED,
            firstUse.copy(saved = StoredPersistence(keyRefresh = KeyRefreshOutcome.CURRENT)).at(Phase.SETUP) to HomeHero.NO_DEBUGGING,
            firstUse.copy(saved = StoredPersistence(generation = 1)) to HomeHero.STOPPED,
            firstUse.at(Phase.CONNECTING) to HomeHero.STARTING,
            firstUse.at(Phase.AUTHORIZING) to HomeHero.WAITING_FOR_ANDROID,
            firstUse.copy(saved = StoredPersistence(paused = true), paused = true) to HomeHero.PAUSED,
            stopped to HomeHero.STOPPED,
            stopped.at(Phase.LAUNCHING) to HomeHero.STARTING,
            stopped.at(Phase.SETUP) to HomeHero.NO_DEBUGGING,
            stopped.copy(paused = true) to HomeHero.PAUSED,
            stopped.copy(paused = true).at(Phase.SETUP) to HomeHero.PAUSED_NO_DEBUGGING,
            stopped.copy(paused = true).at(Phase.ERROR, Failure.TIMEOUT) to HomeHero.FAILED_TIMEOUT,
            restartFailed.at(Phase.STOPPED) to HomeHero.RESTART_FAILED,
            restartFailed.at(Phase.STOPPED).copy(paused = true) to HomeHero.PAUSED,
            restartFailed.at(Phase.STOPPED).persistence { copy(enabled = false) } to HomeHero.STOPPED,
            stopped.at(Phase.ERROR, Failure.SETTINGS) to HomeHero.FAILED_SETTINGS,
            stopped.at(Phase.ERROR, Failure.ENDPOINT) to HomeHero.FAILED_DEBUGGING,
            stopped.at(Phase.ERROR, Failure.UNSUPPORTED) to HomeHero.FAILED_DEBUGGING,
            stopped.at(Phase.ERROR, Failure.AUTHENTICATION) to HomeHero.FAILED_REFUSED,
            stopped.at(Phase.ERROR, Failure.BUSY) to HomeHero.FAILED_BUSY,
            stopped.at(Phase.ERROR, Failure.LAUNCH) to HomeHero.FAILED_UNCONFIRMED,
            running to HomeHero.RUNNING,
            running.copy(paused = true) to HomeHero.PAUSE_NOT_LIFTED,
            running.copy(paused = true, manual = ManualServiceStatus.STARTING) to HomeHero.STARTING,
            running.copy(manual = ManualServiceStatus.RESUME_FAILED) to HomeHero.PAUSE_NOT_LIFTED,
            running.copy(manual = ManualServiceStatus.STOPPING) to HomeHero.STOPPING,
            running.copy(manual = ManualServiceStatus.SAVE_FAILED) to HomeHero.PAUSE_NOT_SAVED,
            stopped.copy(manual = ManualServiceStatus.SHUTDOWN_UNVERIFIED) to HomeHero.STOP_UNVERIFIED,
            automatic.persistence { copy(keyRefresh = KeyRefreshOutcome.AUTHORIZATION_REQUIRED) } to HomeHero.RENEW,
        ).forEach { (state, hero) ->
            val ui = present(state)
            assertEquals("$state", hero, ui.hero)
            assertEquals("$state", hero.action, ui.action)
            assertEquals("$state", hero == HomeHero.WAITING_FOR_ANDROID, ui.canCancel)
        }
    }

    @Test fun aRunningServiceTellsWhichAccessTheAppsHave() {
        val undecided = clients(group(1, DiagnosticConsent.UNDECIDED))
        mapOf(
            running.copy(clients = ClientsState.Loading) to HomeHero.RUNNING,
            running.copy(clients = clients()) to HomeHero.RUNNING_NOT_ASKED,
            running.copy(clients = undecided) to HomeHero.RUNNING_NOT_ASKED,
            running.copy(clients = clients(group(1, DiagnosticConsent.REFUSED))) to HomeHero.RUNNING_NO_ACCESS,
            running.copy(clients = clients(group(1, DiagnosticConsent.UNDECIDED, lost = true))) to HomeHero.RUNNING_NO_ACCESS,
            running.copy(clients = undecided, lost = setOf(LostSetting.AUTHORIZATIONS)) to HomeHero.RUNNING_ACCESS_LOST,
            running.copy(lost = setOf(LostSetting.AUTHORIZATIONS)) to HomeHero.RUNNING,
            running.copy(compatible = false) to HomeHero.RUNNING_APP_FAILED,
        ).forEach { (state, hero) -> assertEquals("$state", hero, present(state).hero) }
    }

    @Test fun theCallingAppIsOfferedOnlyOnceEverythingIsSettled() {
        val called = automatic.copy(caller = "Player")
        assertEquals(HeroAction.RETURN, present(called).action)
        assertEquals("Player", present(called).caller)
        assertEquals(HeroAction.RETURN, present(running.copy(caller = "Player")).action)
        listOf(
            called.persistence { copy(loading = true) },
            called.persistence { copy(outcome = RestartOutcome.TIMEOUT) },
            called.persistence { copy(uid = Preparation.UNKNOWN) },
            called.at(Phase.STOPPED),
            called.copy(manual = ManualServiceStatus.STOPPING),
            called.copy(paused = true),
        ).forEach { assertNull("$it", present(it).caller) }
    }

    @Test fun focusStartsOnTheHeroThenTheFirstUsefulBlock() = mapOf(
        stopped to HomeFocus.Hero,
        running to HomeFocus.App(1),
        running.copy(caller = "Player") to HomeFocus.Hero,
        running.copy(clients = ClientsState.Loading) to HomeFocus.Apps,
        running.copy(clients = clients()) to HomeFocus.Discover,
        running.copy(clients = ClientsState.Unavailable) to HomeFocus.Discover,
    ).forEach { (state, focus) -> assertEquals("$state", focus, present(state).focus) }

    @Test fun onlyThreeAuthorizedAppsAreShown() {
        val groups = clients(
            group(1), group(2, DiagnosticConsent.REFUSED), group(3, DiagnosticConsent.CONNECTION),
            group(4, DiagnosticConsent.REVOCATION_PENDING), group(5, DiagnosticConsent.UNTIL_STOP), group(6),
        )
        assertEquals(
            HomeApps.Cards(listOf(
                HomeApp(1, "app1", listOf("App 1"), R.string.applications_status_allowed),
                HomeApp(3, "app3", listOf("App 3"), R.string.applications_status_connection),
                HomeApp(5, "app5", listOf("App 5"), R.string.applications_status_until_stop),
            )),
            present(running.copy(clients = groups)).apps,
        )
        mapOf(
            running.copy(clients = clients()) to HomeApps.Message.EMPTY,
            running.copy(clients = ClientsState.Loading) to HomeApps.Message.LOADING,
            running.copy(clients = ClientsState.Unavailable) to HomeApps.Message.UNAVAILABLE,
            running.copy(clients = ClientsState.Stopped) to HomeApps.Message.STOPPED,
            stopped.copy(clients = groups) to HomeApps.Message.STOPPED,
        ).forEach { (state, message) -> assertEquals("$state", message, present(state).apps) }
    }

    @Test fun theBootTileFollowsAutomaticStartup() = mapOf(
        stopped to TileStatus.BOOT_OFF,
        automatic to TileStatus.BOOT_ON,
        automatic.at(Phase.STOPPED).persistence { copy(uid = Preparation.UNKNOWN) } to TileStatus.BOOT_ON,
        automatic.persistence { copy(uid = Preparation.UNSUPPORTED, pkg = Preparation.UNSUPPORTED) } to TileStatus.BOOT_ON,
        automatic.persistence { copy(uid = Preparation.UNKNOWN) } to TileStatus.BOOT_REPAIR,
        automatic.persistence { copy(outcome = RestartOutcome.TIMEOUT) } to TileStatus.BOOT_REPAIR,
        automatic.persistence { copy(keyRefresh = KeyRefreshOutcome.FAILED) } to TileStatus.BOOT_REPAIR,
        automatic.persistence { copy(keyRefresh = KeyRefreshOutcome.AUTHORIZATION_REQUIRED) } to TileStatus.BOOT_AUTHORIZATION,
        stopped.persistence { PersistenceUi() } to TileStatus.BOOT_CHECKING,
        stopped.persistence { PersistenceUi(error = true) } to TileStatus.BOOT_REPAIR,
    ).forEach { (state, status) -> assertEquals("$state", status, present(state).tiles[HomeTile.BOOT]) }

    @Test fun theUpdatesTileExistsOnlyWhereTsuyuUpdatesItself() {
        assertFalse(HomeTile.UPDATES in present(running).tiles)
        mapOf(
            HomeUpdates(UpdateStatus.CURRENT) to TileStatus.UPDATES_CURRENT,
            HomeUpdates(UpdateStatus.UNCHECKED) to TileStatus.UPDATES_UNCHECKED,
            HomeUpdates(UpdateStatus.AVAILABLE) to TileStatus.UPDATES_AVAILABLE,
            HomeUpdates(UpdateStatus.BLOCKED, "0.9.0") to TileStatus.UPDATES_BLOCKED,
            HomeUpdates(UpdateStatus.CURRENT, "0.9.0") to TileStatus.UPDATES_INSTALLED,
        ).forEach { (updates, status) -> assertEquals("$updates", status, present(running.copy(updates = updates)).tiles[HomeTile.UPDATES]) }
    }

    @Test fun thePauseTileFollowsTheService() = mapOf(
        running to TileStatus.SERVICE_ACTIVE,
        running.copy(manual = ManualServiceStatus.STOPPING) to TileStatus.SERVICE_STOPPING,
        stopped.copy(manual = ManualServiceStatus.SHUTDOWN_UNVERIFIED) to TileStatus.SERVICE_UNKNOWN,
        stopped.copy(paused = true) to TileStatus.SERVICE_PAUSED,
        stopped to TileStatus.SERVICE_STOPPED,
        HomeState() to TileStatus.SERVICE_CHECKING,
    ).forEach { (state, status) -> assertEquals("$state", status, present(state).tiles[HomeTile.PAUSE]) }

    @Test fun oneNoticeAtATimeAndTheMostUrgentFirst() {
        val lost = setOf(LostSetting.SOURCES)
        val updated = running.copy(updates = HomeUpdates(installed = "0.9.0"))
        val waiting = updated.copy(lost = lost).at(Phase.AUTHORIZING)
        mapOf(
            running to null,
            updated to HomeNotice.Updated("0.9.0"),
            updated.copy(lost = lost) to HomeNotice.Lost(lost),
            waiting to HomeNotice.AskedAgain,
            waiting.copy(saved = StoredPersistence()) to HomeNotice.Lost(lost),
            waiting.copy(saved = StoredPersistence(lostBefore = true)) to HomeNotice.AskedAgain,
            waiting.copy(saved = StoredPersistence(), lost = setOf(LostSetting.STARTUP)) to HomeNotice.AskedAgain,
        ).forEach { (state, notice) -> assertEquals("$state", notice, present(state).notice) }
        mapOf(
            setOf(LostSetting.AUTHORIZATIONS) to R.string.home_lost_authorizations,
            setOf(LostSetting.STARTUP) to R.string.home_lost_startup,
            lost to R.string.home_lost_sources,
            lost + LostSetting.STARTUP to R.string.home_lost_several,
        ).forEach { (settings, text) -> assertEquals("$settings", text, HomeNotice.Lost(settings).text) }
    }

    @Test fun theMascotReactsOnlyToAPauseOrAVerifiedStart() = mapOf(
        (HomeHero.STOPPING to HomeHero.PAUSED) to MascotMove.FallAsleep,
        (HomeHero.STARTING to HomeHero.RUNNING) to MascotMove.Rejoice,
        (HomeHero.WAITING_FOR_ANDROID to HomeHero.RUNNING_NOT_ASKED) to MascotMove.Rejoice,
        (HomeHero.CHECKING to HomeHero.RUNNING) to null,
        (HomeHero.CHECKING to HomeHero.PAUSED) to null,
        (HomeHero.RUNNING to HomeHero.RUNNING_APP_FAILED) to null,
        (HomeHero.PAUSED to HomeHero.STARTING) to null,
        (HomeHero.PAUSED to HomeHero.PAUSED_NO_DEBUGGING) to null,
    ).forEach { (change, move) -> assertEquals("$change", move, HomePresenter.reaction(change.first, change.second)) }

    @Test fun theStopQuestionClosesWithTheService() {
        val asked = running.copy(confirmingStop = true)
        assertTrue(present(asked).confirmingStop)
        assertFalse(present(asked.at(Phase.STOPPED).copy(serverAlive = false)).confirmingStop)
        assertFalse(present(asked.copy(manual = ManualServiceStatus.STOPPING)).confirmingStop)
    }
}
