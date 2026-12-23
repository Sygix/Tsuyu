/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import fr.sygix.tsuyu.R
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun ComposeContentTestRule.show(content: @Composable () -> Unit) =
    setContent { TsuyuTheme { Box(Modifier.background(TsuyuColors.background).padding(40.dp)) { content() } } }

private fun SemanticsNodeInteraction.outline() = fetchSemanticsNode().config[FocusOutline]

@OptIn(ExperimentalTestApi::class)
private fun SemanticsNodeInteraction.press(key: Key) = performKeyInput { pressKey(key) }

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComponentsTest {
    @get:Rule val compose = createComposeRule()

    private fun node(tag: String) = compose.onNodeWithTag(tag)

    @Test fun focusOutlinesOneActionWithoutChangingItsBoundsOrColours() {
        compose.show {
            Row(horizontalArrangement = Arrangement.spacedBy(200.dp)) {
                Column {
                    ActionVariant.entries.forEach { ActionButton(it.name, {}, Modifier.testTag(it.name).width(200.dp), it, R.drawable.ic_check) }
                    ActionTile("Tile", {}, R.drawable.ic_check, Modifier.testTag("Tile").width(200.dp))
                }
                ActionButton("Far", {}, Modifier.testTag("Far"))
            }
        }
        val tags = ActionVariant.entries.map { it.name } + "Tile"
        fun look(tag: String) = node(tag).getUnclippedBoundsInRoot() to node(tag).captureToImage().toPixelMap().let { pixels ->
            (10 until pixels.width - 10 step 7).map { pixels[it, pixels.height / 2] }
        }
        tags.forEach { tag ->
            node("Far").requestFocus()
            compose.waitForIdle()
            val resting = look(tag)
            node(tag).requestFocus()
            compose.waitForIdle()
            assertEquals(tag, resting, look(tag))
            assertEquals(listOf(tag), (tags + "Far").filter { node(it).outline() > 0f })
        }
    }

    @Test fun anUnavailableActionTakesNeitherFocusNorCenter() {
        var clicks = 0
        compose.show {
            Column {
                ActionButton("First", {}, Modifier.testTag("first"))
                ActionVariant.entries.forEach { ActionButton(it.name, { clicks++ }, Modifier.testTag(it.name), it, enabled = false) }
                ActionTile("Tile", { clicks++ }, R.drawable.ic_check, Modifier.testTag("Tile").width(200.dp), enabled = false)
            }
        }
        node("first").requestFocus()
        (ActionVariant.entries.map { it.name } + "Tile").forEach {
            node("first").press(Key.DirectionDown)
            node(it).assertIsNotEnabled().assertIsNotFocused()
        }
        node("first").assertIsFocused()
        assertEquals(0, clicks)
    }

    @Test fun theGridFollowsVisibleOrderWithoutWrapping() {
        compose.show {
            ActionGrid((0..3).toList(), Modifier.width(600.dp), columns = 2) { item, modifier ->
                ActionTile("$item", {}, R.drawable.ic_check, modifier.testTag("$item"))
            }
        }
        node("0").requestFocus()
        listOf(
            Key.DirectionLeft to 0, Key.DirectionUp to 0, Key.DirectionRight to 1, Key.DirectionRight to 1,
            Key.DirectionDown to 3, Key.DirectionDown to 3, Key.DirectionRight to 3, Key.DirectionLeft to 2, Key.DirectionLeft to 2,
        ).fold(0) { from, (key, to) ->
            node("$from").press(key)
            node("$to").assertIsFocused()
            to
        }
    }

    @Test fun focusMovesOnThePressWhileTheOutlineIsStillFading() {
        compose.show {
            Column {
                ActionButton("a", {}, Modifier.testTag("a"))
                ActionButton("b", {}, Modifier.testTag("b"))
            }
        }
        node("a").requestFocus()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        node("a").press(Key.DirectionDown)
        node("b").assertIsFocused()
        compose.mainClock.advanceTimeBy(TsuyuMotion.FOCUS_MILLIS / 2L)
        assertTrue(node("a").outline() in 0.01f..0.99f)
        assertTrue(node("b").outline() in 0.01f..0.99f)
        compose.mainClock.advanceTimeBy(TsuyuMotion.FOCUS_MILLIS.toLong())
        assertEquals(0f, node("a").outline())
        assertEquals(1f, node("b").outline())
    }

    @Test fun aStatusLineColoursOnlyItsIconAndText() {
        compose.show { StatusLine("Connexion interrompue", Severity.Failure, Modifier.testTag("line")) }
        val pixels = node("line").captureToImage().toPixelMap()
        assertEquals(TsuyuColors.background, pixels[0, 0])
        assertEquals(TsuyuColors.background, pixels[pixels.width - 1, pixels.height - 1])
        fun count(color: Color) = (0 until pixels.width).sumOf { x -> (0 until pixels.height).count { pixels[x, it] == color } }
        assertTrue(count(TsuyuColors.error) > 0)
        assertTrue(count(TsuyuColors.background) > count(TsuyuColors.error))
    }

    @Test fun aHeroRefusesTheErrorTone() {
        assertThrows(IllegalArgumentException::class.java) { compose.show { StatusHero("Title", tone = Tone.Error) } }
    }

    @Test fun theQrCodeIsEncodedByItsDispatcherAndAPlaceholderHoldsItsPlace() {
        val background = StandardTestDispatcher()
        compose.show { QrImage("https://github.com/Sygix", "QR", size = 100.dp, dispatcher = background) }
        compose.waitForIdle()
        val place = node("qr-placeholder").getUnclippedBoundsInRoot()
        background.scheduler.runCurrent()
        compose.waitForIdle()
        assertEquals(place, node("qr-image").getUnclippedBoundsInRoot())
    }
}

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
class ReducedMotionTest {
    @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = object : MotionDurationScale { override val scaleFactor = 0f }))

    @Test fun withoutAnimationsTheOutlineIsCompleteInTheFirstFrame() {
        compose.show {
            Column {
                ActionButton("a", {}, Modifier.testTag("a"))
                ActionButton("b", {}, Modifier.testTag("b"))
            }
        }
        compose.onNodeWithTag("a").requestFocus()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("a").press(Key.DirectionDown)
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        assertEquals(0f, compose.onNodeWithTag("a").outline())
        assertEquals(1f, compose.onNodeWithTag("b").outline())
    }
}
