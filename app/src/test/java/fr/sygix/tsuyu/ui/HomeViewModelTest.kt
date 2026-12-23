/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import androidx.lifecycle.ViewModelStore
import fr.sygix.tsuyu.host.ApplicationsList
import fr.sygix.tsuyu.host.DiscoverList
import fr.sygix.tsuyu.host.SettingsBoot
import fr.sygix.tsuyu.host.SettingsLanguage
import fr.sygix.tsuyu.host.SettingsUpdates
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.persistence.ActivationPolicy
import fr.sygix.tsuyu.persistence.FakePersistenceStorage
import fr.sygix.tsuyu.persistence.StartRoute
import fr.sygix.tsuyu.start.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeViewModelTest {
    @Test fun reopenedHomeFocusesResumeAfterBackCancelsAReadyStartup() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val firstHome = ViewModelStore()
        val secondHome = ViewModelStore()
        try {
            val live = TestServerStub()
            val readyToWrite = CompletableDeferred<Unit>()
            var waitBeforeWrite = true
            val saved = object : FakePersistenceStorage(enabled = true) {
                override suspend fun resume(ready: () -> Boolean): Boolean {
                    if (waitBeforeWrite) { readyToWrite.complete(Unit); awaitCancellation() }
                    return super.resume(ready)
                }
            }
            saved.pause()
            val server = MutableStateFlow<ITsuyuServer?>(null)
            val policy = ActivationPolicy(saved)
            var launches = 0
            var scheduled = 0
            var recovered = 0
            val coordinator = StartCoordinator(
                object : SystemSettings { override fun read() = true to Debugging.ENABLED },
                object : ServerAccess { override suspend fun alive() = server.value != null },
                object : ServerLauncher {
                    override suspend fun launch(progress: (Phase) -> Unit) { launches++; server.value = live }
                }, direct,
            )
            val manual = ManualService(coordinator, policy, server, ServerShutdown(direct) { server.value },
                backgroundScope, direct, onPause = {}, onResume = { policy.scheduleIfEnabled { scheduled++ } }, report = {})
            val initial = homeViewModel(coordinator, manual = manual).also { firstHome.put("home", it) }
            initial.resume()
            runCurrent()
            initial.act(Action.START)
            readyToWrite.await()
            initial.cancelPending()
            firstHome.clear()
            runCurrent()

            val reopened = homeViewModel(coordinator, recovered = { recovered++ }, manual = manual).also { secondHome.put("home", it) }
            reopened.resume()
            runCurrent()
            val ui = reopened.ui.value
            assertEquals("action-main", ui.focus)
            assertEquals(Action.RETRY_RESUME, ui.controls.single { it.id == ui.focus }.action)
            assertEquals(R.string.stop_resume_pending, ui.body)
            assertTrue(ui.manualPause)
            assertTrue(saved.read().enabled)
            assertEquals(0, scheduled)
            assertEquals(0, recovered)

            waitBeforeWrite = false
            reopened.act(Action.RETRY_RESUME)
            runCurrent()
            assertEquals(1, launches)
            assertEquals(1, scheduled)
            assertEquals(1, recovered)
            assertFalse(saved.read().paused)
            assertTrue(saved.read().enabled)
            assertFalse(reopened.ui.value.manualPause)
            assertEquals(Action.DETAILS, reopened.ui.value.controls.first().action)
        } finally { firstHome.clear(); secondHome.clear(); Dispatchers.resetMain() }
    }
    @Test fun anAutomaticSuccessIsDistinctFromConfigurationAndRequiresALiveService() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            var running = true
            val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED }, object : ServerAccess { override suspend fun alive() = running }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct)
            val persistence = kotlinx.coroutines.flow.MutableStateFlow(fr.sygix.tsuyu.persistence.PersistenceUi(
                enabled = true, loading = false, enabledKnown = true,
                uid = fr.sygix.tsuyu.ipc.Preparation.READY, pkg = fr.sygix.tsuyu.ipc.Preparation.READY,
            ))
            val model = homeViewModel(coordinator, persistence = persistence)
            store.put("home", model)
            model.resume(); runCurrent()
            assertEquals(fr.sygix.tsuyu.R.string.persistence_home_ready, model.ui.value.persistenceStatus)
            persistence.value = persistence.value.copy(outcome = fr.sygix.tsuyu.persistence.RestartOutcome.RUNNING)
            runCurrent()
            assertEquals(fr.sygix.tsuyu.R.string.persistence_home_started, model.ui.value.persistenceStatus)
            running = false
            model.died(); runCurrent()
            assertNotEquals(fr.sygix.tsuyu.R.string.persistence_home_started, model.ui.value.persistenceStatus)
            persistence.value = persistence.value.copy(outcome = fr.sygix.tsuyu.persistence.RestartOutcome.RECOVERED)
            model.resume(); runCurrent()
            assertEquals(fr.sygix.tsuyu.R.string.persistence_home_ready, model.ui.value.persistenceStatus)
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    @Test fun completingStartupPreservesTheNewerHomeReturnTarget() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            for ((action, focus) in listOf(
                Action.DIAGNOSTICS to "action-diagnostics",
                Action.DISCOVERY to "action-discovery",
                Action.LANGUAGE to "action-language",
            )) {
                val ready = kotlinx.coroutines.CompletableDeferred<Unit>()
                val coordinator = StartCoordinator(
                    object : SystemSettings { override fun read() = true to Debugging.ENABLED },
                    object : ServerAccess { override suspend fun alive() = ready.isCompleted },
                    object : ServerLauncher {
                        override suspend fun launch(progress: (Phase) -> Unit) {
                            progress(Phase.AUTHORIZING)
                            ready.await()
                        }
                    }, direct,
                )
                val model = homeViewModel(coordinator)
                store.put("home", model)
                model.act(Action.START)
                runCurrent()
                assertEquals(Phase.AUTHORIZING, coordinator.state.value.phase)
                model.act(action)
                ready.complete(Unit)
                runCurrent()
                assertEquals(Phase.RUNNING, coordinator.state.value.phase)
                assertEquals(focus, model.ui.value.focus)
            }
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    @Test fun requestAgainReplacesAnAutomaticWaitAndReportsManualRecovery() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            var attempts = 0
            var running = false
            var recovered = 0
            val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED }, object : ServerAccess { override suspend fun alive() = running }, object : ServerLauncher {
                override suspend fun launch(progress: (Phase) -> Unit) {
                    progress(Phase.AUTHORIZING)
                    if (++attempts == 1) awaitCancellation() else running = true
                }
            }, direct)
            val automatic = backgroundScope.launch { coordinator.start() }
            val model = homeViewModel(coordinator, recovered = { recovered++ })
            store.put("home", model)
            runCurrent()
            assertTrue(model.ui.value.controls.any { it.action == Action.REAUTHORIZE })
            model.act(Action.REAUTHORIZE)
            runCurrent()
            assertTrue(automatic.isCompleted)
            assertEquals(2, attempts)
            assertEquals(Phase.RUNNING, coordinator.state.value.phase)
            assertEquals(1, recovered)
            assertFalse(model.ui.value.controls.any { it.action == Action.REAUTHORIZE })
        } finally { store.clear(); Dispatchers.resetMain() }
    }
    @Test fun cancellingAnAutomaticAuthorizationReleasesItAndAllowsAnotherPrompt() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            var attempts = 0
            var running = false
            val coordinator = StartCoordinator(object : SystemSettings {
                override fun read() = true to Debugging.ENABLED
            }, object : ServerAccess {
                override suspend fun alive() = running
            }, object : ServerLauncher {
                override suspend fun launch(progress: (Phase) -> Unit) {
                    attempts++
                    progress(Phase.AUTHORIZING)
                    if (attempts == 1) awaitCancellation() else running = true
                }
            }, direct)
            val automatic = backgroundScope.launch { coordinator.start() }
            val model = homeViewModel(coordinator)
            store.put("home", model)
            runCurrent()
            assertEquals(Phase.AUTHORIZING, coordinator.state.value.phase)
            model.act(Action.CANCEL)
            runCurrent()
            assertTrue(automatic.isCompleted)
            assertEquals(Phase.STOPPED, coordinator.state.value.phase)
            model.act(Action.START)
            runCurrent()
            assertEquals(2, attempts)
            assertEquals(Phase.RUNNING, coordinator.state.value.phase)
        } finally { store.clear(); Dispatchers.resetMain() }
    }
    @Test fun languageReturnKeepsItsFocusThroughServiceDeathAndPreparationFailureWithoutStartingAnything() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            var running = true
            var launches = 0
            val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED }, object : ServerAccess { override suspend fun alive() = running }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) { launches++ } }, direct)
            val persistence = kotlinx.coroutines.flow.MutableStateFlow(fr.sygix.tsuyu.persistence.PersistenceUi())
            val model = homeViewModel(coordinator, persistence = persistence)
            store.put("home", model)
            model.resume(); advanceUntilIdle()
            model.act(Action.LANGUAGE); advanceUntilIdle()
            assertEquals("action-language", model.ui.value.focus)
            running = false
            model.died()
            persistence.value = fr.sygix.tsuyu.persistence.PersistenceUi(outcome = fr.sygix.tsuyu.persistence.RestartOutcome.LAUNCH)
            model.resume(); advanceUntilIdle()
            assertEquals("action-language", model.ui.value.focus)
            assertEquals(0, launches)
            for (phase in Phase.entries) {
                assertTrue(HomeViewModel.present(StartState(phase), Screen.HOME, "action-main").controls.any { it.action == Action.LANGUAGE })
            }
        } finally { store.clear(); Dispatchers.resetMain() }
    }
    @Test fun diagnosticsRetainsItsHomeFocusAfterDeathUntilStartupRecoveryIsSelected() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            var running = true
            var launches = 0
            val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED },
                object : ServerAccess { override suspend fun alive() = running },
                object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) { launches++ } }, direct)
            val model = homeViewModel(coordinator)
            store.put("home", model)
            model.resume(); advanceUntilIdle()
            model.act(Action.DIAGNOSTICS); advanceUntilIdle()
            running = false
            model.died(); advanceUntilIdle()
            assertEquals("action-diagnostics", model.ui.value.focus)
            model.diagnosticsRecovery(); advanceUntilIdle()
            assertEquals("action-main", model.ui.value.focus)
            assertEquals(0, launches)
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    @Test fun returnActionAppearsOnlyForASharedCallerOnceTheServiceAndPreparationAreSettled() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            var running = true
            val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED }, object : ServerAccess { override suspend fun alive() = running }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct)
            val persistence = kotlinx.coroutines.flow.MutableStateFlow(fr.sygix.tsuyu.persistence.PersistenceUi())
            val model = homeViewModel(coordinator, persistence = persistence)
            store.put("home", model)
            model.caller("SygixOs"); model.resume(); advanceUntilIdle()
            assertFalse(model.ui.value.controls.any { it.id == "action-return" })
            persistence.value = fr.sygix.tsuyu.persistence.PersistenceUi(enabled = true, loading = false, enabledKnown = true, error = true)
            advanceUntilIdle()
            assertFalse(model.ui.value.controls.any { it.id == "action-return" })
            persistence.value = fr.sygix.tsuyu.persistence.PersistenceUi(enabled = true, loading = false, enabledKnown = true, outcome = fr.sygix.tsuyu.persistence.RestartOutcome.LAUNCH)
            advanceUntilIdle()
            assertFalse(model.ui.value.controls.any { it.id == "action-return" })
            persistence.value = fr.sygix.tsuyu.persistence.PersistenceUi(enabled = true, loading = false, enabledKnown = true, uid = fr.sygix.tsuyu.ipc.Preparation.READY, pkg = fr.sygix.tsuyu.ipc.Preparation.READY)
            advanceUntilIdle()
            assertEquals("action-return", model.ui.value.focus)
            assertEquals(listOf<Any>("SygixOs"), model.ui.value.controls.first().args)
            model.act(Action.APPS); advanceUntilIdle()
            assertEquals("action-apps", model.ui.value.focus)
            model.caller(null); advanceUntilIdle()
            assertFalse(model.ui.value.controls.any { it.id == "action-return" })
            model.caller("SygixOs"); running = false; model.resume(); advanceUntilIdle()
            assertFalse(model.ui.value.controls.any { it.id == "action-return" })
            assertFalse(HomeViewModel.present(StartState(Phase.RUNNING), Screen.DETAILS, "action-main", "SygixOs").controls.any { it.id == "action-return" })
        } finally { store.clear(); Dispatchers.resetMain() }
    }
    @Test fun persistenceEntryRestoresTheActualInitiatingControl() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            val model = homeViewModel(stopped(), startRoute = { StartRoute.DISCLOSURE })
            store.put("home", model)
            model.act(Action.PERSISTENCE); model.resume(); advanceUntilIdle()
            assertEquals("action-persistence", model.ui.value.focus)
            model.act(Action.START); model.resume(); advanceUntilIdle()
            assertEquals("action-main", model.ui.value.focus)
        } finally { store.clear(); Dispatchers.resetMain() }
    }
    private fun stopped(launched: () -> Unit = {}) = StartCoordinator(
        object : SystemSettings { override fun read() = true to Debugging.ENABLED },
        object : ServerAccess { override suspend fun alive() = false },
        object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = launched() }, direct,
    )
    @Test fun eachSubScreenRecordsItsReturnFocusBeforeItsSingleEvent() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            for ((action, event, focus) in listOf(
                Triple(Action.LANGUAGE, HomeEvent.Open(SettingsLanguage, "action-language"), "action-language"),
                Triple(Action.PERSISTENCE, HomeEvent.Open(SettingsBoot, "action-persistence"), "action-persistence"),
                Triple(Action.UPDATES, HomeEvent.Open(SettingsUpdates, "action-updates"), "action-updates"),
                Triple(Action.APPS, HomeEvent.Open(ApplicationsList, "action-apps"), "action-apps"),
                Triple(Action.DIAGNOSTICS, HomeEvent.Diagnostics, "action-diagnostics"),
                Triple(Action.DISCOVERY, HomeEvent.Open(DiscoverList, "action-discovery"), "action-discovery"),
            )) {
                val model = homeViewModel(stopped())
                store.put("home", model)
                val received = mutableListOf<Pair<HomeEvent, String>>()
                val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                    model.events.collect { received += it to model.ui.value.focus }
                }
                assertEquals("action-main", model.ui.value.focus)
                model.act(action)
                assertEquals(listOf<Pair<HomeEvent, String>>(event to focus), received)
                collector.cancel()
            }
        } finally { store.clear(); Dispatchers.resetMain() }
    }
    @Test fun startAndEnableOpenPersistenceUntilTheChoiceIsKnownAndLaunchNothing() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            var launches = 0
            var route = StartRoute.DISCLOSURE
            val model = homeViewModel(stopped { launches++ }, startRoute = { route })
            store.put("home", model)
            val events = collected(model)
            for (action in listOf(Action.START, Action.ENABLE)) for (blocked in listOf(StartRoute.DISCLOSURE, StartRoute.ERROR)) {
                route = blocked
                model.act(Action.APPS); runCurrent()
                events.clear()
                model.act(action); runCurrent()
                assertEquals(listOf<HomeEvent>(HomeEvent.Open(SettingsBoot, "action-main")), events)
                assertEquals("action-main", model.ui.value.focus)
                assertEquals(Screen.HOME, model.ui.value.screen)
            }
            assertEquals(0, launches)
            events.clear()
            route = StartRoute.START
            model.act(Action.ENABLE); runCurrent()
            assertEquals(Screen.SETUP, model.ui.value.screen)
            assertEquals(0, launches)
            model.act(Action.START); runCurrent()
            assertEquals(1, launches)
            assertTrue(events.isEmpty())
        } finally { store.clear(); Dispatchers.resetMain() }
    }
    @Test fun twoStartsWhileTheRouteIsReadLaunchOnceAndBackStillCancelsIt() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            var launches = 0
            val read = CompletableDeferred<Unit>()
            val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED },
                object : ServerAccess { override suspend fun alive() = false },
                object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) { launches++; awaitCancellation() } }, direct)
            val model = homeViewModel(coordinator, startRoute = { read.await(); StartRoute.START })
            store.put("home", model)
            model.act(Action.START); model.act(Action.START); runCurrent()
            assertEquals(0, launches)
            read.complete(Unit); runCurrent()
            assertEquals(Phase.CONNECTING, coordinator.state.value.phase)
            model.back(); runCurrent()
            assertEquals(Phase.STOPPED, coordinator.state.value.phase)
            assertEquals(1, launches)
        } finally { store.clear(); Dispatchers.resetMain() }
    }
    @Test fun settingsAndLeavingEmitTheirEventAndBackFromASubScreenStaysInTheApp() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            val model = homeViewModel(stopped())
            store.put("home", model)
            val events = collected(model)
            model.act(Action.SETTINGS); runCurrent()
            model.resume(); runCurrent()
            model.act(Action.SETTINGS); runCurrent()
            assertEquals(listOf<HomeEvent>(HomeEvent.Settings(false), HomeEvent.Settings(true)), events)
            events.clear()
            model.act(Action.RETURN); runCurrent()
            assertEquals(listOf<HomeEvent>(HomeEvent.Close), events)
            events.clear()
            model.act(Action.HELP); runCurrent()
            model.back(); model.back(); runCurrent()
            assertTrue(events.isEmpty())
            assertEquals(Screen.HOME, model.ui.value.screen)
            model.leave(); runCurrent()
            assertEquals(listOf<HomeEvent>(HomeEvent.Close), events)
        } finally { store.clear(); Dispatchers.resetMain() }
    }
    private fun TestScope.collected(model: HomeViewModel) = mutableListOf<HomeEvent>().also { events ->
        backgroundScope.launch { model.events.collect(events::add) }
        runCurrent()
    }
    @Test fun returningFromSettingsStartsAndBackRestoresHomeFocus() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            var debugging = Debugging.DISABLED
            var running = false
            var launches = 0
            val coordinator = StartCoordinator(object : SystemSettings {
                override fun read() = true to debugging
            }, object : ServerAccess {
                override suspend fun alive() = running
            }, object : ServerLauncher {
                override suspend fun launch(progress: (Phase) -> Unit) { launches++; running = true }
            }, direct)
            val model = homeViewModel(coordinator)
            store.put("home", model)
            model.resume(); runCurrent()
            model.act(Action.ENABLE); runCurrent()
            assertEquals(Screen.SETUP, model.ui.value.screen)
            assertEquals("action-settings", model.ui.value.focus)
            debugging = Debugging.ENABLED
            model.resume(); advanceUntilIdle()
            assertEquals(1, launches)
            assertEquals(Screen.HOME, model.ui.value.screen)
            assertEquals(Action.DETAILS, model.ui.value.controls.first().action)
            model.act(Action.HELP); runCurrent()
            model.back(); advanceUntilIdle()
            assertEquals(Screen.HOME, model.ui.value.screen)
            assertEquals("action-help", model.ui.value.focus)
        } finally { store.clear(); Dispatchers.resetMain() }
    }
    @Test fun homeOffersUpdatesOnlyWhenTheDistributionHasAnUpdater() {
        val standalone = HomeViewModel.present(StartState(Phase.RUNNING), Screen.HOME, "action-updates")
        val store = HomeViewModel.present(StartState(Phase.RUNNING), Screen.HOME, "action-updates", updates = false)
        assertTrue(standalone.controls.any { it.id == "action-updates" })
        assertFalse(store.controls.any { it.action == Action.UPDATES })
        assertEquals(standalone.controls.map { it.id } - "action-updates", store.controls.map { it.id })
        assertEquals(store.controls.first().id, store.focus)
        assertEquals(Action.DETAILS, store.controls.first().action)
    }
    @Test fun disabledStartupShowsNoFailureAndAnExpiredBootKeyAsksToStartAgain() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED }, object : ServerAccess { override suspend fun alive() = false }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct)
            val failedBoot = fr.sygix.tsuyu.persistence.PersistenceUi(enabled = true, enabledKnown = true, loading = false, outcome = fr.sygix.tsuyu.persistence.RestartOutcome.AUTHENTICATION)
            val persistence = kotlinx.coroutines.flow.MutableStateFlow(failedBoot)
            val model = homeViewModel(coordinator, persistence = persistence)
            store.put("home", model)
            model.resume(); advanceUntilIdle()
            assertTrue(model.ui.value.persistenceAttention)
            assertEquals(fr.sygix.tsuyu.R.string.persistence_restart_auth, model.ui.value.persistenceStatus)
            persistence.value = failedBoot.copy(enabled = false); advanceUntilIdle()
            assertFalse(model.ui.value.persistenceAttention)
            assertNotEquals(fr.sygix.tsuyu.R.string.persistence_restart_auth, model.ui.value.persistenceStatus)
            assertNotEquals("action-persistence", model.ui.value.focus)
        } finally { store.clear(); Dispatchers.resetMain() }
    }
    @Test fun leavingHomeNeverCancelsAnAttemptItDidNotStartButExplicitCancelDoes() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            var running = false
            val gate = CompletableDeferred<Unit>()
            val coordinator = StartCoordinator(object : SystemSettings {
                override fun read() = true to Debugging.ENABLED
            }, object : ServerAccess {
                override suspend fun alive() = running
            }, object : ServerLauncher {
                override suspend fun launch(progress: (Phase) -> Unit) { gate.await(); running = true }
            }, direct)
            val model = homeViewModel(coordinator)
            store.put("home", model)
            val automatic = launch { coordinator.start() }
            runCurrent()
            model.act(Action.HELP); runCurrent()
            model.back(); runCurrent()
            model.cancelPending(); runCurrent()
            assertTrue(automatic.isActive)
            assertEquals(Phase.CONNECTING, coordinator.state.value.phase)
            model.act(Action.CANCEL); advanceUntilIdle()
            assertFalse(automatic.isActive)
            assertEquals(Phase.STOPPED, coordinator.state.value.phase)
        } finally { store.clear(); Dispatchers.resetMain() }
    }
    @Test fun cancelAutomaticallyReconcilesLateLiveServerWithoutAnotherResume() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            var running = false
            val cleanup = CompletableDeferred<Unit>()
            val coordinator = StartCoordinator(object : SystemSettings {
                override fun read() = true to Debugging.ENABLED
            }, object : ServerAccess {
                override suspend fun alive() = running
            }, object : ServerLauncher {
                override suspend fun launch(progress: (Phase) -> Unit) {
                    try { awaitCancellation() }
                    finally { withContext(NonCancellable) { cleanup.await(); running = true } }
                }
            }, direct)
            val model = homeViewModel(coordinator)
            store.put("home", model)
            model.act(Action.START); runCurrent()
            model.act(Action.CANCEL); runCurrent()
            cleanup.complete(Unit); advanceUntilIdle()
            assertEquals(Screen.HOME, model.ui.value.screen)
            assertEquals(Action.DETAILS, model.ui.value.controls.first().action)
        } finally { store.clear(); Dispatchers.resetMain() }
    }
    @Test fun queuedSetupResumePreservesFailureAndDoesNotAutomaticallyRetry() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            var debugging = Debugging.DISABLED
            var launches = 0
            val gate = CompletableDeferred<Unit>()
            val coordinator = StartCoordinator(object : SystemSettings {
                override fun read() = true to debugging
            }, object : ServerAccess {
                override suspend fun alive() = false
            }, object : ServerLauncher {
                override suspend fun launch(progress: (Phase) -> Unit) {
                    launches++; gate.await(); throw StartException(Failure.AUTHENTICATION)
                }
            }, direct)
            val model = homeViewModel(coordinator)
            store.put("home", model)
            model.resume(); runCurrent()
            model.act(Action.ENABLE); runCurrent()
            debugging = Debugging.ENABLED
            model.resume(); runCurrent()
            model.resume(); runCurrent()
            gate.complete(Unit); advanceUntilIdle()
            assertEquals(1, launches)
            assertEquals(Phase.ERROR, coordinator.state.value.phase)
            assertEquals(Failure.AUTHENTICATION, coordinator.state.value.failure)
            assertEquals(Action.START, model.ui.value.controls.first().action)
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    @Test fun openingHomeFromOutsideShowsTheCurrentStateOnItsMainButton() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            var running = false
            val coordinator = StartCoordinator(object : SystemSettings {
                override fun read() = true to Debugging.ENABLED
            }, object : ServerAccess {
                override suspend fun alive() = running
            }, object : ServerLauncher {
                override suspend fun launch(progress: (Phase) -> Unit) = Unit
            }, direct)
            val model = homeViewModel(coordinator)
            store.put("home", model)
            model.resume(); runCurrent()
            model.act(Action.HELP); runCurrent()
            assertEquals("action-back", model.ui.value.focus)
            running = true
            model.focusStart(); runCurrent()
            val ui = model.ui.value
            assertEquals(Triple(Screen.HOME, "action-main", R.string.running_title), Triple(ui.screen, ui.focus, ui.title))
        } finally { store.clear(); Dispatchers.resetMain() }
    }
}
