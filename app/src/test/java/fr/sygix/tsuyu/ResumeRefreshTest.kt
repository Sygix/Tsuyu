/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import android.app.Application
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.language.awaitLanguageRelease
import fr.sygix.tsuyu.persistence.KeyRefreshOutcome
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.SystemSettings
import fr.sygix.tsuyu.start.TestServerStub
import fr.sygix.tsuyu.start.forgetGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ResumeRefreshTest {
    private data class Refreshes(val home: Int, val persistence: Int)

    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val graph = TsuyuGraph.get(application)
    private val inspections = AtomicInteger()
    private val persistence = AtomicInteger()
    private val launched = CompletableDeferred<Unit>()
    private val home = Robolectric.buildActivity(MainActivity::class.java)

    @Before fun count() {
        val settings: SystemSettings = graph.settings
        graph.coordinator.replace("settings", object : SystemSettings {
            override fun read() = settings.read().also { inspections.incrementAndGet() }
        })
        graph.persistenceController.replace("server", { persistence.incrementAndGet(); graph.broker.server.value })
        Settings.Global.putInt(application.contentResolver, Settings.Global.BOOT_COUNT, 1)
        val stored = graph.persistence.state
        graph.persistence.replace("state", stored.onStart { launched.await() })
        connectServer()
    }

    @After fun reset() {
        if (!home.get().isDestroyed) home.close()
        awaitLanguageRelease()
        runBlocking { graph.persistence.disable() }
        forgetGraph()
    }

    @Test fun eachResumeAndEachLaterChangeRefreshesOnce() {
        launch()
        assertRefreshes("cold start", home = 2, persistence = 2)
        connectServer()
        assertRefreshes("server change", home = 1, persistence = 0)
        runBlocking { graph.persistence.keyRefreshed(KeyRefreshOutcome.CURRENT) }
        assertRefreshes("persistence change", home = 0, persistence = 1)
        application.contentResolver.notifyChange(Settings.Global.getUriFor(Settings.Global.ADB_ENABLED), null)
        assertRefreshes("debugging change", home = 1, persistence = 0)
        home.pause().resume()
        assertRefreshes("resume", home = 1, persistence = 1)
        home.pause().stop().restart().start().resume()
        assertRefreshes("return", home = 1, persistence = 1)
    }

    @Test fun aServerLostWhileHomeWasClosedIsNotShownRunningBeforeTheResumeRefresh() {
        launch()
        settle { graph.coordinator.state.value.phase == Phase.RUNNING }
        home.close()
        graph.broker.read<MutableStateFlow<ITsuyuServer?>>("mutable").value = null
        assertEquals(Phase.RUNNING, graph.coordinator.state.value.phase)
        val reopened = Robolectric.buildActivity(MainActivity::class.java).create()
        assertEquals(Phase.STOPPED, graph.coordinator.state.value.phase)
        reopened.close()
    }

    private fun launch() {
        home.create().start().postCreate(null).resume()
        launched.complete(Unit)
        home.visible()
    }

    private fun assertRefreshes(event: String, home: Int, persistence: Int) {
        val expected = Refreshes(home, persistence)
        settle { counted() == expected }
        val quiet = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(300)
        settle { System.nanoTime() > quiet }
        assertEquals(event, expected, counted())
        inspections.set(0)
        this.persistence.set(0)
    }

    private fun counted() = persistence.get().let { Refreshes(inspections.get() - it, it) }

    private fun settle(done: () -> Boolean) {
        val limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (!done() && System.nanoTime() < limit) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    private fun connectServer() {
        val (token, generation) = graph.broker.prepare()
        graph.broker.receive(2000, Bundle().apply {
            putString("token", token)
            putString("generation", generation)
            putBinder("server", object : TestServerStub() {
                override fun getUid() = 2000
                override fun isReady() = true
                override fun exit() = Unit
            })
        }, 123)
    }

    private fun Any.replace(name: String, value: Any) = field(name).set(this, value)
    @Suppress("UNCHECKED_CAST")
    private fun <T> Any.read(name: String) = field(name).get(this) as T
    private fun Any.field(name: String) = javaClass.getDeclaredField(name).apply { isAccessible = true }
}
