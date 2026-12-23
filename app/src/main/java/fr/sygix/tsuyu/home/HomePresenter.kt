/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.home

import fr.sygix.tsuyu.clients.ClientGroup
import fr.sygix.tsuyu.clients.ClientsState
import fr.sygix.tsuyu.LostSetting
import fr.sygix.tsuyu.applications.ApplicationsPresenter
import fr.sygix.tsuyu.distribution.UpdateStatus
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.persistence.KeyRefreshOutcome
import fr.sygix.tsuyu.start.Failure
import fr.sygix.tsuyu.start.ManualServiceStatus
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.ServiceStep
import fr.sygix.tsuyu.start.serviceStep
import fr.sygix.tsuyu.ui.theme.MascotMove

internal object HomePresenter {
    private const val SHOWN_APPS = 3
    private val granted = setOf(DiagnosticConsent.ALLOWED, DiagnosticConsent.CONNECTION, DiagnosticConsent.UNTIL_STOP)

    private val starting = setOf(HomeHero.STARTING, HomeHero.WAITING_FOR_ANDROID)
    private val paused = setOf(HomeHero.PAUSED, HomeHero.PAUSED_NO_DEBUGGING)
    private val running = setOf(
        HomeHero.RUNNING, HomeHero.RUNNING_NOT_ASKED, HomeHero.RUNNING_NO_ACCESS, HomeHero.RUNNING_ACCESS_LOST, HomeHero.RUNNING_APP_FAILED,
    )

    fun present(state: HomeState): HomeUi {
        val hero = hero(state)
        val caller = state.caller.takeIf { hero in running && persistenceSettled(state) }
        val action = if (caller != null) HeroAction.RETURN else hero.action
        val apps = apps(state)
        val appsFocus = when (apps) {
            is HomeApps.Cards -> HomeFocus.App(apps.apps.first().uid)
            HomeApps.Message.LOADING -> HomeFocus.Apps
            is HomeApps.Message -> HomeFocus.Discover
        }
        return HomeUi(
            hero = hero,
            action = action,
            apps = apps,
            tiles = tiles(state),
            focus = if (action != null) HomeFocus.Hero else appsFocus,
            appsFocus = appsFocus,
            notice = notice(hero, state),
            caller = caller,
            language = state.language,
            catalogCount = state.catalogCount,
            confirmingStop = state.confirmingStop && state.running && state.manual != ManualServiceStatus.STOPPING,
        )
    }

    fun reaction(before: HomeHero, after: HomeHero): MascotMove? = when {
        after in paused && before !in paused && before != HomeHero.CHECKING -> MascotMove.FallAsleep
        after in running && before in starting -> MascotMove.Rejoice
        else -> null
    }

    private val HomeState.running get() = start.phase == Phase.RUNNING && serverAlive
    private val HomeState.known get() = persistence.error || saved != null && persistence.enabledKnown
    private val HomeState.startedBefore
        get() = LostSetting.STARTUP in lost || saved == null || with(saved) {
            enabled || paused || generation > 0 || lostBefore || record.event.isNotEmpty() || keyRefresh != KeyRefreshOutcome.NONE
        }
    private val HomeState.restartFailed get() = persistence.enabled && persistence.outcome.failed

    private fun hero(state: HomeState): HomeHero = when (val step = serviceStep(state.start, state.manual, state.paused, state.serverAlive)) {
        ServiceStep.STOPPING -> HomeHero.STOPPING
        ServiceStep.STOP_UNVERIFIED -> HomeHero.STOP_UNVERIFIED
        ServiceStep.PAUSE_UNSAVED -> HomeHero.PAUSE_NOT_SAVED
        ServiceStep.RESUME_FAILED -> HomeHero.PAUSE_NOT_LIFTED
        ServiceStep.RUNNING -> running(state)
        ServiceStep.AUTHORIZING -> HomeHero.WAITING_FOR_ANDROID
        ServiceStep.STARTING -> HomeHero.STARTING
        ServiceStep.CHECKING -> HomeHero.CHECKING
        ServiceStep.FAILED, ServiceStep.PAUSED, ServiceStep.NO_DEBUGGING, ServiceStep.STOPPED -> when {
            !state.known -> HomeHero.CHECKING
            !state.startedBefore -> HomeHero.CONFIGURE
            step == ServiceStep.FAILED -> failed(state.start.failure)
            step == ServiceStep.PAUSED -> if (state.start.needsSettings) HomeHero.PAUSED_NO_DEBUGGING else HomeHero.PAUSED
            state.restartFailed -> HomeHero.RESTART_FAILED
            step == ServiceStep.NO_DEBUGGING -> HomeHero.NO_DEBUGGING
            else -> HomeHero.STOPPED
        }
    }

