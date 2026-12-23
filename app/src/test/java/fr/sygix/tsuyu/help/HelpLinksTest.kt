/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.help

import android.app.Application
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.navigation3.runtime.NavBackStack
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.host.ApplicationsList
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.HelpOverview
import fr.sygix.tsuyu.host.Home
import fr.sygix.tsuyu.host.Problem
import fr.sygix.tsuyu.host.ProblemPage
import fr.sygix.tsuyu.host.Troubleshooting
import fr.sygix.tsuyu.host.TsuyuBackStack
import fr.sygix.tsuyu.host.TsuyuHost
import fr.sygix.tsuyu.start.forgetGraph
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
internal class HelpLinksTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun cleanup() = forgetGraph()

    @Test fun theLinkOfEachPageOpensTheScreenThatHoldsTheFix() {
        val shown = mutableStateOf(host(Problem.entries.first()))
        compose.setContent { key(shown.value) { shown.value.Display() } }
        Problem.entries.forEach { problem ->
            val help = listOf(Home, HelpOverview, Troubleshooting, ProblemPage(problem))
            val (path, settings) = when (problem) {
                Problem.SETTINGS_UNAVAILABLE, Problem.DEBUGGING_MISSING -> help to Settings.ACTION_DEVICE_INFO_SETTINGS
                Problem.APP_NOT_CONNECTED -> help + ApplicationsList to null
                else -> listOf(Home) to null
            }
            val host = host(problem)
            shown.value = host
            compose.waitForIdle()
            compose.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionCenter) }
            compose.waitForIdle()
            assertEquals("$problem", path, host.stack.path.toList())
            assertEquals("$problem", settings, shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity?.action)
        }
    }

    private fun host(problem: Problem) = TsuyuHost(
        compose.activity,
        TsuyuBackStack(NavBackStack<Destination>(Home, HelpOverview, Troubleshooting, ProblemPage(problem)), mutableMapOf()) {},
    ) { host ->
        entry<Home> {}
        entry<ApplicationsList> {}
        helpEntries(host)
    }
}
