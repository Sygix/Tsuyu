/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.scaffold

import androidx.activity.ComponentActivity
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.host.Section
import fr.sygix.tsuyu.host.SettingsOverview
import fr.sygix.tsuyu.ui.capture
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "fr-w960dp-h540dp-xhdpi")
class TsuyuScaffoldTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val sections = mutableListOf<Section>()
    private var controls by mutableStateOf(listOf("first", "second"))
    private var main by mutableStateOf<String?>("first")
    private lateinit var focus: ScreenFocus

    @Test fun leftEntersTheRailOnTheActiveSectionAndMovesInItWithoutWrapping() {
        show()
        press(Key.DirectionLeft)
        rail("Paramètres").assertIsFocused()
        press(Key.DirectionDown)
        press(Key.DirectionDown)
        rail("Aide").assertIsFocused()
        repeat(5) { press(Key.DirectionUp) }
        rail("Accueil").assertIsFocused()
        assertEquals(emptyList<Section>(), sections)
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        assertEquals(listOf(Section.APPLICATIONS), sections)
    }

    @Test fun rightAndBackCloseTheRailOnTheControlItWasOpenedFrom() {
        show()
        press(Key.DirectionDown)
        for (close in listOf({ press(Key.DirectionRight) }, { back() })) {
            press(Key.DirectionLeft)
            rail("Paramètres").assertIsFocused()
            close()
            compose.onNodeWithTag("second").assertIsFocused()
            assertHints("Menu", "Parcourir", "Choisir", "Retour aux paramètres")
        }
    }

    @Test fun aControlLostWhileTheRailIsOpenGivesWayToTheMainActionOnReturn() {
        show()
        press(Key.DirectionDown)
        press(Key.DirectionLeft)
        controls = listOf("first")
        compose.waitForIdle()
        rail("Paramètres").assertIsFocused()
        press(Key.DirectionRight)
        compose.onNodeWithTag("first").assertIsFocused()
    }

    @Test fun choosingTheSectionAlreadyShownClosesTheRailOnItsMainAction() {
        show()
        press(Key.DirectionDown)
        press(Key.DirectionLeft)
        press(Key.DirectionCenter)
        compose.onNodeWithTag("first").assertIsFocused()
    }

    @Test fun dimmedChromeKeepsFocusInTheContentAndOffersNoMenu() {
        show(Chrome.Dimmed, Hints("Choisir", "Étape précédente"))
        press(Key.DirectionLeft)
        compose.onNodeWithTag("first").assertIsFocused()
        assertHints("Parcourir", "Choisir", "Étape précédente")
        compose.capture("SCAFFOLD.dimmed")
    }

    @Test fun theHintBarFollowsFocusIntoTheRailAndLeavesOutKeysWithoutEffect() {
        show()
        compose.capture("SCAFFOLD.content")
        press(Key.DirectionLeft)
        assertHints("Changer de section", "Ouvrir", "Fermer le menu")
        compose.capture("SCAFFOLD.rail")
        press(Key.DirectionRight)
        controls = listOf("first")
        compose.waitForIdle()
        assertHints("Menu", "Choisir", "Retour aux paramètres")
    }

    @Test fun focusRestsOnTheActiveEntryUntilTheContentHasAControl() {
        controls = emptyList()
        main = null
        show()
        rail("Paramètres").assertIsFocused()
        assertHints("Changer de section", "Ouvrir", "Retour aux paramètres")
        controls = listOf("first", "second")
        main = "second"
        compose.waitForIdle()
        compose.onNodeWithTag("second").assertIsFocused()
        assertHints("Menu", "Parcourir", "Choisir", "Retour aux paramètres")
    }

    @Test fun aRequestedFocusIsGivenEachTimeItIsAsked() {
        show()
        repeat(2) {
            compose.runOnIdle { focus.request(FocusKey("second")) }
            compose.waitForIdle()
            compose.onNodeWithTag("second").assertIsFocused()
            press(Key.DirectionUp)
            compose.onNodeWithTag("first").assertIsFocused()
        }
    }

    @Test fun tallContentScrollsToItsEndsWhileTheRailAndHintBarStay() {
        show {
            Control("first")
            Text("Cette autorisation reste valable jusqu’à la prochaine déconnexion. ".repeat(20), Modifier.fillMaxWidth().testTag("long"))
            Control("second")
            Box(Modifier.height(600.dp).fillMaxWidth().testTag("tail"))
        }
        val rail = bounds("rail")
        val hints = bounds("hint-bar")
        val long = bounds("long")
        assertTrue(long.top >= bounds("first").bottom)
        assertTrue(bounds("second").top >= long.bottom)
        press(Key.DirectionDown)
        compose.onNodeWithTag("second").assertIsFocused().assertIsDisplayed()
        repeat(6) { press(Key.DirectionDown) }
        compose.onNodeWithTag("second").assertIsFocused()
        assertTrue(bounds("tail").bottom <= hints.top)
        repeat(12) { press(Key.DirectionUp) }
        compose.onNodeWithTag("first").assertIsFocused()
        compose.onNodeWithTag("screen-title").assertIsDisplayed()
        assertEquals(rail, bounds("rail"))
        assertEquals(hints, bounds("hint-bar"))
    }

    @Config(qualifiers = "it-w960dp-h540dp-xhdpi")
    @Test fun theLongestHintsStayOnOneLineInsideTheScreen() {
        val back = compose.activity.getString(R.string.hint_back_troubleshooting)
        show(hints = Hints("Scegli", back))
        val hints = compose.onAllNodes(
            hasAnyAncestor(hasTestTag("hint-bar")) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true,
        ).fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(4, hints.size)
        assertEquals(1, hints.map { it.height }.distinct().size)
        hints.zipWithNext { one, next -> assertTrue(one.right < next.left) }
        assertTrue(hints.last().right <= compose.activity.resources.displayMetrics.widthPixels - bounds("rail").left.value * 2)
    }

    @Test fun aBlockTallerThanTheScreenIsScrolledThroughBeforeFocusLeavesIt() {
        show {
            Control("first")
            Box(Modifier.focusKey(focus, FocusKey("block")).focusable().fillMaxWidth().height(900.dp).testTag("block"))
            Control("second")
        }
        press(Key.DirectionDown)
        var presses = 0
        while (compose.onAllNodes(hasTestTag("block") and isFocused()).fetchSemanticsNodes().isNotEmpty() && presses < 10) {
            press(Key.DirectionDown)
            presses++
        }
        assertTrue("left after $presses presses", presses in 3..9)
        compose.onNodeWithTag("second").assertIsFocused()
    }

    private fun show(
        chrome: Chrome = Chrome.Full,
        hints: Hints = Hints("Choisir"),
        content: @Composable ColumnScope.() -> Unit = { controls.forEach { Control(it) } },
    ) {
        val frame = ScreenFrame(Section.SETTINGS, SettingsOverview, onSection = { sections += it })
        compose.setContent {
            focus = rememberScreenFocus(frame, main?.let(::FocusKey))
            TsuyuScaffold(frame, focus, "Titre", hints, chrome = chrome, content = content)
        }
        compose.waitForIdle()
    }

    @Composable
    private fun Control(id: String) = Button({}, Modifier.focusKey(focus, FocusKey(id)).testTag(id)) { Text(id) }

    private fun press(key: Key) {
        compose.onNode(isFocused()).performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()

    private fun rail(label: String) = compose.onNode(hasTestTag("rail-item") and (hasText(label) or hasContentDescription(label)))

    private fun assertHints(vararg expected: String) {
        val shown = compose.onAllNodes(
            hasAnyAncestor(hasTestTag("hint-bar")) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true,
        ).fetchSemanticsNodes().map { node -> node.config[SemanticsProperties.Text].joinToString("") }
        assertEquals(expected.toList(), shown)
    }
}
