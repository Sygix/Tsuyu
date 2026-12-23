/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import androidx.lifecycle.ViewModelStore
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.persistence.ActivationPolicy
import fr.sygix.tsuyu.persistence.FakePersistenceStorage
import fr.sygix.tsuyu.persistence.PersistenceController
import fr.sygix.tsuyu.persistence.RestartOutcome
import fr.sygix.tsuyu.start.Debugging
import fr.sygix.tsuyu.start.ManualService
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.ServerAccess
import fr.sygix.tsuyu.start.ServerLauncher
import fr.sygix.tsuyu.start.ServerShutdown
import fr.sygix.tsuyu.start.StartCoordinator
import fr.sygix.tsuyu.start.SystemSettings
import fr.sygix.tsuyu.start.TestServerStub
import fr.sygix.tsuyu.start.direct
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsViewModelTest {
    private class Launches(val server: MutableStateFlow<ITsuyuServer?>) : ServerLauncher {
        val answer = CompletableDeferred<Unit>()
        var debugging = Debugging.ENABLED
        var count = 0
        var active = 0
        override suspend fun launch(progress: (Phase) -> Unit) {
            count++
            active++
            try {
                progress(Phase.AUTHORIZING)
                answer.await()
                server.value = TestServerStub()
            } finally { active-- }
        }
    }

    private fun starting(test: suspend TestScope.(Launches, StartCoordinator, FakePersistenceStorage, () -> SettingsViewModel, () -> Unit) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        var store = ViewModelStore()
        try {
            val launches = Launches(MutableStateFlow(null))
            val saved = FakePersistenceStorage(enabled = true)
            val policy = ActivationPolicy(saved)
            val coordinator = StartCoordinator(
                object : SystemSettings { override fun read() = true to launches.debugging },
                object : ServerAccess { override suspend fun alive() = launches.server.value != null }, launches, direct,
            )
            val startup = PersistenceController(saved, coordinator, { null }, direct, activation = policy)
            val manual = ManualService(coordinator, policy, launches.server, ServerShutdown(direct) { launches.server.value }, backgroundScope, direct,
                onPause = {}, onResume = {}, report = {}, recovered = startup::recovered)
            coordinator.refresh()
            test(launches, coordinator, saved, {
                store = ViewModelStore()
                SettingsViewModel(coordinator, manual, startup, flowOf(null), backgroundScope).also { store.put("settings", it); runCurrent() }
            }, { store.clear(); runCurrent() })
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    @Test fun aStartGoesOnAfterItsScreenCloses() = starting { launches, coordinator, saved, open, close ->
        open().act(ServiceAction.START)
        runCurrent()
        close()
        assertEquals(Phase.AUTHORIZING, coordinator.state.value.phase)
        launches.answer.complete(Unit)
        runCurrent()
        assertEquals(ServiceState.RUNNING, open().ui.value.service)
        assertEquals(RestartOutcome.RECOVERED, saved.read().record.outcome)
        assertEquals(1, launches.count)
    }

    @Test fun aNewScreenCanStillCancelTheStart() = starting { launches, coordinator, _, open, close ->
        open().act(ServiceAction.START)
        runCurrent()
        close()
        val model = open()
        assertEquals(ServiceState.ASKING, model.ui.value.service)
        model.act(ServiceAction.CANCEL)
        runCurrent()
        assertEquals(ServiceState.STOPPED, model.ui.value.service)
        assertEquals(Phase.STOPPED, coordinator.state.value.phase)
        assertEquals(0, launches.active)
    }

    @Test fun aStopIsAskedThenConfirmedAndLeavesThePause() = starting { launches, coordinator, saved, open, _ ->
        launches.server.value = object : TestServerStub() { override fun exit() { launches.server.value = null } }
        coordinator.refresh()
        val model = open()
        model.act(ServiceAction.STOP)
        runCurrent()
        assertTrue(model.ui.value.confirming)
        model.stopping.confirm()
        runCurrent()
        assertFalse(model.ui.value.confirming)
        assertTrue(saved.read().paused)
    }

    @Test fun startingWithoutDebuggingOpensAndroidInsteadOfHidingThePause() = starting { launches, coordinator, saved, open, _ ->
        saved.pause()
        launches.debugging = Debugging.DISABLED
        val model = open()
        model.watch()
        runCurrent()
        assertEquals(ServiceState.PAUSED, model.ui.value.service)
        assertTrue(model.opensAndroid(ServiceAction.START))
        launches.debugging = Debugging.ENABLED
        coordinator.refresh()
        assertFalse(model.opensAndroid(ServiceAction.START))
    }
}
