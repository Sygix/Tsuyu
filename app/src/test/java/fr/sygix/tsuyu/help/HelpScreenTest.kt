/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.help

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.Density
import fr.sygix.tsuyu.host.backLabel
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.HelpOverview
import fr.sygix.tsuyu.host.Home
import fr.sygix.tsuyu.host.Problem
import fr.sygix.tsuyu.host.Troubleshooting
import fr.sygix.tsuyu.ui.capture
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.Section
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "fr-w960dp-h540dp-xhdpi")
internal class HelpScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun helpFocusesTroubleshootingAndOpensIt() {
        var opened = 0
        compose.setContent { HelpScreen(frame(Home)) { opened++ } }
        focused("Dépannage")
        compose.capture("AIDE.1")
        press(Key.DirectionUp)
        focused("Dépannage")
        press(Key.DirectionCenter)
        assertEquals(1, opened)
    }

    @Test fun troubleshootingMovesInTheGridWithoutWrappingAndOpensTheChosenProblem() {
        val opened = mutableListOf<Problem>()
        compose.setContent { TroubleshootingScreen(frame(HelpOverview), opened::add) }
        focused("Impossible d’ouvrir les paramètres")
        compose.capture("AIDE.3")
        press(Key.DirectionUp)
        focused("Impossible d’ouvrir les paramètres")
        press(Key.DirectionRight)
        press(Key.DirectionRight)
        focused("Débogage USB introuvable")
        repeat(4) { press(Key.DirectionDown) }
        focused("Une application n’a pas pu se connecter")
        press(Key.DirectionCenter)
        assertEquals(listOf(Problem.APP_NOT_CONNECTED), opened)
    }

    @Test fun troubleshootingReturnsToTheProblemItOpened() {
        compose.setContent { TroubleshootingScreen(frame(HelpOverview, Problem.BUSY.focusKey)) {} }
        focused("Vérification déjà en cours")
    }

    @Test fun settingsThatDoNotOpenLeaveTheLinkFocusedWithAnExplanation() {
        val links = mutableListOf<HelpLink>()
        compose.setContent {
            ProblemScreen(frame(Troubleshooting), Problem.SETTINGS_UNAVAILABLE) { link, failed ->
                links += link
                failed()
            }
        }
        focused("Ouvrir les réglages de la TV")
        compose.capture("AIDE.4")
        press(Key.DirectionCenter)
        assertEquals(listOf(HelpLink.SETTINGS), links)
        compose.onNodeWithText("Les réglages de la TV ne se sont pas ouverts.", substring = true).assertExists()
        focused("Ouvrir les réglages de la TV")
        compose.capture("AIDE.4-failed")
    }

    @Test fun largeTextStaysReadableToItsLastLineOnEveryPage() {
        val problem = mutableStateOf<Problem?>(null)
        var grid by mutableStateOf(false)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.3f)) {
                key(problem.value) {
                    if (grid) TroubleshootingScreen(frame(HelpOverview)) {}
                    else problem.value?.let { ProblemScreen(frame(Troubleshooting), it) { _, failed -> failed() } } ?: HelpScreen(frame(Home)) {}
                }
            }
        }
        shownWhole(R.string.help_troubleshooting_note)
        repeat(4) { press(Key.DirectionUp) }
        shownWhole(R.string.help_step_enable)
        grid = true
        compose.waitForIdle()
        Problem.entries.chunked(2).forEach { pair ->
            pair.forEach { shownWhole(HelpPresenter.problem(it).title) }
            press(Key.DirectionDown)
        }
        grid = false
        Problem.entries.forEach {
            problem.value = it
            compose.waitForIdle()
            shownWhole(HelpPresenter.problem(it).title)
            shownWhole(HelpPresenter.problem(it).body)
            press(Key.DirectionCenter)
            if (it == Problem.SETTINGS_UNAVAILABLE) compose.capture("AIDE.4-failed-130")
            shownWhole(R.string.help_settings_failed)
            repeat(4) { press(Key.DirectionDown) }
            shownWhole(HelpPresenter.problem(it).next)
        }
    }

    private fun shownWhole(text: Int) {
        val node = compose.onNodeWithText(RuntimeEnvironment.getApplication().getString(text), useUnmergedTree = true).fetchSemanticsNode()
        assertEquals(node.size.height, node.boundsInRoot.height.roundToInt())
    }

    private fun frame(opener: Destination, restored: FocusKey? = null) = ScreenFrame(Section.HELP, opener.backLabel, restored)
    private fun focused(text: String) = compose.onNode(isFocused() and hasText(text, substring = true)).assertIsFocused()
    private fun press(key: Key) = compose.onNode(isFocused()).performKeyInput { pressKey(key) }
}
