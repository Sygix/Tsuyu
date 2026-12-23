/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.persistence

import android.os.Bundle
import androidx.lifecycle.ViewModelStore
import fr.sygix.tsuyu.start.*
import fr.sygix.tsuyu.ui.Action
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.async
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import fr.sygix.tsuyu.R
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class PersistenceControllerTest {
    private val direct = object : BoundedIo() { override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T = block() }
    private class Store : FakePersistenceStorage() {
        var saved: StoredPersistence
            get() = value
            set(value) { this.value = value }
        var failRead = false
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun read(): StoredPersistence { gate?.await(); check(!failRead); return saved }
    }
    @Test fun automaticRefreshKeepsTheVerifiedPresentationUntilTheNewResultArrives() = runTest {
        val store = Store()
        store.saved = StoredPersistence(enabled = true)
        val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED }, object : ServerAccess { override suspend fun alive() = true }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct)
        val controller = PersistenceController(store, coordinator, { null }, direct)
        store.gate = CompletableDeferred()
        val initial = launch { controller.refresh() }
        runCurrent()
        assertTrue(controller.state.value.loading)
        store.gate!!.complete(Unit)
        initial.join()
        val verified = controller.state.value
        assertFalse(verified.loading)
        store.saved = store.saved.copy(keyRefresh = KeyRefreshOutcome.AUTHORIZATION_REQUIRED)
        store.gate = CompletableDeferred()
        val refresh = launch { controller.refresh() }
        runCurrent()
        assertFalse(refresh.isCompleted)
        assertEquals(verified, controller.state.value)
        assertFalse(PersistenceViewModel.present(controller.state.value, false, "persistence-enable").busy)
        store.gate!!.complete(Unit)
        refresh.join()
        assertEquals(KeyRefreshOutcome.AUTHORIZATION_REQUIRED, controller.state.value.keyRefresh)
        assertFalse(controller.state.value.loading)
        store.failRead = true
        controller.refresh()
        assertTrue(controller.state.value.error)
        store.failRead = false
        controller.refresh()
        assertFalse(controller.state.value.error)
    }
    @Test fun storedStateArrivingAfterAFailedRefreshIsReadAgain() = runTest {
        val store = Store()
        store.saved = StoredPersistence(enabled = true)
        val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED }, object : ServerAccess { override suspend fun alive() = true }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct)
        val controller = PersistenceController(store, coordinator, { null }, direct)
        controller.refresh()
        store.failRead = true
        controller.refresh()
        assertTrue(controller.state.value.error)
        store.failRead = false
        controller.storageChanged(store.saved)
        assertFalse(controller.state.value.error)
        assertTrue(controller.state.value.enabled)
    }
    @Test fun anInspectionMadeDuringAnErrorIsRepeatedForTheSameStoredState() = runTest {
        val store = Store()
        store.saved = StoredPersistence(enabled = true)
        var failing = true
        var inspections = 0
        val coordinator = StartCoordinator(object : SystemSettings {
            override fun read(): Pair<Boolean, Debugging> {
                inspections++
                if (failing) throw StartException(Failure.SETTINGS)
                return true to Debugging.ENABLED
            }
        }, object : ServerAccess { override suspend fun alive() = true }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct)
        val controller = PersistenceController(store, coordinator, { null }, direct)
        controller.refresh()
        assertEquals(Phase.ERROR, controller.startState.value.phase)
        failing = false
        controller.storageChanged(store.saved)
        assertEquals(Phase.RUNNING, controller.startState.value.phase)
        assertFalse(controller.state.value.setup)
        controller.storageChanged(store.saved)
        assertEquals(2, inspections)
    }
    @Test fun reopeningUsesTheLoadedStateAndExplicitRefreshStillShowsProgress() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val models = ViewModelStore()
        try {
            val store = Store()
            store.saved = StoredPersistence(enabled = true)
            val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED }, object : ServerAccess { override suspend fun alive() = true }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct)
            val controller = PersistenceController(store, coordinator, { null }, direct)
            controller.refresh()
            val model = PersistenceViewModel(controller)
            models.put("persistence", model)
            assertEquals(PersistenceViewModel.present(controller.state.value, false, "persistence-enable", coordinator.state.value), model.ui.value)
            assertFalse(model.ui.value.busy)
            store.gate = CompletableDeferred()
            model.act(Action.REFRESH)
            runCurrent()
            assertTrue(model.ui.value.busy)
            assertEquals(R.string.checking_body, model.ui.value.body)
            store.gate!!.complete(Unit)
            runCurrent()
            assertFalse(model.ui.value.busy)
        } finally { models.clear(); Dispatchers.resetMain() }
    }
    @Test fun repairCanReplaceItsOwnAuthorizationWaitWithoutDeadlockingItsRefresh() = runTest {
        val store = Store()
        var attempts = 0
        var running = false
        var scheduled = 0
        val server = object : TestServerStub() {
            override fun getUid() = 2000
            override fun isReady() = true
            override fun exit() = Unit
            override fun preparePersistence() = Bundle().apply { putString("uid", "READY"); putString("package", "READY"); putBoolean("schedulable", true) }
        }
        val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED }, object : ServerAccess { override suspend fun alive() = running }, object : ServerLauncher {
            override suspend fun launch(progress: (Phase) -> Unit) {
                progress(Phase.AUTHORIZING)
                if (++attempts == 1) awaitCancellation() else running = true
            }
        }, direct)
        val controller = PersistenceController(store, coordinator, { server }, direct, scheduleKeyRefresh = { scheduled++ })
        val first = launch { controller.enable() }
        runCurrent()
        val refresh = launch { controller.refresh() }
        runCurrent()
        controller.retryAuthorization()
        first.join(); refresh.join()
        assertEquals(2, attempts)
        assertEquals(Phase.RUNNING, coordinator.state.value.phase)
        assertTrue(controller.state.value.ready)
        assertEquals(RestartOutcome.RECOVERED, controller.state.value.outcome)
        assertEquals(1, scheduled)
    }
    @Test fun previousBootSuccessIsNotPresentedAsCurrentAndManualRecoveryClearsFailureButNotTheKeyWarning() = runTest {
        val store = Store()
        store.saved = StoredPersistence(true, RestartRecord("boot:1", outcome = RestartOutcome.RUNNING))
        val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED }, object : ServerAccess { override suspend fun alive() = true }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct)
        val controller = PersistenceController(store, coordinator, { null }, direct, currentEvent = { it == "boot:2" })
        controller.refresh()
        assertEquals(RestartOutcome.NONE, controller.state.value.outcome)
        store.saved = StoredPersistence(true, RestartRecord("boot:2", outcome = RestartOutcome.AUTHENTICATION), KeyRefreshOutcome.AUTHORIZATION_REQUIRED)
        controller.refresh()
        assertEquals(RestartOutcome.AUTHENTICATION, controller.state.value.outcome)
        controller.recovered()
        assertEquals(RestartOutcome.RECOVERED, controller.state.value.outcome)
        assertEquals(KeyRefreshOutcome.AUTHORIZATION_REQUIRED, controller.state.value.keyRefresh)
    }
    @Test fun renewalPromptsWithoutRestartingAndRecordsOnlyItsRealAuthenticationResult() = runTest {
        val store = Store()
        store.saved = StoredPersistence(true, keyRefresh = KeyRefreshOutcome.AUTHORIZATION_REQUIRED)
        var launches = 0
        val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED }, object : ServerAccess { override suspend fun alive() = true }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) { launches++ } }, direct)
        var result: Failure? = Failure.AUTHENTICATION
        var prompted: PersistenceScreenUi? = null
        lateinit var controller: PersistenceController
        controller = PersistenceController(store, coordinator, { null }, direct, renewKey = { awaiting ->
            awaiting()
            prompted = PersistenceViewModel.present(controller.state.value, false, "persistence-renew", coordinator.state.value)
            result?.let { throw StartException(it) }
        })
        controller.refresh()
        assertEquals("persistence-renew", PersistenceViewModel.present(controller.state.value, false, "persistence-renew").controls.first().id)
        controller.renewAuthorization()
        assertEquals(R.string.auth_body, prompted?.body)
        assertEquals(listOf("persistence-cancel"), prompted?.controls?.map { it.id })
        assertEquals(KeyRefreshOutcome.AUTHORIZATION_REQUIRED, store.saved.keyRefresh)
        result = Failure.ENDPOINT
        controller.renewAuthorization()
        assertEquals(KeyRefreshOutcome.FAILED, store.saved.keyRefresh)
        store.saved = store.saved.copy(keyRefresh = KeyRefreshOutcome.AUTHORIZATION_REQUIRED)
        val unreachable = PersistenceController(store, coordinator, { null }, direct, renewKey = { kotlinx.coroutines.withTimeout(1) { kotlinx.coroutines.awaitCancellation() } })
        unreachable.renewAuthorization()
        assertEquals(KeyRefreshOutcome.FAILED, store.saved.keyRefresh)
        result = null
        controller.renewAuthorization()
        assertEquals(KeyRefreshOutcome.CURRENT, store.saved.keyRefresh)
        assertFalse(controller.state.value.renewing)
        assertFalse(PersistenceViewModel.present(controller.state.value, false, "persistence-renew").controls.any { it.id == "persistence-renew" })
        assertEquals(0, launches)
    }
    @Test fun theScreenOpensOnRenewalWhenAWarningIsPresent() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val viewModels = ViewModelStore()
        try {
            val store = Store()
            store.saved = StoredPersistence(true, keyRefresh = KeyRefreshOutcome.AUTHORIZATION_REQUIRED)
            val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED }, object : ServerAccess { override suspend fun alive() = true }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct)
            val controller = PersistenceController(store, coordinator, { null }, direct)
            controller.refresh()
            val model = PersistenceViewModel(controller)
            viewModels.put("persistence", model)
            runCurrent()
            assertEquals("persistence-renew", model.ui.value.focus)
            val idle = model.ui.value.controls.map { it.id }
            store.gate = CompletableDeferred()
            model.act(Action.REFRESH); runCurrent()
            assertTrue(controller.state.value.loading)
            assertEquals(idle, model.ui.value.controls.map { it.id })
            store.gate!!.complete(Unit); advanceUntilIdle()
        } finally { viewModels.clear(); Dispatchers.resetMain() }
    }
    @Test fun resumeSettingsAndLeavingAreEventsWhileTheExpiryPageClosesFirst() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val viewModels = ViewModelStore()
        try {
            var developer = false
            val coordinator = StartCoordinator(object : SystemSettings { override fun read() = developer to Debugging.DISABLED }, object : ServerAccess { override suspend fun alive() = false }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct)
            val model = PersistenceViewModel(PersistenceController(Store(), coordinator, { null }, direct))
            viewModels.put("persistence", model)
            val events = mutableListOf<PersistenceEvent>()
            backgroundScope.launch { model.events.collect(events::add) }
            model.act(Action.RESUME_HOME)
            model.act(Action.SETTINGS)
            developer = true
            model.refresh(); runCurrent()
            model.act(Action.SETTINGS); runCurrent()
            assertEquals(listOf(PersistenceEvent.ResumeHome, PersistenceEvent.Settings(false), PersistenceEvent.Settings(true)), events)
            events.clear()
            model.act(Action.EXPIRY); runCurrent()
            model.act(Action.BACK); runCurrent()
            assertEquals(fr.sygix.tsuyu.ui.Screen.PERSISTENCE, model.ui.value.screen)
            assertTrue(events.isEmpty())
            model.act(Action.BACK); runCurrent()
            assertEquals(listOf<PersistenceEvent>(PersistenceEvent.Close), events)
        } finally { viewModels.clear(); Dispatchers.resetMain() }
    }
    @Test fun cancellingRenewalKeepsTheWarningAndLeavesNoProgress() = runTest {
        val store = Store()
        store.saved = StoredPersistence(true, keyRefresh = KeyRefreshOutcome.AUTHORIZATION_REQUIRED)
        val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED }, object : ServerAccess { override suspend fun alive() = true }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct)
        val controller = PersistenceController(store, coordinator, { null }, direct, renewKey = { awaiting -> awaiting(); awaitCancellation() })
        controller.refresh()
        val renewal = launch { controller.renewAuthorization() }
        runCurrent()
        assertTrue(controller.state.value.renewing)
        renewal.cancel(); renewal.join()
        assertFalse(controller.state.value.renewing)
        assertFalse(controller.state.value.loading)
        assertEquals(KeyRefreshOutcome.AUTHORIZATION_REQUIRED, store.saved.keyRefresh)
        assertEquals("persistence-renew", PersistenceViewModel.present(controller.state.value, false, "persistence-renew").focus)
    }
    @Test fun disablingCancelsKeyRefreshAndReturnsToTheDisclosureWithoutStoppingTheService() = runTest {
        val store = Store()
        store.saved = StoredPersistence(true, keyRefresh = KeyRefreshOutcome.FAILED)
        var cancelled = 0
        val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED }, object : ServerAccess { override suspend fun alive() = true }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct)
        val controller = PersistenceController(store, coordinator, { null }, direct, cancelKeyRefresh = { cancelled++ })
        controller.refresh()
        assertTrue(PersistenceViewModel.present(controller.state.value, false, "persistence-disable").controls.any { it.id == "persistence-disable" })
        controller.disable()
        assertEquals(1, cancelled)
        assertFalse(store.saved.enabled)
        assertEquals(KeyRefreshOutcome.NONE, store.saved.keyRefresh)
        val shown = PersistenceViewModel.present(controller.state.value, false, "persistence-disable")
        assertEquals(R.string.persistence_disclosure, shown.body)
        assertFalse(shown.controls.any { it.id == "persistence-disable" || it.id == "persistence-renew" })
        assertEquals(Phase.RUNNING, coordinator.state.value.phase)
    }
    @Test fun firstRunWithoutDeveloperOptionsShowsTheDeveloperStepBeforeTheDisclosure() {
        val developer = PersistenceViewModel.present(PersistenceUi(loading = false, setup = true), false, "persistence-enable", StartState(Phase.SETUP, developer = false, debugging = Debugging.DISABLED))
        assertEquals(R.string.setup_developer_title, developer.title)
        assertEquals(R.string.setup_developer_body, developer.body)
        val debugging = PersistenceViewModel.present(PersistenceUi(loading = false, setup = true), false, "persistence-enable", StartState(Phase.SETUP, developer = true, debugging = Debugging.DISABLED))
        assertEquals(R.string.setup_debug_title, debugging.title)
        assertEquals(R.string.setup_debug_body, debugging.body)
        assertEquals(Action.SETTINGS, debugging.controls.first().action)
    }
    @Test fun routingWaitsForConfigurationAndReadFailureIsVisible() = runTest {
        val store = Store()
        store.saved = StoredPersistence(enabled = true)
        val gate = CompletableDeferred<Unit>()
        store.gate = gate
        val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED }, object : ServerAccess { override suspend fun alive() = false }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct)
        val controller = PersistenceController(store, coordinator, { null }, direct)
        val route = async { controller.startRoute() }
        runCurrent()
        assertFalse(route.isCompleted)
        assertFalse(controller.state.value.enabledKnown)
        gate.complete(Unit)
        assertEquals(StartRoute.START, route.await())
        assertTrue(controller.state.value.enabledKnown)
        store.failRead = true
        assertEquals(StartRoute.ERROR, controller.startRoute())
        assertTrue(controller.state.value.error)
        assertFalse(controller.state.value.enabledKnown)
    }
    @Test fun deniedFailedAndTimedOutPreparationExposeRepairInsteadOfDisclosure() = runTest {
        for (mode in listOf("DENIED", "FAILED", "TIMEOUT")) {
            val store = Store()
            val server = object : TestServerStub() {
                override fun getUid() = 2000
                override fun isReady() = true
                override fun exit() = Unit
                override fun preparePersistence() = Bundle().apply { putString("uid", mode); putString("package", mode); putBoolean("schedulable", false) }
            }
            val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED }, object : ServerAccess { override suspend fun alive() = true }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct)
            var preparationBudget = 0L
            val measured = object : BoundedIo() {
                override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T {
                    preparationBudget = maxOf(preparationBudget, timeout)
                    return block()
                }
            }
            val controller = PersistenceController(store, coordinator, { server }, measured)
            controller.enable()
            assertFalse(store.saved.enabled)
            assertTrue(controller.state.value.error)
            val ui = PersistenceViewModel.present(controller.state.value, false, "persistence-enable")
            assertEquals(R.string.persistence_error, ui.body)
            assertEquals(R.string.persistence_repair, ui.controls.first().label)
            assertTrue(preparationBudget > 7 * 5000)
            controller.settingsFailed()
            assertEquals(R.string.error_settings, PersistenceViewModel.present(controller.state.value, false, "persistence-enable").body)
        }
    }
    @Test fun viewingAndEnablementNeverMutateExpiryAndSystemChangeIsNeverReapplied() = runTest {
        val store = Store()
        store.saved = StoredPersistence(false, RestartRecord("boot:1", 1, 3, RestartOutcome.EXHAUSTED))
        var expiry = 604800000L
        var prepare = 0
        var expiryWrites = 0
        val server = object : TestServerStub() {
            override fun getUid() = 2000
            override fun isReady() = true
            override fun exit() = Unit
            override fun getPersistence() = Bundle().apply { putString("uid", "READY"); putString("package", "READY"); putBoolean("schedulable", true); putLong("expiry", expiry) }
            override fun preparePersistence(): Bundle { prepare++; return persistence }
            override fun disableKeyExpiry(): Bundle { expiryWrites++; expiry = 0; return persistence }
        }
        val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.ENABLED }, object : ServerAccess { override suspend fun alive() = true }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct)
        val controller = PersistenceController(store, coordinator, { server }, direct)
        controller.refresh()
        assertEquals(0, prepare); assertEquals(0, expiryWrites); assertFalse(controller.state.value.enabled)
        controller.enable()
        assertTrue(controller.state.value.ready); assertTrue(store.saved.enabled)
        assertEquals(1, prepare); assertEquals(0, expiryWrites)
        assertEquals(RestartOutcome.RECOVERED, controller.state.value.outcome)
        controller.disableExpiry()
        assertEquals(0L, controller.state.value.expiry)
        controller.disableExpiry()
        assertEquals(1, expiryWrites)
        expiry = 123
        controller.refresh()
        assertEquals(123L, controller.state.value.expiry)
        assertEquals(1, expiryWrites)
    }
    @Test fun missingShellAndDisabledDebuggingDoNotPrepareOrEnable() = runTest {
        val store = Store()
        var launches = 0
        val coordinator = StartCoordinator(object : SystemSettings { override fun read() = true to Debugging.DISABLED }, object : ServerAccess { override suspend fun alive() = false }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) { launches++ } }, direct)
        val controller = PersistenceController(store, coordinator, { null }, direct)
        controller.enable()
        assertEquals(0, launches); assertFalse(store.saved.enabled)
        assertTrue(controller.state.value.setup)
        controller.disableExpiry()
        assertTrue(controller.state.value.error)
        assertNull(controller.state.value.expiry)
    }
    @Test fun failedFreshReadInvalidatesEarlierVerifiedModes() = runTest {
        val store = Store()
        var failed = false
        val server = object : TestServerStub() {
            override fun getUid() = 2000
            override fun isReady() = true
            override fun exit() = Unit
            override fun getPersistence(): Bundle {
                if (failed) throw IllegalStateException("Binder lookup failed")
                return Bundle().apply { putString("uid", "READY"); putString("package", "READY"); putBoolean("schedulable", true) }
            }
        }
        val settings = object : SystemSettings { override fun read() = true to Debugging.ENABLED }
        val coordinator = StartCoordinator(settings, object : ServerAccess { override suspend fun alive() = true }, object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct)
        val controller = PersistenceController(store, coordinator, { server }, direct)
        controller.refresh()
        assertTrue(controller.state.value.ready)
        failed = true
        controller.refresh()
        assertTrue(controller.state.value.error)
        assertFalse(controller.state.value.ready)
        assertNull(controller.state.value.expiry)
    }
}
