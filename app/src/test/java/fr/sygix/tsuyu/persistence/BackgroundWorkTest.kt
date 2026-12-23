/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.persistence

import android.app.Application
import android.content.Intent
import android.os.Looper
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import androidx.work.impl.WorkManagerImpl
import androidx.work.impl.TestWorkManagerImpl
import androidx.work.impl.model.WorkSpec
import androidx.work.impl.model.WorkSpecDao
import androidx.work.impl.utils.taskexecutor.WorkManagerTaskExecutor
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.connectReadyServer
import fr.sygix.tsuyu.start.forgetGraph
import fr.sygix.tsuyu.start.saturate
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers.callInstanceMethod
import org.robolectric.util.ReflectionHelpers.getField
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackgroundWorkTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val stored = PersistenceStore(application).also(::clear)
    private val work = TestWorkManagerImpl(application, Configuration.Builder().build(), WorkManagerTaskExecutor { it.run() })
        .also(WorkManagerImpl::setDelegate)
    private val specs = callInstanceMethod<WorkSpecDao>(callInstanceMethod<Any>(work, "getWorkDatabase"), "workSpecDao")
    private val graph = freshGraph()

    private fun freshGraph(): TsuyuGraph {
        forgetGraph()
        return TsuyuGraph.get(application)
    }

    private fun clear(store: PersistenceStore) {
        runBlocking { getField<DataStore<Preferences>>(store, "data").edit { it.clear() } }
    }

    @After fun reset() {
        runBlocking { graph.scope.coroutineContext.job.cancelAndJoin() }
        clear(stored)
        forgetGraph()
        WorkManagerImpl.setDelegate(null)
        work.closeDatabase()
    }

    @Test fun aRebootAndAnUpdateQueueARestartUnlessItIsDisabledOrPaused() = runBlocking {
        shadowOf(application.packageManager).getInternalMutablePackageInfo(application.packageName).lastUpdateTime = 99
        booted(7)
        val events = mapOf(Intent.ACTION_BOOT_COMPLETED to "boot:7", Intent.ACTION_MY_PACKAGE_REPLACED to "update:7:99")
        fun queued() = events.map { (action, event) ->
            announce(action)
            queued(RestartEvents.workName(event)).map { it.input.getString("event") to it.input.getLong("generation", -1) }
        }
        assertEquals("disabled", listOf(emptyList<Any>(), emptyList()), queued())
        stored.enable()
        stored.pause()
        assertEquals("paused", listOf(emptyList<Any>(), emptyList()), queued())
        stored.resume { true }
        val generation = stored.read().generation
        assertEquals("enabled", events.values.map { listOf(it to generation) }, queued())
    }

    @Test fun aQueuedRestartReachesTheServiceAndReportsItsResult() = runBlocking {
        activate()
        val restart = queuedRestart(1)
        debugging(false)
        assertResult("debugging off", 1, Result.failure(), RestartOutcome.SETUP, run(restart))

        val retried = queuedRestart(2)
        debugging(true)
        graph.coordinator.refresh()
        assertEquals(Phase.STOPPED, graph.coordinator.state.value.phase)
        val busy = coroutineScope {
            val release = CountDownLatch(1)
            try {
                saturate(graph.io, release)
                run(retried)
            } finally { release.countDown() }
        }
        assertResult("busy", 2, Result.retry(), RestartOutcome.BUSY, busy)

        val running = queuedRestart(3)
        graph.broker.connectReadyServer()
        assertResult("running", 3, Result.success(), RestartOutcome.RUNNING, run(running))

        val overtaken = queuedRestart(4)
        booted(5)
        assertResult("overtaken by another reboot", 4, Result.success(), RestartOutcome.NONE, run(overtaken))
    }

    @Test fun theKeyRefreshFollowsTheLatestActivationAndGivesUpAfterThreeAttempts() = runBlocking {
        fun scheduled(generation: Long): WorkSpec {
            KeyRefreshWorker.schedule(application, generation)
            return queued("tsuyu-key-refresh").single()
        }
        assertEquals(listOf(1L, 2L), listOf(1L, 2L).map { scheduled(it).input.getLong("generation", -1) })
        activate()
        Settings.Global.putString(application.contentResolver, Settings.Global.ADB_ENABLED, null)
        val refresh = scheduled(stored.read().generation)
        val results = (0..2).map { attempt -> run(refresh.apply { runAttemptCount = attempt }) }
        assertEquals(listOf(Result.retry(), Result.retry(), Result.failure()), results)
        assertEquals(KeyRefreshOutcome.FAILED, stored.read().keyRefresh)
    }

    private suspend fun activate() {
        stored.enable()
        stored.pause()
        stored.resume { true }
    }

    private fun booted(count: Int) = Settings.Global.putInt(application.contentResolver, Settings.Global.BOOT_COUNT, count)

    private fun debugging(enabled: Boolean) =
        Settings.Global.putInt(application.contentResolver, Settings.Global.ADB_ENABLED, if (enabled) 1 else 0)

    private fun announce(action: String) {
        val (receivers, others) = shadowOf(application).registeredReceivers.map { it.broadcastReceiver }.partition { it is BootReceiver }
        others.forEach(application::unregisterReceiver)
        application.sendBroadcast(Intent(action))
        shadowOf(Looper.getMainLooper()).idle()
        shadowOf(receivers.single()).originalPendingResult?.let { shadowOf(it).future.get(10, TimeUnit.SECONDS) }
    }

    private fun queued(name: String): List<WorkSpec> = specs.run {
        getWorkSpecIdAndStatesForName(name).mapNotNull { getWorkSpec(it.id) }
    }

    private fun queuedRestart(boot: Int): WorkSpec {
        booted(boot)
        announce(Intent.ACTION_BOOT_COMPLETED)
        return queued(RestartEvents.workName("boot:$boot")).single()
    }

    private suspend fun run(spec: WorkSpec): Result {
        val configuration = work.configuration
        val parameters = WorkerParameters(
            UUID.fromString(spec.id), spec.input, emptyList(), WorkerParameters.RuntimeExtras(), spec.runAttemptCount, spec.generation,
            configuration.executor, configuration.workerCoroutineContext, work.workTaskExecutor, configuration.workerFactory,
            { _, _, _ -> error("Unexpected progress") }, { _, _, _ -> error("Unexpected foreground work") },
        )
        val worker = configuration.workerFactory.createWorkerWithDefaultFallback(application, spec.workerClassName, parameters)
        return (worker as CoroutineWorker).doWork()
    }

    private suspend fun assertResult(case: String, boot: Int, result: Result, outcome: RestartOutcome, actual: Result) =
        assertEquals(case, result to outcome, actual to stored.readEvent("boot:$boot").record.outcome)
}
