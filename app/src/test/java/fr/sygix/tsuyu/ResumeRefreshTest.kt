/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import android.app.Application
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.persistence.KeyRefreshOutcome
import fr.sygix.tsuyu.persistence.PersistenceStore
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.SystemSettings
import fr.sygix.tsuyu.start.TestServerStub
import fr.sygix.tsuyu.start.forgetGraph
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.job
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
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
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
    private val storageReadable = MutableStateFlow(false)
    private val stored = object : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) = transform(data.value).also { data.value = it }
    }
    private val home = Robolectric.buildActivity(MainActivity::class.java)

    @Before fun count() {
        runBlocking { graph.scope.coroutineContext.job.cancelAndJoin() }
        graph.io.replace("workers", object : ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, LinkedBlockingQueue()) {
            override fun execute(task: Runnable) = task.run()
        })
        graph.persistence.replace("data", stored)
        graph.persistence.replace("state", PersistenceStore(stored).state.onStart { storageReadable.first { it } })
        val settings: SystemSettings = graph.settings
        graph.coordinator.replace("settings", object : SystemSettings {
            override fun read() = settings.read().also { inspections.incrementAndGet() }
        })
        graph.persistenceController.replace("server", { persistence.incrementAndGet(); graph.broker.server.value })
        Settings.Global.putInt(application.contentResolver, Settings.Global.BOOT_COUNT, 1)
        connectServer()
    }

    @After fun reset() {
        if (!home.get().isDestroyed) home.close()
        forgetGraph()
    }

    @Test fun eachResumeAndEachLaterChangeRefreshesOnce() {
        launch()
        assertRefreshes("cold start", home = 1, persistence = 1)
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
        idle()
        home.close()
        inspections.set(0)
        graph.broker.read<MutableStateFlow<ITsuyuServer?>>("mutable").value = null
        assertEquals(Phase.RUNNING, graph.coordinator.state.value.phase)
        val reopened = Robolectric.buildActivity(MainActivity::class.java).create()
        assertEquals(Phase.STOPPED, graph.coordinator.state.value.phase)
        assertEquals(0, inspections.get())
        reopened.close()
    }

    private fun launch() {
        home.create().start().postCreate(null).resume()
        storageReadable.value = true
        home.visible()
    }

    private fun assertRefreshes(event: String, home: Int, persistence: Int) {
        idle()
        val persistenceReads = this.persistence.get()
        assertEquals(event, Refreshes(home, persistence), Refreshes(inspections.get() - persistenceReads, persistenceReads))
        inspections.set(0)
        this.persistence.set(0)
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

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
