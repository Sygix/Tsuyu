/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.persistence

import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.start.Debugging
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.ServerAccess
import fr.sygix.tsuyu.start.ServerLauncher
import fr.sygix.tsuyu.start.StartCoordinator
import fr.sygix.tsuyu.start.SystemSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ActivationPolicyTest {
    @Test fun recordingPauseDrainsActiveWorkersAndInvalidatesQueuedWorkAcrossProcesses() = runTest {
        val store = FakePersistenceStorage(enabled = true)
        val firstProcess = ActivationPolicy(store)
        val entered = CompletableDeferred<Unit>()
        val released = CompletableDeferred<Unit>()
        val background = async {
            firstProcess.activate(0) {
                entered.complete(Unit)
                try { awaitCancellation() } finally { released.complete(Unit) }
            }
        }
        entered.await()
        firstProcess.pause()
        assertTrue(released.isCompleted)
        assertNull(background.await())

        val newProcess = ActivationPolicy(store)
        assertEquals(ManualPause.UNKNOWN, newProcess.state.value)
        assertNull(newProcess.activate(0) { error("Queued restart ran while paused") })
        assertNull(newProcess.activate(1) { error("Replacement restart ran while paused") })
        assertEquals(ManualPause.ACTIVE, newProcess.state.value)
        assertTrue(store.read().enabled)

        val resumed = requireNotNull(newProcess.resume { true })
        assertNull(newProcess.activate(0) { error("An old restart ran after resume") })
        assertEquals("new work", newProcess.activate(resumed.generation) { "new work" })
    }

    @Test fun commitAndPauseHaveOneOrderingAndInstallationCompletionDoesNotHoldTheGate() = runTest {
        val store = FakePersistenceStorage(enabled = true)
        val outgoing = ActivationPolicy(store)
        val submitted = CompletableDeferred<Unit>()
        val complete = CompletableDeferred<Unit>()
        val installer = async {
            assertTrue(outgoing.commitIfEnabled { submitted.complete(Unit) })
            complete.await()
        }
        submitted.await()
        outgoing.pause()
        assertFalse(installer.isCompleted)
        assertFalse(outgoing.commitIfEnabled { error("Prepared session committed after pause") })
        complete.complete(Unit)
        installer.await()

        val incoming = ActivationPolicy(store)
        assertNull(incoming.activate(1) { error("Committed replacement restarted a paused server") })
        incoming.resume { true }
        assertTrue(ActivationPolicy(store).commitIfEnabled { true })
        assertEquals("normal restart", ActivationPolicy(store).activate(1) { "normal restart" })
    }

    @Test fun stopCannotSaveWhilePackageInstallerIsAcceptingTheCommit() = runTest {
        val store = FakePersistenceStorage(enabled = true)
        val policy = ActivationPolicy(store)
        val committing = CompletableDeferred<Unit>()
        val accepted = CompletableDeferred<Unit>()
        val install = async {
            policy.commitIfEnabled {
                committing.complete(Unit)
                accepted.await()
                true
            }
        }
        committing.await()
        val pause = async { policy.pause() }
        runCurrent()
        assertFalse(store.read().paused)
        accepted.complete(Unit)
        assertTrue(install.await())
        pause.await()
        assertTrue(store.read().paused)
    }

    @Test fun unreadablePolicyBlocksSchedulingActivationAndCommit() = runTest {
        val failure = IOException("storage unavailable")
        val store = object : FakePersistenceStorage(enabled = true) {
            override suspend fun read(): StoredPersistence = throw failure
        }
        val errors = mutableListOf<Exception>()
        val policy = ActivationPolicy(store, report = { errors += it })
        assertNull(policy.activate(0) { error("Unreadable policy allowed activation") })
        policy.scheduleIfEnabled { error("Unreadable policy scheduled work") }
        assertFalse(policy.commitIfEnabled { error("Unreadable policy allowed commit") })
        assertEquals(List(3) { failure.message }, errors.map { it.message })
    }

    @Test fun bootReplacementAndRefreshHonorTheSavedGenerationAtTheirExecutionBoundaries() = runTest {
        val store = FakePersistenceStorage(enabled = true)
        val io = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T) = block()
        }
        val settings = object : SystemSettings { override fun read() = true to Debugging.ENABLED }
        var launches = 0
        var refreshes = 0
        val coordinator = StartCoordinator(settings, object : ServerAccess { override suspend fun alive() = launches > 0 },
            object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) { launches++ } }, io)
        val restart = RestartRunner(store, coordinator, settings, { 100L }, io)
        val key = KeyRefreshRunner(store, settings, { refreshes++ }, io)
        store.pause()
        assertEquals(RestartResult.SKIPPED, restart.run("boot:1"))
        assertEquals(RestartResult.SKIPPED, restart.run("update:1:100", 1))
        key.run(1)
        assertEquals(RestartRecord(), store.read().record)
        assertEquals(KeyRefreshOutcome.NONE, store.read().keyRefresh)
        store.resume { true }
        assertEquals(RestartResult.SKIPPED, restart.run("boot:1"))
        key.run()
        assertEquals(0, launches)
        assertEquals(0, refreshes)
        assertEquals(RestartResult.SUCCESS, restart.run("update:2:200", 1))
        key.run(1)
        assertEquals(1, launches)
        assertEquals(1, refreshes)
    }
}
