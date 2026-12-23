/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import android.os.IBinder
import androidx.lifecycle.ViewModelStore
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.persistence.ActivationPolicy
import fr.sygix.tsuyu.persistence.FakePersistenceStorage
import fr.sygix.tsuyu.start.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeActionsTest {
    private class Service : TestServerStub() {
        private var alive = true
        private var recipient: IBinder.DeathRecipient? = null
        var exits = 0
        override fun isBinderAlive() = alive
        override fun getUid() = 2000
        override fun isReady() = true
        override fun linkToDeath(recipient: IBinder.DeathRecipient, flags: Int) { this.recipient = recipient }
        override fun unlinkToDeath(recipient: IBinder.DeathRecipient, flags: Int) = true
        override fun exit() { exits++ }
        fun die() { alive = false; recipient?.binderDied() }
    }

    private val store = ViewModelStore()
    private val service = Service()

    private fun home(verify: suspend TestScope.(HomeViewModel) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val direct = object : BoundedIo() {
                override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T = block()
            }
            val coordinator = StartCoordinator(
                object : SystemSettings { override fun read() = true to Debugging.ENABLED },
                object : ServerAccess { override suspend fun alive() = service.isBinderAlive },
                object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = error("Unexpected start") },
                direct,
            )
            val server = MutableStateFlow<ITsuyuServer?>(service)
            val manual = ManualService(coordinator, ActivationPolicy(FakePersistenceStorage()), server,
                ServerShutdown(direct) { server.value }, backgroundScope, direct, onPause = {}, onResume = {}, report = { throw it })
            val model = homeViewModel(coordinator, manual = manual)
            store.put("home", model)
            model.resume()
            runCurrent()
            verify(model)
        } finally {
            store.clear()
            Dispatchers.resetMain()
        }
    }

    @Test fun tsuyuStopsOnlyOnceConfirmedAndOffersNoStartOrStopMeanwhile() = home { model ->
        fun act(action: Action): HomeUi {
            model.act(action)
            runCurrent()
            return model.ui.value
        }
        assertTrue(act(Action.STOP).confirmStop)
        val kept = act(Action.KEEP_RUNNING)
        assertFalse(kept.confirmStop)
        assertEquals("action-stop", kept.focus)
        act(Action.CONFIRM_STOP)
        assertEquals(0, service.exits)

        act(Action.STOP)
        val stopping = act(Action.CONFIRM_STOP)
        assertEquals(1, service.exits)
        assertTrue(stopping.busy)
        assertFalse(stopping.confirmStop)
        assertTrue(stopping.controls.none { it.action in listOf(Action.START, Action.STOP) })

        service.die()
        runCurrent()
        val stopped = model.ui.value
        assertFalse(stopped.busy)
        assertTrue(stopped.manualPause)
        assertEquals(Action.START, stopped.controls.first().action)
    }

    @Test fun anEventSentWhileNobodyListensIsDeliveredOnce() = home { model ->
        model.act(Action.SETTINGS)
        runCurrent()
        assertEquals(HomeEvent.Settings(true), model.events.first())
        val repeated = mutableListOf<HomeEvent>()
        backgroundScope.launch { model.events.collect(repeated::add) }
        runCurrent()
        assertEquals(emptyList<HomeEvent>(), repeated)
    }
}
