/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PanelsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aPanelStaysInItsOwnColourAndItsNeutralBadgeIsLight() {
        show {
            Column {
                InfoPanel("Primary", R.drawable.ic_check, Tone.Primary, Modifier.testTag("primary").width(400.dp), tone = Tone.Primary)
                InfoPanel("Neutral", R.drawable.ic_check, Tone.Neutral, Modifier.testTag("neutral").width(400.dp))
            }
        }
        val primary = pixels("primary")
        val end = primary[primary.width - 40, primary.height - 10]
        assertTrue("$end", end.blue > end.green && end.green > end.red)
        assertTrue(pixels("neutral").contains(TsuyuColors.quiet))
    }

    @Test fun aNoticeKeepsItsTextNeutralAndColoursItsIcon() {
        show { NoticePanel("The page did not open.", Severity.Failure, Modifier.testTag("notice").width(400.dp)) }
        compose.onNodeWithText("The page did not open.").assertExists()
        assertTrue(pixels("notice").contains(TsuyuColors.error))
        assertTrue(pixels("notice").contains(TsuyuColors.text))
    }

    @Test fun aTipShowsItsTitleAndItsContent() {
        show { TipPanel("Next", Modifier.width(400.dp)) { Text("Turn on debugging.") } }
        compose.onNodeWithText("Next").assertExists()
        compose.onNodeWithText("Turn on debugging.").assertExists()
    }

    @Test fun aQrCardTakesFocusAndReportsACodeItCannotDraw() {
        var content by mutableStateOf("https://github.com/Sygix")
        var failures = 0
        show { QrCard(content, "QR", dispatcher = Dispatchers.Unconfined) { failures++ } }
        node("qr-card").requestFocus()
        node("qr-card").assertIsFocused()
        node("qr-image").assertExists()
        assertEquals(0, failures)
        content = "a".repeat(3000)
        node("qr-failed").assertExists()
        node("qr-card").assertIsFocused()
        assertEquals(1, failures)
    }

    @Test fun aTextFieldLetsTheRemoteLeave() {
        var value by mutableStateOf("")
        show {
            Row {
                ActionButton("Left", {}, Modifier.testTag("left"))
                Column {
                    ActionButton("Above", {}, Modifier.testTag("above"))
                    TvTextField(value, { value = it }, "Label", "Hint", {}, Modifier.testTag("field").width(300.dp))
                    ActionButton("Below", {}, Modifier.testTag("below"))
                }
            }
        }
        listOf(
            Triple("", Key.DirectionLeft, "left"),
            Triple("text", Key.DirectionLeft, "field"),
            Triple("text", Key.DirectionUp, "above"),
            Triple("text", Key.DirectionDown, "below"),
        ).forEach { (text, key, expected) ->
            value = text
            node("field").requestFocus()
            node("field").performKeyInput { pressKey(key) }
            node(expected).assertIsFocused()
        }
    }

    private fun show(content: @Composable () -> Unit) = compose.setContent { TsuyuTheme(content) }
    private fun node(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
    private fun pixels(tag: String) = node(tag).captureToImage().toPixelMap()
    private fun PixelMap.contains(color: Color) =
        (0 until width).any { x -> (0 until height).any { this[x, it] == color } }
}
