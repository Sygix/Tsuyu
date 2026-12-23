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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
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
    @Test fun aStopIsConfirmedForTheServerThatWasShownOnly() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            var exits = 0
            val first = object : TestServerStub() { override fun exit() { exits++ } }
            val server = MutableStateFlow<ITsuyuServer?>(first)
            val saved = FakePersistenceStorage(enabled = true)
            val policy = ActivationPolicy(saved)
            val coordinator = StartCoordinator(
                object : SystemSettings { override fun read() = true to Debugging.ENABLED },
                object : ServerAccess { override suspend fun alive() = server.value != null },
                object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct,
            )
            val manual = ManualService(coordinator, policy, server, ServerShutdown(direct) { server.value }, backgroundScope, direct,
                onPause = {}, onResume = {}, report = {})
            val startup = PersistenceController(saved, coordinator, { null }, direct, activation = policy)
            val model = SettingsViewModel(coordinator, manual, startup, flowOf(null)).also { store.put("settings", it) }
            launch { model.watch() }
            runCurrent()
            assertEquals(ServiceState.RUNNING, model.ui.value.service)

            model.act(ServiceAction.STOP)
            runCurrent()
            assertTrue(model.ui.value.confirming)
            server.value = TestServerStub()
            runCurrent()
            assertFalse(model.ui.value.confirming)
            server.value = first
            model.keepRunning()
            runCurrent()
            assertFalse(model.ui.value.confirming)
            assertFalse(saved.read().paused)

            model.act(ServiceAction.STOP)
            runCurrent()
            model.confirmStop()
            runCurrent()
            assertEquals(1, exits)
            assertTrue(saved.read().paused)
            assertFalse(model.ui.value.confirming)
        } finally { store.clear(); Dispatchers.resetMain() }
    }
}
