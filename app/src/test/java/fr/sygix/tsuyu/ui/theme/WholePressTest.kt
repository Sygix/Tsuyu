/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import fr.sygix.tsuyu.R
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
class WholePressTest {
    @get:Rule val compose = createComposeRule()

    private val clicks = mutableListOf<String>()
    private var enabled by mutableStateOf(true)
    private val targets = listOf("button", "link", "icon", "action tile", "tile", "card", "row", "chip", "banner", "rail")

    private fun node(tag: String) = compose.onNodeWithTag(tag)

    @Before fun show() {
        fun click(tag: String): () -> Unit = { clicks += tag }
        fun tag(tag: String) = Modifier.testTag(tag)
        compose.setContent {
            TsuyuTheme {
                Row {
                    Column {
                        ActionButton("Start", click("start"), tag("start"), enabled = enabled)
                        ActionButton("Button", click("button"), tag("button"))
                        ActionButton("Link", click("link"), tag("link"), ActionVariant.Text)
                        RoundIconButton(R.drawable.ic_help, "Icon", click("icon"), tag("icon"))
                        ActionTile("Action", click("action tile"), R.drawable.ic_check, tag("action tile"))
                        Tile("Tile", "On", click("tile"), R.drawable.ic_check, Tone.Sun, tag("tile"))
                    }
                    Column {
                        AppCard("Card", "Allowed", click("card"), Tone.Mint, tag("card"))
                        FilterChip("Chip", false, click("chip"), tag("chip"))
                        RailItem("Rail", R.drawable.ic_home, false, true, click("rail"), tag("rail"))
                        AppRow("Row", "Allowed", click("row"), Tone.Mint, tag("row"))
                        DiscoverBanner("Banner", "8 apps", click("banner"), tag("banner"))
                    }
                }
            }
        }
    }

    @Test fun aWholePressActsOnceOnEachComponent() {
        val keys = listOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter)
        targets.forEach { target ->
            node(target).requestFocus()
            keys.forEach { key -> node(target).performKeyInput { pressKey(key) } }
        }
        assertEquals(targets.flatMap { target -> keys.map { target } }, clicks)
    }

    @Test fun aPressThatBeganElsewhereDoesNothingUntilANewOne() {
        targets.forEach { target ->
            node("start").requestFocus()
            node("start").performKeyInput { keyDown(Key.DirectionCenter) }
            node(target).requestFocus()
            node(target).performKeyInput {
                advanceEventTime(2_000)
                keyUp(Key.DirectionCenter)
            }
            node(target).assertIsFocused()
            assertEquals(target, emptyList<String>(), clicks)
            node(target).performKeyInput { pressKey(Key.DirectionCenter) }
            assertEquals(listOf(target), clicks)
            clicks.clear()
        }
    }

    @Test fun losingFocusForgetsThePress() {
        node("start").requestFocus()
        node("start").performKeyInput { keyDown(Key.DirectionCenter) }
        node("button").requestFocus()
        node("start").requestFocus()
        node("start").performKeyInput { keyUp(Key.DirectionCenter) }
        assertEquals(emptyList<String>(), clicks)
    }

    @Test fun aPressThatBeganWhileUnavailableDoesNothing() {
        node("start").requestFocus()
        enabled = false
        compose.waitForIdle()
        node("start").performKeyInput { keyDown(Key.DirectionCenter) }
        enabled = true
        compose.waitForIdle()
        node("start").performKeyInput { keyUp(Key.DirectionCenter) }
        assertEquals(emptyList<String>(), clicks)
    }

    @Test fun aCancelledReleaseDoesNothing() {
        fun send(action: Int, flags: Int = 0) = node("start").performKeyPress(
            KeyEvent(NativeKeyEvent(0, 0, action, NativeKeyEvent.KEYCODE_DPAD_CENTER, 0, 0, 0, 0, flags)),
        )
        node("start").requestFocus()
        send(NativeKeyEvent.ACTION_DOWN)
        send(NativeKeyEvent.ACTION_UP, NativeKeyEvent.FLAG_CANCELED)
        assertEquals(emptyList<String>(), clicks)
        send(NativeKeyEvent.ACTION_DOWN)
        send(NativeKeyEvent.ACTION_UP)
        assertEquals(listOf("start"), clicks)
    }

    @Test fun aScreenReaderClickStillWorks() {
        targets.forEach { node(it).performSemanticsAction(SemanticsActions.OnClick) }
        assertEquals(targets, clicks)
    }
}
