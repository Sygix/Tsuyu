/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import android.app.Activity
import android.app.Application
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.access.AccessActivity
import fr.sygix.tsuyu.diagnostics.DiagnosticAction
import fr.sygix.tsuyu.diagnostics.DiagnosticsActivity
import fr.sygix.tsuyu.diagnostics.DiagnosticsViewModel
import fr.sygix.tsuyu.discovery.DiscoveryActivity
import fr.sygix.tsuyu.language.AndroidAppLanguageGateway
import fr.sygix.tsuyu.language.LanguageActivity
import fr.sygix.tsuyu.persistence.PersistenceActivity
import fr.sygix.tsuyu.persistence.PersistenceViewModel
import fr.sygix.tsuyu.start.forgetGraph
import fr.sygix.tsuyu.ui.Action
import fr.sygix.tsuyu.ui.HomeViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NavigationEventsTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val opened = mutableListOf<ActivityController<*>>()

    @After fun reset() {
        opened.forEach { if (!it.get().isDestroyed) it.close() }
        awaitLanguageRelease()
        forgetGraph()
    }

    @Test fun anEventEmittedWhileStoppedIsPerformedOnceAfterRestartAndNotAfterRecreation() {
        val home = build<MainActivity>().setup()
        idle()
        val model = home.model<HomeViewModel>()
        home.pause().stop()
        model.act(Action.APPS)
        idle()
        assertEquals(emptyList<String>(), started())
        home.restart().start().resume()
        idle()
        assertEquals(listOf(AccessActivity::class.java.name), started())
        val original = home.get()
        home.recreate()
        idle()
        assertNotSame(original, home.get())
        home.pause().stop().restart().start().resume()
        idle()
        assertEquals(emptyList<String>(), started())
    }

    @Test fun anEventEmittedBeforeTheFirstCollectionOrAcrossRecreationIsPerformedOnce() {
        val home = build<MainActivity>().create()
        home.model<HomeViewModel>().act(Action.LANGUAGE)
        idle()
        assertEquals(emptyList<String>(), started())
        home.start().postCreate(null).resume().visible()
        idle()
        assertEquals(listOf(LanguageActivity::class.java.name), started())
        home.pause().stop()
        home.model<HomeViewModel>().act(Action.DISCOVERY)
        home.recreate()
        home.restart().start().resume()
        idle()
        assertEquals(listOf(DiscoveryActivity::class.java.name), started())
    }

    @Test fun aStartRouteReadAcrossRecreationOpensPersistenceOnce() {
        val home = build<MainActivity>().setup()
        home.model<HomeViewModel>().act(Action.START)
        home.recreate()
        val intents = mutableListOf<String>()
        val limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (intents.isEmpty() && System.nanoTime() < limit) { idle(); intents += started() }
        idle()
        assertEquals(listOf(PersistenceActivity::class.java.name), intents + started())
    }

    @Test fun pressesArePerformedAtOnceAndInOrderLikeDirectCalls() {
        val home = build<MainActivity>().setup()
        idle()
        val model = home.model<HomeViewModel>()
        model.act(Action.DIAGNOSTICS)
        assertEquals(listOf(DiagnosticsActivity::class.java.name), started())
        model.act(Action.APPS)
        model.act(Action.APPS)
        assertEquals(List(2) { AccessActivity::class.java.name }, started())
        model.act(Action.PERSISTENCE)
        assertEquals(listOf(PersistenceActivity::class.java.name), started())
        model.act(Action.SETTINGS)
        assertEquals(1, startedActions().count { it == Settings.ACTION_DEVICE_INFO_SETTINGS || it == Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS })
        assertFalse(home.get().isFinishing)
        model.act(Action.RETURN)
        assertTrue(home.get().isFinishing)
    }

    @Test fun persistenceResumesHomeOnTheStartActionAndCloses() {
        val persistence = build<PersistenceActivity>().setup()
        idle()
        persistence.model<PersistenceViewModel>().act(Action.RESUME_HOME)
        val intent = requireNotNull(shadowOf(application).nextStartedActivity)
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals(MainActivity.SHOW_START, intent.action)
        assertTrue(persistence.get().isFinishing)
    }

    @Test fun diagnosticsOpensAccessInRecoveryAndReturnsTheStartResult() {
        val diagnostics = build<DiagnosticsActivity>().setup()
        idle()
        val model = diagnostics.model<DiagnosticsViewModel>()
        model.act(DiagnosticAction.ACCESS)
        val intent = requireNotNull(shadowOf(application).nextStartedActivity)
        assertEquals(AccessActivity::class.java.name, intent.component?.className)
        assertTrue(intent.getBooleanExtra(AccessActivity.FROM_DIAGNOSTICS, false))
        assertFalse(diagnostics.get().isFinishing)
        model.act(DiagnosticAction.START)
        assertTrue(diagnostics.get().isFinishing)
        assertEquals(DiagnosticsActivity.START_RECOVERY, shadowOf(diagnostics.get() as Activity).resultCode)
    }

    private inline fun <reified A : ComponentActivity> build() = Robolectric.buildActivity(A::class.java).also { opened += it }
    private inline fun <reified M : ViewModel> ActivityController<out ComponentActivity>.model(): M = ViewModelProvider(get())[M::class.java]
    private fun awaitLanguageRelease() {
        val read = CoroutineScope(Dispatchers.Default).async { AndroidAppLanguageGateway(application).current() }
        while (!read.isCompleted) idle()
        runBlocking { read.await() }
    }
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun started() = drain().map { it.component?.className ?: it.action.orEmpty() }
    private fun startedActions() = drain().map { it.action }
    private fun drain() = generateSequence { shadowOf(application).nextStartedActivity }.toList()
}