    private fun running(state: HomeState): HomeHero {
        val groups = (state.clients as? ClientsState.Ready)?.groups
        return when {
            state.persistence.enabled && state.persistence.keyRefresh == KeyRefreshOutcome.AUTHORIZATION_REQUIRED -> HomeHero.RENEW
            !state.compatible -> HomeHero.RUNNING_APP_FAILED
            groups == null || groups.any { it.consent in granted } -> HomeHero.RUNNING
            LostSetting.AUTHORIZATIONS in state.lost -> HomeHero.RUNNING_ACCESS_LOST
            groups.all { it.consent == DiagnosticConsent.UNDECIDED && !it.connectionLost } -> HomeHero.RUNNING_NOT_ASKED
            else -> HomeHero.RUNNING_NO_ACCESS
        }
    }

    private fun failed(failure: Failure?): HomeHero = when (failure) {
        Failure.SETTINGS -> HomeHero.FAILED_SETTINGS
        Failure.ENDPOINT, Failure.UNSUPPORTED -> HomeHero.FAILED_DEBUGGING
        Failure.AUTHENTICATION -> HomeHero.FAILED_REFUSED
        Failure.TIMEOUT -> HomeHero.FAILED_TIMEOUT
        Failure.BUSY -> HomeHero.FAILED_BUSY
        Failure.KEY, Failure.LAUNCH, null -> HomeHero.FAILED_UNCONFIRMED
    }

    private fun persistenceSettled(state: HomeState) = with(state.persistence) {
        enabledKnown && !loading && !error && (!enabled || !outcome.failed && (ready || unsupported))
    }

    private fun notice(hero: HomeHero, state: HomeState): HomeNotice? {
        val authorizedBefore = state.saved?.let { it.authorizedBefore || it.lostBefore } == true || LostSetting.STARTUP in state.lost
        return when {
            hero == HomeHero.WAITING_FOR_ANDROID && authorizedBefore -> HomeNotice.AskedAgain
            state.lost.isNotEmpty() -> HomeNotice.Lost(state.lost)
            else -> state.updates?.installed?.let(HomeNotice::Updated)
        }
    }

    private fun apps(state: HomeState): HomeApps {
        val shown = state.start.phase == Phase.RUNNING || state.manual == ManualServiceStatus.STOPPING ||
            state.manual == ManualServiceStatus.SHUTDOWN_UNVERIFIED || state.manual == ManualServiceStatus.SAVE_FAILED
        return if (!shown) HomeApps.Message.STOPPED else when (val clients = state.clients) {
            ClientsState.Loading -> HomeApps.Message.LOADING
            ClientsState.Stopped -> HomeApps.Message.STOPPED
            ClientsState.Unavailable -> HomeApps.Message.UNAVAILABLE
            is ClientsState.Ready -> clients.groups.filter { it.consent in granted }.take(SHOWN_APPS).map(::app)
                .let { if (it.isEmpty()) HomeApps.Message.EMPTY else HomeApps.Cards(it) }
        }
    }

    private fun app(group: ClientGroup) = HomeApp(group.uid, group.packageName, group.names, ApplicationsPresenter.access(group).text)

    private fun tiles(state: HomeState): Map<HomeTile, TileStatus> = buildMap {
        put(HomeTile.BOOT, boot(state))
        state.updates?.let { put(HomeTile.UPDATES, updates(it)) }
        put(HomeTile.LANGUAGE, TileStatus.LANGUAGE)
        put(HomeTile.PAUSE, pause(state))
    }

    private fun boot(state: HomeState): TileStatus = with(state.persistence) {
        when {
            !enabledKnown -> if (error) TileStatus.BOOT_REPAIR else TileStatus.BOOT_CHECKING
            !enabled -> TileStatus.BOOT_OFF
            keyRefresh == KeyRefreshOutcome.AUTHORIZATION_REQUIRED -> TileStatus.BOOT_AUTHORIZATION
            outcome.failed || keyRefresh == KeyRefreshOutcome.FAILED -> TileStatus.BOOT_REPAIR
            state.running && !loading && !(ready || unsupported) -> TileStatus.BOOT_REPAIR
            else -> TileStatus.BOOT_ON
        }
    }

    private fun updates(updates: HomeUpdates): TileStatus = when {
        updates.status == UpdateStatus.BLOCKED -> TileStatus.UPDATES_BLOCKED
        updates.status == UpdateStatus.AVAILABLE -> TileStatus.UPDATES_AVAILABLE
        updates.installed != null -> TileStatus.UPDATES_INSTALLED
        updates.status == UpdateStatus.UNCHECKED -> TileStatus.UPDATES_UNCHECKED
        else -> TileStatus.UPDATES_CURRENT
    }

    private fun pause(state: HomeState): TileStatus = when {
        state.manual == ManualServiceStatus.STOPPING -> TileStatus.SERVICE_STOPPING
        state.manual == ManualServiceStatus.SHUTDOWN_UNVERIFIED -> TileStatus.SERVICE_UNKNOWN
        state.start.phase == Phase.RUNNING -> TileStatus.SERVICE_ACTIVE
        state.start.phase == Phase.CHECKING -> TileStatus.SERVICE_CHECKING
        state.paused -> TileStatus.SERVICE_PAUSED
        else -> TileStatus.SERVICE_STOPPED
    }
}
