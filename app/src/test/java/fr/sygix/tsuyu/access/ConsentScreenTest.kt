/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.graphics.Bitmap
import android.graphics.Color
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.KeyEvent as ComposeKeyEvent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyPress
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ui.capture
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "fr-w960dp-h540dp-xhdpi")
class ConsentScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var ui by mutableStateOf<ConsentUi>(ConsentUi.Loading)
    private val chosen = mutableListOf<ConsentChoice>()
    private var closed = 0

    private fun app(name: String) = AccessApp(name, Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) })
    private fun show(state: ConsentUi) {
        ui = state
        compose.setContent { ConsentScreen(ui, { chosen += it }, { closed++ }) }
        compose.waitForIdle()
    }
    private fun send(action: Int, code: Int = KeyEvent.KEYCODE_DPAD_CENTER, repeat: Int = 0) {
        compose.onRoot().performKeyPress(ComposeKeyEvent(KeyEvent(0, 0, action, code, repeat)))
        compose.waitForIdle()
    }
    private fun press(code: Int) { send(KeyEvent.ACTION_DOWN, code); send(KeyEvent.ACTION_UP, code) }

    @Test fun theFourChoicesAreReachableInOrderAndEachIsSentUnchanged() {
        show(ConsentUi.Asking(listOf(app("SygixOs"))))
        compose.onNodeWithText("SygixOs").assertIsDisplayed()
        compose.capture("CONS.1")
        for (label in listOf("Toujours autoriser", "Jusqu’à la déconnexion", "Jusqu’à l’arrêt de Tsuyu", "Refuser")) {
            compose.onNode(hasClickAction() and hasText(label)).assertIsFocused()
            press(KeyEvent.KEYCODE_DPAD_UP)
            press(KeyEvent.KEYCODE_DPAD_DOWN)
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            press(KeyEvent.KEYCODE_DPAD_RIGHT)
        }
        assertEquals(listOf(ConsentChoice.PERMANENT, ConsentChoice.CONNECTION, ConsentChoice.UNTIL_STOP, ConsentChoice.REFUSE), chosen)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        compose.onNode(hasClickAction() and hasText("Refuser")).assertIsFocused()
        repeat(5) { press(KeyEvent.KEYCODE_DPAD_LEFT) }
        compose.onNode(hasClickAction() and hasText("Toujours autoriser")).assertIsFocused()
        assertEquals(0, closed)
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        assertEquals(1, closed)
    }

    @Test fun aPressStartedBeforeTheChoicesWereShownNeverGrants() {
        show(ConsentUi.Loading)
        send(KeyEvent.ACTION_DOWN)
        ui = ConsentUi.Asking(listOf(app("SygixOs")))
        compose.waitForIdle()
        send(KeyEvent.ACTION_DOWN, repeat = 1)
        send(KeyEvent.ACTION_DOWN, repeat = 2)
        send(KeyEvent.ACTION_UP)
        assertEquals(emptyList<ConsentChoice>(), chosen)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(ConsentChoice.PERMANENT), chosen)
    }

    @Test fun everyApplicationOfASharedIdentityIsNamedWithTheGroupNote() {
        show(ConsentUi.Asking(listOf(app("Flicky"), app("Fluffy"), app("Flow"))))
        listOf("Flicky", "Fluffy", "Flow").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("Ces applications partagent un accès\u00a0: autoriser ou retirer concerne tout le groupe.").assertIsDisplayed()
        ui = ConsentUi.Asking(listOf(app("Flicky"), app("Fluffy")))
        compose.waitForIdle()
        compose.capture("CONS.2")
    }

    @Test fun aRequestThatCannotBeAnsweredOnlyOffersToClose() {
        show(ConsentUi.Failed(ConsentFailure.EXPIRED))
        for ((index, failure) in ConsentFailure.entries.withIndex()) {
            ui = ConsentUi.Failed(failure)
            compose.waitForIdle()
            compose.onNode(hasClickAction() and isEnabled()).assertIsFocused()
            compose.onNodeWithText("Fermer").assertIsFocused()
            compose.capture("CONS.${4 + index}")
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            assertEquals(index + 1, closed)
        }
        assertEquals(emptyList<ConsentChoice>(), chosen)
    }

    @Test fun nothingCanBeChosenWhileTheRequestIsRead() {
        show(ConsentUi.Loading)
        compose.onAllNodesWithText("Toujours autoriser").assertCountEquals(0)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(emptyList<ConsentChoice>() to 0, chosen to closed)
    }
}
