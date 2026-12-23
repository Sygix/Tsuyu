/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import fr.sygix.tsuyu.R
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun ComposeContentTestRule.show(content: @Composable () -> Unit) =
    setContent { TsuyuTheme { Box(Modifier.background(TsuyuColors.background).padding(40.dp)) { content() } } }

private fun ComposeContentTestRule.outline(tag: String): Float {
    val bounds = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
    val seen = onRoot().captureToImage().toPixelMap()[bounds.center.x.toInt(), bounds.top.toInt() - 2].red
    val rest = TsuyuColors.background.red
    return ((seen - rest) / (TsuyuColors.focus.red - rest)).coerceIn(0f, 1f)
}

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
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionVariant.entries.forEach { ActionButton(it.name, {}, Modifier.testTag(it.name).width(200.dp), it, R.drawable.ic_check) }
                    ActionTile("Tile", {}, R.drawable.ic_check, Modifier.testTag("Tile").width(200.dp))
                }
                ActionButton("Far", {}, Modifier.testTag("Far"))
            }
        }
        val tags = (ActionVariant.entries - ActionVariant.Text).map { it.name } + "Tile"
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
            assertEquals(listOf(tag), (tags + "Far").filter { compose.outline(it) > 0.9f })
        }
    }

    @Test fun focusUnderlinesTheLabelOfAButtonWithoutBackground() {
        compose.show {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionButton("Tout voir", {}, Modifier.testTag("link"), ActionVariant.Text, R.drawable.ic_arrow_forward)
                ActionButton("Far", {}, Modifier.testTag("far"))
            }
        }
        fun widestLine(): Int = node("link").captureToImage().toPixelMap().let { pixels ->
            (0 until pixels.height).maxOf { y -> (0 until pixels.width).count { pixels[it, y] == TsuyuColors.focus } }
        }
        node("far").requestFocus()
        compose.waitForIdle()
        val resting = node("link").getUnclippedBoundsInRoot()
        assertEquals(0, widestLine())
        node("link").requestFocus()
        compose.waitForIdle()
        val label = compose.onNodeWithText("Tout voir", useUnmergedTree = true).fetchSemanticsNode().size.width
        assertEquals(label.toFloat(), widestLine().toFloat(), 4f)
        assertEquals(resting, node("link").getUnclippedBoundsInRoot())
        assertEquals(0f, compose.outline("link"))
    }

    @Test fun anUnavailableActionNeverTakesFocus() {
        compose.show {
            Column {
                ActionButton("First", {}, Modifier.testTag("first"))
                ActionVariant.entries.forEach { ActionButton(it.name, {}, Modifier.testTag(it.name), it, enabled = false) }
                ActionTile("Tile", {}, R.drawable.ic_check, Modifier.testTag("Tile").width(200.dp), enabled = false)
            }
        }
        node("first").requestFocus()
        (ActionVariant.entries.map { it.name } + "Tile").forEach {
            node("first").press(Key.DirectionDown)
            node(it).assertIsNotEnabled().assertIsNotFocused()
        }
        node("first").assertIsFocused()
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
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
        assertTrue(compose.outline("a") in 0.01f..0.99f)
        assertTrue(compose.outline("b") in 0.01f..0.99f)
        compose.mainClock.advanceTimeBy(TsuyuMotion.FOCUS_MILLIS.toLong())
        assertEquals(0f, compose.outline("a"))
        assertEquals(1f, compose.outline("b"))
    }

    @Test fun aStatusLineColoursOnlyItsIconAndText() {
        compose.show { StatusLine("Connexion interrompue", Severity.Failure, Modifier.testTag("line")) }
        val pixels = node("line").captureToImage().toPixelMap()
        assertEquals(TsuyuColors.background, pixels[0, 0])
        assertEquals(TsuyuColors.background, pixels[pixels.width - 1, pixels.height - 1])
        fun count(color: Color) = (0 until pixels.width).sumOf { x -> (0 until pixels.height).count { pixels[x, it] == color } }
        assertTrue(count(TsuyuColors.errorLine) > 0)
        assertTrue(count(TsuyuColors.background) > count(TsuyuColors.errorLine))
    }

    @Test fun aHeroInAFailureStateShowsTheNeutralSurface() {
        compose.show {
            Column {
                StatusHero("Title", Modifier.testTag("failure").width(400.dp), tone = checkNotNull(Severity.Failure.tone))
                StatusHero("Title", Modifier.testTag("neutral").width(400.dp), tone = Tone.Neutral)
            }
        }
        fun look(tag: String) = node(tag).captureToImage().toPixelMap().let { pixels -> (0 until pixels.width).map { pixels[it, pixels.height / 2].red } }.toFloatArray()
        assertArrayEquals(look("neutral"), look("failure"), 0.01f)
    }

    @Test fun anActionThatBecomesUnavailableKeepsFocusWithoutActing() {
        var clicks = 0
        var enabled by mutableStateOf(true)
        compose.show {
            Column {
                ActionButton("First", {}, Modifier.testTag("first"))
                ActionButton("Busy", { clicks++ }, Modifier.testTag("busy"), enabled = enabled)
                ActionTile("Tile", { clicks++ }, R.drawable.ic_check, Modifier.testTag("tile").width(200.dp), enabled = enabled)
                ActionButton("Last", {}, Modifier.testTag("last"))
            }
        }
        listOf("busy" to "last", "tile" to "last").forEachIndexed { index, (tag, next) ->
            enabled = true
            compose.waitForIdle()
            node(tag).requestFocus()
            node(tag).press(Key.DirectionCenter)
            assertEquals(index + 1, clicks)
            enabled = false
            compose.waitForIdle()
            node(tag).assertIsNotEnabled().assertIsFocused()
            node(tag).press(Key.DirectionCenter)
            assertEquals(index + 1, clicks)
            node(tag).press(Key.DirectionDown)
            node(next).assertIsFocused()
        }
    }

    @Test fun upAndDownStayInsideTheRail() {
        compose.show {
            Rail((1..3).map { RailEntry(it, "$it", R.drawable.ic_home) }, 1, {}) {
                Column(Modifier.padding(start = 112.dp)) {
                    (0..6).forEach { ActionButton("Action $it", {}, Modifier.testTag("action $it").width(400.dp)) }
                }
            }
        }
        val items = (1..3).map { compose.onNode(hasText("$it") or hasContentDescription("$it")) }
        items[0].requestFocus()
        items[0].press(Key.DirectionUp)
        items[0].assertIsFocused()
        items[0].press(Key.DirectionDown)
        items[1].press(Key.DirectionDown)
        items[2].assertIsFocused()
        items[2].press(Key.DirectionDown)
        items[2].assertIsFocused()
        items[2].press(Key.DirectionRight)
        items.forEach { it.assertIsNotFocused() }
    }

    @Test fun railLabelsStayWholeWithLargeText() {
        val labels = listOf("Anwendungen", "Einstellungen", "Impostazioni", "Aplicaciones", "Applications")
        compose.show {
            CompositionLocalProvider(LocalDensity provides Density(2f, 1.3f)) {
                Column { (labels + "Applications compatibles").forEach { RailItem(it, R.drawable.ic_apps, false, true, {}) } }
            }
        }
        fun lines(label: String): TextLayoutResult = mutableListOf<TextLayoutResult>().also { results ->
            compose.onNodeWithText(label, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        }.single()
        labels.forEach { assertEquals(it, 1, lines(it).lineCount) }
        assertEquals(2, lines("Applications compatibles").lineCount)
        (labels + "Applications compatibles").forEach { assertFalse(it, lines(it).hasVisualOverflow) }
    }

    @Test fun focusStaysOnItsActionWhenAnotherOneDisappears() {
        var items by mutableStateOf((0..3).toList())
        compose.show {
            ActionGrid(items, Modifier.width(600.dp), columns = 2) { item, modifier ->
                ActionTile("$item", {}, R.drawable.ic_check, modifier.testTag("$item"))
            }
        }
        node("2").requestFocus()
        items = listOf(1, 2, 3)
        compose.waitForIdle()
        node("2").assertIsFocused()
        items = listOf(2, 3)
        compose.waitForIdle()
        node("2").assertIsFocused()
    }

    @Test fun aTallTileKeepsItsBadgeOnTopAndItsTextsAtTheBottom() {
        compose.show {
            Tile("Details", "Active", {}, R.drawable.ic_info, Tone.Neutral, Modifier.testTag("tile").size(256.dp, 160.dp), badgeTone = Tone.Primary, large = true)
        }
        val tile = node("tile").getUnclippedBoundsInRoot()
        val state = compose.onNodeWithText("Active", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(20f, (tile.bottom - state.bottom).value, 1f)
        assertEquals(TsuyuColors.primary, node("tile").captureToImage().toPixelMap()[2 * 47, 2 * 27])
    }

    @Test fun tilesOfARowKeepTheirLabelsAlignedWhenOneStateWraps() {
        compose.show {
            Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) {
                val tile = Modifier.width(156.dp).fillMaxHeight()
                Tile("Updates", "Waiting for a new authorization", {}, R.drawable.ic_info, Tone.Mint, tile)
                Tile("Pause", "Active", {}, R.drawable.ic_info, Tone.Lilac, tile)
            }
        }
        fun top(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot().top
        assertEquals(top("Updates"), top("Pause"))
        assertEquals(top("Waiting for a new authorization"), top("Active"))
    }

    @Test fun anActionBadgeTakesTheToneItIsGiven() {
        compose.show { ActionButton("Stop", {}, Modifier.testTag("stop"), icon = R.drawable.ic_pause, badgeTone = Tone.Lilac) }
        assertEquals(TsuyuColors.lilac, node("stop").captureToImage().toPixelMap()[2 * 32, 2 * 14])
    }

    @Test fun cardsAndStepsDescribeThemselvesToAScreenReader() {
        compose.show {
            Column {
                AppCard("Zed", "Allowed", {}, Tone.Mint, Modifier.testTag("card"))
                AppRow("Zed", "Allowed", {}, Tone.Mint, Modifier.testTag("row"))
                Tile("Tile", "On", {}, R.drawable.ic_check, Tone.Sun, Modifier.testTag("tile"))
                ActionTile("Tile", {}, R.drawable.ic_check, Modifier.testTag("action"))
            }
        }
        listOf("card", "row").forEach { node(it).assertTextEquals("Zed", "Allowed") }
        listOf("card", "row", "tile", "action").forEach { node(it).assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)) }
        node("row").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
    }

    @Test fun theBannerIsAButtonAndEachStepSaysItsState() {
        compose.show {
            Column {
                DiscoverBanner("Discover", "8 apps", {}, Modifier.testTag("banner"))
                StepState.entries.forEach { ConnectionStep(it.name, it, Modifier.testTag(it.name)) }
            }
        }
        node("banner").assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        val states = StepState.entries.map { node(it.name).assertTextEquals(it.name).fetchSemanticsNode().config[SemanticsProperties.StateDescription] }
        assertEquals(listOf("Done", "Failed", "Needs attention", "Waiting", "Seen"), states)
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
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReducedMotionTest {
    @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = object : MotionDurationScale { override val scaleFactor = 0f }))

    @Test fun withoutAnimationsTheOutlineIsCompleteInTheFirstFrame() {
        compose.show {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
        assertEquals(0f, compose.outline("a"))
        assertEquals(1f, compose.outline("b"))
    }
}
