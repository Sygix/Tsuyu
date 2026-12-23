/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import android.app.Application
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.home.HeroAction
import fr.sygix.tsuyu.home.HomeViewModel
import fr.sygix.tsuyu.start.forgetGraph
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NavigationEventsTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val opened = mutableListOf<ActivityController<*>>()

    @After fun reset() {
        opened.forEach { if (!it.get().isDestroyed) it.close() }
        forgetGraph()
    }

    @Test fun anEventEmittedWhileStoppedIsPerformedOnceAfterRestartAndNotAfterRecreation() {
        val home = build<MainActivity>().setup()
        idle()
        home.pause().stop()
        home.openSettings()
        idle()
        assertEquals(0, settingsOpened())
        home.restart().start().resume()
        idle()
        assertEquals(1, settingsOpened())
        val original = home.get()
        home.recreate()
        idle()
        assertNotSame(original, home.get())
        home.pause().stop().restart().start().resume()
        idle()
        assertEquals(0, settingsOpened())
    }

    @Test fun anEventEmittedBeforeTheFirstCollectionOrAcrossRecreationIsPerformedOnce() {
        val home = build<MainActivity>().create()
        home.openSettings()
        idle()
        assertEquals(0, settingsOpened())
        home.start().postCreate(null).resume().visible()
        idle()
        assertEquals(1, settingsOpened())
        home.pause().stop()
        home.openSettings()
        home.recreate()
        home.restart().start().resume()
        idle()
        assertEquals(1, settingsOpened())
    }

    private inline fun <reified A : ComponentActivity> build() = Robolectric.buildActivity(A::class.java).also { opened += it }
    private inline fun <reified M : ViewModel> ActivityController<out ComponentActivity>.model(): M = ViewModelProvider(get())[M::class.java]
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun ActivityController<MainActivity>.openSettings() = with(model<HomeViewModel>()) {
        settingsFailed()
        act(HeroAction.RETRY)
    }
    private fun settingsOpened() =
        startedActions().count { it == Settings.ACTION_DEVICE_INFO_SETTINGS || it == Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS }
    private fun startedActions() = drain().map { it.action }
    private fun drain() = generateSequence { shadowOf(application).nextStartedActivity }.toList()
}
