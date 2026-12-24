/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.home.homeViewModel
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsObserver
import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.start.ManualServiceStatus
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.TestServerStub
import fr.sygix.tsuyu.start.connectReadyServer
import fr.sygix.tsuyu.start.forgetGraph
import fr.sygix.tsuyu.start.occupy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScreenIsolationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val release = CountDownLatch(1)
    private val stuck = Semaphore(0)
    private val answered = Semaphore(0)
    @Volatile private var hanging = true
    private val server = object : TestServerStub() {
        private val watchers = mutableListOf<IBinder.DeathRecipient>()
        @Volatile private var alive = true
        override fun isBinderAlive() = alive
        override fun linkToDeath(recipient: IBinder.DeathRecipient, flags: Int) { synchronized(watchers) { watchers += recipient } }
        override fun unlinkToDeath(recipient: IBinder.DeathRecipient, flags: Int) = synchronized(watchers) { watchers.remove(recipient) }
        override fun exit() {
            alive = false
            synchronized(watchers) { watchers.toList() }.forEach { it.binderDied() }
        }
        override fun getRequest(token: String): Bundle { serve(); return Bundle() }
        override fun watchClientDiagnostics(observer: ITsuyuDiagnosticsObserver, watch: Boolean) { if (watch) serve() }
    }

    private fun serve() {
        if (!hanging) { answered.release(); return }
        stuck.release()
        while (release.count > 0) try { release.await() } catch (ignored: InterruptedException) { continue }
    }

    @After fun reset() {
        release.countDown()
        forgetGraph()
    }

    private fun visit(screen: Class<out Activity>, reached: Semaphore) {
        val controller = Robolectric.buildActivity(screen, Intent(context, screen).putExtra("request", "pending")).setup()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("${screen.simpleName} never reached the server", reached.tryAcquire(5, TimeUnit.SECONDS))
        controller.pause().stop().destroy()
    }

    private fun watchClients(graph: TsuyuGraph, reached: Semaphore) {
        val watching = CoroutineScope(Dispatchers.Default).launch { graph.clientFeed(BoundedIo()).watch() }
        assertTrue("The client list never reached the server", reached.tryAcquire(5, TimeUnit.SECONDS))
        runBlocking { watching.cancelAndJoin() }
    }

    @Test fun callsStuckInAccessAndApplicationsBlockNeitherHomeNorTheNextVisit() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(Manifest.permission.HIDE_OVERLAY_WINDOWS)
        Settings.Global.putInt(context.contentResolver, Settings.Global.ADB_ENABLED, 1)
        val graph = TsuyuGraph.get(context)
        graph.broker.connectReadyServer(server)
        repeat(3) {
            visit(AccessActivity::class.java, stuck)
            watchClients(graph, stuck)
        }
        hanging = false
        runBlocking { graph.coordinator.start() }
        assertEquals(Phase.RUNNING, graph.coordinator.state.value.phase)
        visit(AccessActivity::class.java, answered)
        watchClients(graph, answered)
    }

    @Test fun aHomeReopenedOnASilentServiceLeavesRoomForAStartAndAStop() = runBlocking {
        Settings.Global.putInt(context.contentResolver, Settings.Global.ADB_ENABLED, 1)
        val graph = TsuyuGraph.get(context)
        graph.broker.connectReadyServer(server)
        val home = graph.homeViewModel()
        repeat(2) {
            val watching = CoroutineScope(Dispatchers.Default).launch { home.feed.watch() }
            assertTrue("Home never reached the server", stuck.tryAcquire(5, TimeUnit.SECONDS))
            watching.cancel()
        }
        occupy(graph.io, 3, release)
        graph.coordinator.start()
        assertEquals(Phase.RUNNING, graph.coordinator.state.value.phase)
        graph.manualService.stop(server)
        assertEquals(ManualServiceStatus.IDLE, graph.manualService.status.first { it != ManualServiceStatus.STOPPING })
        assertEquals(Phase.STOPPED, graph.coordinator.state.value.phase)
        release.countDown()
    }
}
