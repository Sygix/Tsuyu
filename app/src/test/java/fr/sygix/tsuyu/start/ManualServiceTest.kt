/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.start

import android.os.IBinder
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.persistence.ActivationPolicy
import fr.sygix.tsuyu.persistence.FakePersistenceStorage
import fr.sygix.tsuyu.persistence.ManualPause
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ManualServiceTest {
    private class Service : TestServerStub() {
        private var alive = true
        private var recipient: IBinder.DeathRecipient? = null
        var exits = 0
        var onExit: () -> Unit = { die() }
        override fun isBinderAlive() = alive
        override fun getUid() = 2000
        override fun isReady() = true
        override fun linkToDeath(recipient: IBinder.DeathRecipient, flags: Int) { this.recipient = recipient }
        override fun unlinkToDeath(recipient: IBinder.DeathRecipient, flags: Int) = true
        override fun exit() { exits++; onExit() }
        fun die() { alive = false; recipient?.binderDied() }
    }

    private class Fixture(scope: CoroutineScope, enabled: Boolean = true) {
        var savesFail = false
        var clearsFail = false
        var launchingFails = false
        var beforeResume: suspend () -> Unit = {}
        var settleUpdate: suspend (ITsuyuServer) -> Unit = {}
        val store = object : FakePersistenceStorage(enabled) {
            override suspend fun pause() { if (savesFail) throw IOException("pause"); super.pause() }
            override suspend fun resume(ready: () -> Boolean): Boolean {
                if (clearsFail) throw IOException("resume")
                beforeResume()
                return super.resume(ready)
            }
        }
        val service = Service()
        lateinit var launched: Service
        val server = MutableStateFlow<ITsuyuServer?>(service)
        var launches = 0
        var scheduled = 0
        private val direct = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T = block()
        }
        val coordinator = StartCoordinator(
            object : SystemSettings { override fun read() = true to Debugging.ENABLED },
            object : ServerAccess { override suspend fun alive() = server.value?.asBinder()?.isBinderAlive == true },
            object : ServerLauncher {
                override suspend fun launch(progress: (Phase) -> Unit) {
                    launches++
                    if (launchingFails) throw StartException(Failure.AUTHENTICATION)
                    launched = Service()
                    server.value = launched
                }
            }, direct,
        )
        private val policy = ActivationPolicy(store)
        val manual = ManualService(coordinator, policy, server, ServerShutdown(direct) { server.value },
            scope, direct, onPause = {}, onResume = { policy.scheduleIfEnabled { scheduled++ } }, report = {},
            settleUpdateBeforePause = { settleUpdate(it) })
    }

    @Test fun failedSaveNeverExitsAndRepeatedConfirmedStopExecutesOnce() = runTest {
        val fixture = Fixture(backgroundScope)
        val (service, manual) = fixture.service to fixture.manual
        fixture.savesFail = true
        manual.stop(service)
        runCurrent()
        assertEquals(ManualServiceStatus.SAVE_FAILED, manual.status.value)
        assertEquals(0, service.exits)
        assertFalse(fixture.store.read().paused)
        fixture.savesFail = false
        service.onExit = {
            assertEquals(ManualPause.ACTIVE, manual.pause.value)
            service.die()
        }
        manual.stop(service)
        manual.stop(service)
        assertEquals(ManualServiceStatus.STOPPING, manual.status.value)
        runCurrent()
        assertEquals(1, service.exits)
        assertEquals(Phase.STOPPED, fixture.coordinator.state.value.phase)
        assertTrue(fixture.store.read().paused)
    }

    @Test fun aStartRequestedDuringAStopNeverRestartsTheService() = runTest {
        val fixture = Fixture(backgroundScope)
        fixture.manual.stop(fixture.service)
        assertFalse(fixture.manual.start())
        runCurrent()
        assertEquals(1, fixture.service.exits)
        assertEquals(0, fixture.launches)
        assertTrue(fixture.store.read().paused)
    }

    @Test fun staleConfirmationNeverStopsAReplacementAndDoesNotSaveAPause() = runTest {
        val fixture = Fixture(backgroundScope)
        fixture.service.die()
        val replacement = Service().also { fixture.server.value = it }
        fixture.manual.stop(fixture.service)
        runCurrent()
        assertEquals(0, replacement.exits)
        assertFalse(fixture.store.read().paused)
        assertEquals(Phase.RUNNING, fixture.coordinator.state.value.phase)
    }

    @Test fun aCommitThatCannotBeSettledNeverRecordsThePauseOrExitsTheServer() = runTest {
        val fixture = Fixture(backgroundScope)
        fixture.settleUpdate = { target ->
            assertSame(fixture.service, target)
            assertFalse(fixture.store.read().paused)
            throw IOException("Commit not settled")
        }
        fixture.manual.stop(fixture.service)
        runCurrent()
        assertFalse(fixture.store.read().paused)
        assertEquals(0, fixture.service.exits)
        assertEquals(ManualServiceStatus.SAVE_FAILED, fixture.manual.status.value)
        fixture.settleUpdate = { assertFalse(fixture.store.read().paused) }
        fixture.manual.stop(fixture.service)
        runCurrent()
        assertTrue(fixture.store.read().paused)
        assertEquals(1, fixture.service.exits)
    }

    @Test fun deathDuringConfirmedShutdownDoesNotMistakeReplacementForStopped() = runTest {
        val fixture = Fixture(backgroundScope)
        val replacement = Service()
        fixture.service.onExit = { fixture.service.die(); fixture.server.value = replacement }
        fixture.manual.stop(fixture.service)
        runCurrent()
        assertEquals(ManualServiceStatus.SHUTDOWN_UNVERIFIED, fixture.manual.status.value)
        assertEquals(Phase.RUNNING, fixture.coordinator.state.value.phase)
        assertEquals(0, replacement.exits)
        assertTrue(fixture.store.read().paused)
    }

    @Test fun acknowledgementWithoutDeathTimesOutAndKeepsThePolicy() = runTest {
        val fixture = Fixture(backgroundScope)
        fixture.service.onExit = {}
        fixture.manual.stop(fixture.service)
        advanceTimeBy(5_001)
        runCurrent()
        assertEquals(ManualServiceStatus.SHUTDOWN_UNVERIFIED, fixture.manual.status.value)
        assertEquals(Phase.RUNNING, fixture.coordinator.state.value.phase)
        assertTrue(fixture.store.read().paused)
    }

    @Test fun onlyVerifiedStartupClearsThePauseAndRetryDoesNotLaunchADuplicate() = runTest {
        val fixture = Fixture(backgroundScope)
        fixture.manual.stop(fixture.service)
        runCurrent()
        fixture.launchingFails = true
        assertFalse(fixture.manual.start())
        assertTrue(fixture.store.read().paused)
        fixture.launchingFails = false
        fixture.clearsFail = true
        assertFalse(fixture.manual.start())
        assertEquals(Phase.RUNNING, fixture.coordinator.state.value.phase)
        assertEquals(ManualServiceStatus.RESUME_FAILED, fixture.manual.status.value)
        assertTrue(fixture.store.read().paused)
        fixture.clearsFail = false
        assertTrue(fixture.manual.start())
        assertEquals(2, fixture.launches)
        assertEquals(1, fixture.scheduled)
        assertFalse(fixture.store.read().paused)
    }

    @Test fun aBinderLostAfterReadinessButBeforeTheDurableWriteLeavesAutomationPaused() = runTest {
        val fixture = Fixture(backgroundScope)
        fixture.manual.stop(fixture.service)
        runCurrent()
        fixture.beforeResume = { fixture.launched.die() }
        assertFalse(fixture.manual.start())
        assertTrue(fixture.store.read().paused)
        assertEquals(Phase.STOPPED, fixture.coordinator.state.value.phase)
        assertEquals(0, fixture.scheduled)
    }

    @Test fun cancellingAfterReadinessKeepsThePauseUntilExplicitRetryWithTheSameServer() = runTest {
        for (enabled in listOf(false, true)) {
            val fixture = Fixture(backgroundScope, enabled)
            fixture.manual.stop(fixture.service)
            runCurrent()
            val readyToWrite = CompletableDeferred<Unit>()
            fixture.beforeResume = { readyToWrite.complete(Unit); awaitCancellation() }
            val start = async { fixture.manual.start() }
            readyToWrite.await()
            assertEquals(Phase.RUNNING, fixture.coordinator.state.value.phase)
            start.cancelAndJoin()
            fixture.manual.refresh()
            assertTrue(fixture.store.read().paused)
            assertEquals(0, fixture.scheduled)
            fixture.beforeResume = {}
            assertTrue(fixture.manual.start())
            assertSame(fixture.launched, fixture.server.value)
            assertEquals(1, fixture.launches)
            assertEquals(enabled, fixture.store.read().enabled)
            assertFalse(fixture.store.read().paused)
            assertEquals(if (enabled) 1 else 0, fixture.scheduled)
        }
    }
}
