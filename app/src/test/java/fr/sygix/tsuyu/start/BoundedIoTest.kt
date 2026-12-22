/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.start

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.persistence.KeyRefreshOutcome
import fr.sygix.tsuyu.persistence.KeyRefreshResult
import fr.sygix.tsuyu.persistence.RestartOutcome
import fr.sygix.tsuyu.persistence.RestartResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

internal fun forgetGraph() {
    TsuyuGraph::class.java.getDeclaredField("graph").apply { isAccessible = true }.set(null, null)
}

internal suspend fun CoroutineScope.occupy(io: BoundedIo, workers: Int, release: CountDownLatch): List<Deferred<Unit>> {
    val entered = CountDownLatch(workers)
    val held = List(workers) {
        async(start = CoroutineStart.UNDISPATCHED) { io.call(30_000) { entered.countDown(); release.await() } }
    }
    withContext(Dispatchers.IO) { check(entered.await(5, TimeUnit.SECONDS)) }
    return held
}

internal suspend fun CoroutineScope.saturate(io: BoundedIo, release: CountDownLatch) {
    occupy(io, 4, release)
    repeat(4) { launch(start = CoroutineStart.UNDISPATCHED) { io.call(30_000) { release.await() } } }
    val workers = BoundedIo::class.java.getDeclaredField("workers").apply { isAccessible = true }.get(io) as ThreadPoolExecutor
    check(workers.queue.remainingCapacity() == 0) { "Shared pool must be full" }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BoundedIoTest {
    private val shared = TsuyuGraph.get(ApplicationProvider.getApplicationContext()).io

    @After fun reset() = forgetGraph()

    @Test fun anInstallItsCommitCheckAndARenewalLeaveRoomForAStartAndAShortCall() = runBlocking {
        val release = CountDownLatch(1)
        try {
            val held = occupy(shared, 3, release)
            val coordinator = StartCoordinator(object : SystemSettings {
                override fun read() = true to Debugging.ENABLED
            }, ServerReadiness(shared) { ServerStatus.READY }, object : ServerLauncher {
                override suspend fun launch(progress: (Phase) -> Unit) = error("A ready server must not be launched")
            }, shared)
            val start = async(start = CoroutineStart.UNDISPATCHED) { coordinator.start() }
            val read = async(start = CoroutineStart.UNDISPATCHED) { shared.call(5_000) { "ready" } }
            assertEquals("ready", read.await())
            start.await()
            assertEquals(Phase.RUNNING, coordinator.state.value.phase)
            assertTrue(held.all { it.isActive })
            release.countDown()
            held.awaitAll()
        } finally { release.countDown() }
        Unit
    }

    @Test fun fourCallsWaitForABusySharedPoolInsteadOfFailing() = runBlocking {
        val release = CountDownLatch(1)
        try {
            val held = occupy(shared, 4, release)
            val waiting = List(4) { value -> async(start = CoroutineStart.UNDISPATCHED) { shared.call(5_000) { value } } }
            assertTrue(waiting.all { it.isActive })
            release.countDown()
            assertEquals(List(4) { it }, waiting.awaitAll())
            held.awaitAll()
        } finally { release.countDown() }
        Unit
    }

    @Test fun backgroundRunnersReadSettingsWhileTheSharedPoolIsFull() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val graph = TsuyuGraph.get(context)
        Settings.Global.putInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0)
        graph.persistence.enable()
        val generation = graph.persistence.read().generation
        val release = CountDownLatch(1)
        try {
            saturate(shared, release)
            assertEquals(KeyRefreshResult.SUCCESS, graph.keyRefreshRunner.run(generation))
            assertEquals(KeyRefreshOutcome.NONE, graph.persistence.read().keyRefresh)
            assertEquals(RestartResult.FAILURE, graph.restartRunner.run("boot:1", generation))
            assertEquals(RestartOutcome.SETUP, graph.persistence.readEvent("boot:1").record.outcome)
        } finally {
            release.countDown()
            graph.persistence.disable()
        }
        Unit
    }

    @Test fun keyRefreshReachesTheAdbClientWhileTheSharedPoolIsFull() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val graph = TsuyuGraph.get(context)
        val key = File(context.noBackupFilesDir, "adb-key")
        Settings.Global.putInt(context.contentResolver, Settings.Global.ADB_ENABLED, 1)
        graph.persistence.enable()
        val generation = graph.persistence.read().generation
        val release = CountDownLatch(1)
        assertFalse(key.exists())
        try {
            saturate(shared, release)
            graph.keyRefreshRunner.run(generation)
            assertTrue(key.exists())
        } finally {
            release.countDown()
            graph.persistence.disable()
        }
        Unit
    }
}
