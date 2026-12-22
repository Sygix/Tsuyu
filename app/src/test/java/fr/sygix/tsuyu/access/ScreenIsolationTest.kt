/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.diagnostics.DiagnosticsActivity
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsObserver
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.TestServerStub
import fr.sygix.tsuyu.start.forgetGraph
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
        override fun getUid() = 2000
        override fun isReady() = true
        override fun exit() = Unit
        override fun getAccess(): Bundle { serve(); return Bundle() }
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
        val controller = Robolectric.buildActivity(screen).setup()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("${screen.simpleName} never reached the server", reached.tryAcquire(5, TimeUnit.SECONDS))
        controller.pause().stop().destroy()
    }

    @Test fun callsStuckInAccessAndDiagnosticsBlockNeitherHomeNorTheNextVisit() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions(Manifest.permission.HIDE_OVERLAY_WINDOWS)
        Settings.Global.putInt(context.contentResolver, Settings.Global.ADB_ENABLED, 1)
        val graph = TsuyuGraph.get(context)
        val (token, generation) = graph.broker.prepare()
        graph.broker.receive(2000, Bundle().apply {
            putString("token", token)
            putString("generation", generation)
            putBinder("server", server)
        }, 4242)
        repeat(3) {
            visit(AccessActivity::class.java, stuck)
            visit(DiagnosticsActivity::class.java, stuck)
        }
        hanging = false
        runBlocking { graph.coordinator.start() }
        assertEquals(Phase.RUNNING, graph.coordinator.state.value.phase)
        visit(AccessActivity::class.java, answered)
        visit(DiagnosticsActivity::class.java, answered)
    }
}
