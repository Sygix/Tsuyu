/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.scaffold

import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import fr.sygix.tsuyu.host.backLabel
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.host.SettingsOverview
import fr.sygix.tsuyu.ui.capture
import fr.sygix.tsuyu.ui.theme.ActionButton
import fr.sygix.tsuyu.ui.theme.TsuyuSpacing
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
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

    @Test fun focusRestsOnTheContentUntilItHasAControl() {
        controls = emptyList()
        main = null
        show()
        assertResting()
        assertHints("Menu", "Retour aux paramètres")
        press(Key.DirectionCenter)
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        assertResting()
        controls = listOf("first", "second")
        main = "second"
        compose.waitForIdle()
        compose.onNodeWithTag("second").assertIsFocused()
        assertHints("Menu", "Parcourir", "Choisir", "Retour aux paramètres")
    }

    @Test fun leftOpensTheRailFromAnEmptyContentAndRightOrBackReturnToIt() {
        controls = emptyList()
        show()
        for (close in listOf({ press(Key.DirectionRight) }, { back() }, { press(Key.DirectionCenter) })) {
            press(Key.DirectionLeft)
            rail("Paramètres").assertIsFocused()
            assertHints("Changer de section", "Ouvrir", "Fermer le menu")
            close()
            assertResting()
        }
    }

    @Test fun contentWithoutAControlStillScrolls() {
        show { Text("Cette autorisation reste valable jusqu’à la prochaine déconnexion. ".repeat(60), Modifier.fillMaxWidth()) }
        assertResting()
        press(Key.DirectionDown)
        assertTrue(scrolled() > 0f)
        assertResting()
        repeat(5) { press(Key.DirectionUp) }
        assertEquals(0f, scrolled())
        assertResting()
    }

    @Test fun onATelevisionNoLostControlOpensTheRail() {
        television()
        controls = listOf("first", "enable")
        show()
        val closed = bounds("rail")
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        for ((shown, focused) in listOf(
            listOf("first") to "first", listOf("first", "enable") to "enable", listOf("repair", "disable") to "repair",
            emptyList<String>() to null, listOf("repair", "enable") to "enable",
        )) {
            main = shown.firstOrNull()
            controls = shown
            compose.waitForIdle()
            if (focused == null) assertResting() else compose.onNodeWithTag(focused).assertIsFocused()
            assertEquals(closed, bounds("rail"))
        }
    }

    @Test fun okHeldOnAControlThatDisappearsActsOnNothingElse() {
        television()
        val pressed = mutableListOf<String>()
        show { controls.forEach { id -> key(id) { ActionButton(id, { pressed += id }, Modifier.focusKey(focus, FocusKey(id)).testTag(id)) } } }
        compose.onNodeWithTag("first").performKeyInput { keyDown(Key.DirectionCenter) }
        controls = emptyList()
        compose.waitForIdle()
        assertResting()
        controls = listOf("second")
        compose.waitForIdle()
        compose.onNodeWithTag("second").assertIsFocused().performKeyInput { keyUp(Key.DirectionCenter) }
        assertEquals(emptyList<String>(), pressed)
        press(Key.DirectionCenter)
        assertEquals(listOf("second"), pressed)
    }

    @Test fun controlsThatComeBackGiveFocusToTheControlItLeft() {
        show()
        press(Key.DirectionDown)
        compose.onNodeWithTag("second").assertIsFocused()
        controls = emptyList()
        compose.waitForIdle()
        assertResting()
        controls = listOf("first", "second")
        compose.waitForIdle()
        compose.onNodeWithTag("second").assertIsFocused()
    }

    @Test fun controlsThatAppearLeaveFocusInTheRailTheUserEntered() {
        controls = emptyList()
        show()
        press(Key.DirectionLeft)
        controls = listOf("second")
        compose.waitForIdle()
        rail("Paramètres").assertIsFocused()
        press(Key.DirectionDown)
        rail("Aide").assertIsFocused()
        controls = listOf("first", "second")
        compose.waitForIdle()
        rail("Aide").assertIsFocused()
        assertHints("Changer de section", "Ouvrir", "Fermer le menu")
        press(Key.DirectionRight)
        compose.onNodeWithTag("first").assertIsFocused()
    }

    @Test fun aControlDisabledWhileFocusedGivesWayToTheMainAction() {
        var enabled by mutableStateOf(true)
        show {
            Control("first")
            Box(Modifier.focusKey(focus, FocusKey("busy"), enabled).focusable().size(100.dp).testTag("busy"))
        }
        press(Key.DirectionDown)
        compose.onNodeWithTag("busy").assertIsFocused()
        enabled = false
        compose.waitForIdle()
        compose.onNodeWithTag("first").assertIsFocused()
    }

    @Test fun contentStartsAtTheSameHeightWithOrWithoutASubtitle() {
        var subtitle by mutableStateOf<String?>("Sous-titre")
        var compact by mutableStateOf(false)
        val frame = ScreenFrame(Section.SETTINGS, SettingsOverview.backLabel)
        compose.setContent {
            focus = rememberScreenFocus(frame, null)
            TsuyuScaffold(frame, focus, "Titre", Hints(), subtitle = subtitle, compact = compact) {
                Box(Modifier.size(100.dp).testTag("block"))
            }
        }
        compose.onNodeWithTag("block").assertTopPositionInRootIsEqualTo(115.dp)
        subtitle = null
        compose.onNodeWithTag("block").assertTopPositionInRootIsEqualTo(115.dp)
        subtitle = "Sous-titre"
        compact = true
        compose.onNodeWithTag("block").assertTopPositionInRootIsEqualTo(105.dp)
    }

    @Test fun backClosesTheRailBeforeAnyHandlerOfTheScreenEvenOneThatAppearsLater() {
        var late by mutableStateOf(false)
        var handled = 0
        show {
            Control("first")
            if (late) BackHandler { handled++ }
        }
        press(Key.DirectionLeft)
        late = true
        compose.waitForIdle()
        back()
        compose.onNodeWithTag("first").assertIsFocused()
        assertEquals(0, handled)
        back()
        assertEquals(1, handled)
    }

    @Test fun backGoesToTheRailThenToTheScreenThenToTheHostOnceItIsLeaving() {
        val calls = mutableListOf<String>()
        var top = true
        val frame = ScreenFrame(Section.SETTINGS, SettingsOverview.backLabel, onTop = { top }, onBack = { calls += "host" })
        compose.setContent {
            focus = rememberScreenFocus(frame, FocusKey("first"))
            TsuyuScaffold(frame, focus, "Titre", Hints(), onBack = { calls += "screen" }) { Control("first") }
        }
        compose.waitForIdle()
        press(Key.DirectionLeft)
        back()
        assertEquals(emptyList<String>(), calls)
        back()
        top = false
        back()
        assertEquals(listOf("screen", "host"), calls)
    }

    @Test fun theFirstRemainingControlTakesFocusWhenTheMainActionIsUnknown() {
        main = "gone"
        show(Chrome.Dimmed)
        compose.onNodeWithTag("first").assertIsFocused()
        controls = listOf("third", "second")
        compose.waitForIdle()
        compose.onNodeWithTag("third").assertIsFocused()
    }

    @Test fun aTargetThatRefusesFocusGivesWayToTheNextOne() {
        main = "dead"
        show {
            Box(Modifier.focusKey(focus, FocusKey("dead")).size(50.dp))
            Control("first")
        }
        for (close in listOf({ press(Key.DirectionRight) }, { back() })) {
            press(Key.DirectionLeft)
            rail("Paramètres").assertIsFocused()
            close()
            compose.onNodeWithTag("first").assertIsFocused()
        }
    }

    @Test fun aScreenThatGetsItsControlsAfterItsFirstFrameNeverOpensTheRail() {
        controls = emptyList()
        compose.mainClock.autoAdvance = false
        val frame = ScreenFrame(Section.SETTINGS, SettingsOverview.backLabel)
        compose.setContent {
            focus = rememberScreenFocus(frame, FocusKey("first"))
            LaunchedEffect(Unit) { withFrameNanos { }; controls = listOf("first") }
            TsuyuScaffold(frame, focus, "Titre", Hints()) { controls.forEach { Control(it) } }
        }
        val widths = List(10) {
            compose.mainClock.advanceTimeByFrame()
            bounds("rail").run { right - left }
        }
        assertEquals(1, widths.distinct().size)
        compose.onNodeWithTag("first").assertIsFocused()
    }

    @Test fun aRestoredRowThatRegistersLateStillTakesFocusAndKeepsItsPlaceMeanwhile() {
        controls = listOf("chip", "main")
        val recorded = showRestored("row")
        compose.onNodeWithTag("main").assertIsFocused()
        assertEquals(emptyList<String>(), recorded)
        controls = listOf("chip", "main", "row")
        compose.waitForIdle()
        compose.onNodeWithTag("row").assertIsFocused()
    }

    @Test fun aRestoredRowThatRegistersLateLeavesFocusWhereTheUserMovedOrPressed() {
        controls = listOf("chip", "main")
        val recorded = showRestored("row")
        press(Key.DirectionUp)
        controls = listOf("chip", "main", "row")
        compose.waitForIdle()
        compose.onNodeWithTag("chip").assertIsFocused()
        assertEquals(listOf("chip"), recorded)
    }

    @Test fun pressingAControlTheScaffoldFocusedMakesItTheUsersChoice() {
        controls = listOf("chip", "main")
        val recorded = showRestored("row")
        press(Key.DirectionCenter)
        controls = listOf("chip", "main", "row")
        compose.waitForIdle()
        compose.onNodeWithTag("main").assertIsFocused()
        assertEquals(listOf("main"), recorded)
    }

    @Test fun aRequestWaitsForItsControl() {
        show()
        compose.runOnIdle { focus.request(FocusKey("late")) }
        compose.waitForIdle()
        compose.onNodeWithTag("first").assertIsFocused()
        controls = listOf("first", "second", "late")
        compose.waitForIdle()
        compose.onNodeWithTag("late").assertIsFocused()
    }

    @Test fun aSectionThatCannotOpenLeavesFocusOnItsRailEntry() {
        show()
        press(Key.DirectionDown)
        press(Key.DirectionLeft)
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        assertEquals(listOf(Section.HELP), sections)
        rail("Aide").assertIsFocused()
        press(Key.DirectionRight)
        compose.onNodeWithTag("second").assertIsFocused()
    }

    @Test fun focusReturnsToAPressedActionThatDisappearedWhileBusy() {
        controls = listOf("toggle", "install")
        main = "install"
        show()
        press(Key.DirectionCenter)
        controls = listOf("toggle")
        main = "toggle"
        compose.waitForIdle()
        compose.onNodeWithTag("toggle").assertIsFocused()
        controls = listOf("toggle", "install")
        main = "install"
        compose.waitForIdle()
        compose.onNodeWithTag("install").assertIsFocused()
    }

    @Test fun focusGoesToTheNewMainActionThatReplacesAPressedOne() {
        controls = listOf("stop", "qr")
        main = "stop"
        show()
        press(Key.DirectionCenter)
        controls = listOf("qr")
        main = "qr"
        compose.waitForIdle()
        compose.onNodeWithTag("qr").assertIsFocused()
        controls = listOf("start", "qr")
        main = "start"
        compose.waitForIdle()
        compose.onNodeWithTag("start").assertIsFocused()
    }

    @Test fun aReplacementTheUserMovedToOrPressedKeepsFocus() {
        for (act in listOf({ press(Key.DirectionCenter) }, { press(Key.DirectionDown); press(Key.DirectionUp) })) {
            controls = listOf("toggle", "other", "install")
            main = "install"
            if (!::focus.isInitialized) show() else compose.runOnIdle { focus.request(FocusKey("install")) }
            compose.waitForIdle()
            compose.onNodeWithTag("install").assertIsFocused()
            controls = listOf("toggle", "other")
            main = "toggle"
            compose.waitForIdle()
            compose.onNodeWithTag("toggle").assertIsFocused()
            act()
            controls = listOf("toggle", "other", "install")
            main = "install"
            compose.waitForIdle()
            compose.onNodeWithTag("toggle").assertIsFocused()
        }
    }

    @Test fun aReplacementStaysFocusedWhileTheOkKeyIsHeldOnIt() {
        controls = listOf("toggle", "install")
        main = "install"
        show()
        controls = listOf("toggle")
        main = "toggle"
        compose.waitForIdle()
        compose.onNodeWithTag("toggle").assertIsFocused().performKeyInput { keyDown(Key.DirectionCenter) }
        controls = listOf("toggle", "install")
        main = "install"
        compose.waitForIdle()
        compose.onNodeWithTag("toggle").assertIsFocused().performKeyInput { keyUp(Key.DirectionCenter) }
        compose.waitForIdle()
        compose.onNodeWithTag("toggle").assertIsFocused()
    }

    @Test fun theNeighbourOfARemovedRowKeepsFocusWhenTheListChangesAgain() {
        controls = listOf("chip", "row-1", "row-2", "row-3")
        main = "row-1"
        show()
        press(Key.DirectionDown)
        controls = listOf("chip", "row-1", "row-3")
        main = "row-3"
        compose.waitForIdle()
        compose.onNodeWithTag("row-3").assertIsFocused()
        controls = listOf("chip", "row-0", "row-1", "row-3", "row-4")
        compose.waitForIdle()
        compose.onNodeWithTag("row-3").assertIsFocused()
    }

    @Test fun aFocusedControlThatIsRecreatedKeepsFocus() {
        show()
        press(Key.DirectionDown)
        controls = listOf("first", "between", "second")
        compose.waitForIdle()
        compose.onNodeWithTag("second").assertIsFocused()
    }

    @Test fun aFallbackNamedByTheScreenKeepsFocusWhenTheMainActionChanges() {
        controls = listOf("delete", "safe", "main")
        val frame = ScreenFrame(Section.SETTINGS, SettingsOverview.backLabel)
        compose.setContent {
            focus = rememberScreenFocus(frame, main?.let(::FocusKey)) { FocusKey("safe") }
            TsuyuScaffold(frame, focus, "Titre", Hints()) { controls.forEach { Control(it) } }
        }
        main = "delete"
        compose.waitForIdle()
        compose.onNodeWithTag("delete").assertIsFocused()
        controls = listOf("safe", "main")
        main = "main"
        compose.waitForIdle()
        compose.onNodeWithTag("safe").assertIsFocused()
        controls = listOf("safe", "main", "other")
        main = "other"
        compose.waitForIdle()
        compose.onNodeWithTag("safe").assertIsFocused()
    }

    @Test fun aDestructiveControlNeverGetsFocusBackByItself() {
        controls = listOf("remove", "first", "main")
        main = "main"
        show(content = destructive("remove"))
        press(Key.DirectionUp)
        press(Key.DirectionUp)
        compose.onNodeWithTag("remove").assertIsFocused()
        press(Key.DirectionLeft)
        press(Key.DirectionRight)
        compose.onNodeWithTag("remove").assertIsFocused()
        controls = listOf("first", "main")
        compose.waitForIdle()
        compose.onNodeWithTag("main").assertIsFocused()
        controls = listOf("remove", "first", "main")
        main = "remove"
        compose.waitForIdle()
        compose.onNodeWithTag("main").assertIsFocused()
        controls = listOf("remove", "first")
        compose.waitForIdle()
        compose.onNodeWithTag("first").assertIsFocused()
        controls = listOf("remove")
        compose.waitForIdle()
        compose.onNodeWithTag("remove").assertIsFocused()
        controls = listOf("remove", "first")
        compose.waitForIdle()
        compose.onNodeWithTag("first").assertIsFocused()
    }

    @Test fun aDestructiveControlIsNotRestoredWhenTheScreenIsOpenedAgain() {
        controls = listOf("remove", "main")
        showRestored("remove", destructive("remove"))
        compose.onNodeWithTag("main").assertIsFocused()
    }

    @Test fun aDestructiveMainActionTakesOnlyTheFirstFocus() {
        controls = listOf("stop", "qr")
        main = "stop"
        show(content = destructive("stop"))
        compose.onNodeWithTag("stop").assertIsFocused()
        press(Key.DirectionCenter)
        controls = listOf("start", "qr")
        main = "start"
        compose.waitForIdle()
        compose.onNodeWithTag("start").assertIsFocused()
        press(Key.DirectionCenter)
        controls = listOf("stop", "qr")
        main = "stop"
        compose.waitForIdle()
        compose.onNodeWithTag("qr").assertIsFocused()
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

    @Test fun lazyRowsAreReachedOneByOneAndTheTitleComesBackAtTheTop() {
        showRows(30)
        compose.onNodeWithTag("chip").assertIsFocused()
        compose.onNodeWithTag("row-29").assertDoesNotExist()
        repeat(30) {
            press(Key.DirectionDown)
            compose.onNodeWithTag("row-$it").assertIsFocused().assertIsDisplayed()
        }
        repeat(32) { press(Key.DirectionUp) }
        compose.onNodeWithTag("chip").assertIsFocused()
        compose.onNodeWithTag("screen-title").assertIsDisplayed()
    }

    @Test fun onATelevisionAPageScrollsOnlyToShowTheFocusedControlAndTheNextOne() {
        television()
        controls = List(20) { "row-$it" }
        main = "row-2"
        show()
        browse(controls.drop(2), controls.asReversed())
    }

    @Test fun onATelevisionALazyPageScrollsOnlyToShowTheFocusedRowAndTheNextOne() {
        television()
        showRows(30)
        val rows = List(30) { "row-$it" }
        browse(listOf("chip") + rows, rows.asReversed() + "chip")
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
        val frame = ScreenFrame(Section.SETTINGS, SettingsOverview.backLabel, onSection = { sections += it })
        compose.setContent {
            focus = rememberScreenFocus(frame, main?.let(::FocusKey))
            TsuyuScaffold(frame, focus, "Titre", hints, chrome = chrome, content = content)
        }
        compose.waitForIdle()
    }

    private fun showRows(count: Int) {
        val frame = ScreenFrame(Section.SETTINGS, SettingsOverview.backLabel)
        compose.setContent {
            focus = rememberScreenFocus(frame, FocusKey("chip"))
            val rows = ScreenRows(rememberLazyListState()) { items(count) { Control("row-$it") } }
            TsuyuScaffold(frame, focus, "Titre", Hints(), rows = rows) { Control("chip") }
        }
        compose.waitForIdle()
    }

    private fun assertResting() {
        compose.onNodeWithTag("screen-content").assertIsFocused()
        compose.onAllNodes(isFocused()).assertCountEquals(1)
    }

    private fun television() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        compose.activityRule.scenario.recreate()
        assertFalse(compose.activity.window.decorView.isInTouchMode)
        shadowOf(compose.activity.application.packageManager).setSystemFeature(PackageManager.FEATURE_LEANBACK, true)
    }

    private fun browse(down: List<String>, up: List<String>) {
        assertEquals(0f, scrolled())
        assertWhole(down.first())
        browse(Key.DirectionDown, down)
        browse(Key.DirectionUp, up)
        assertEquals(0f, scrolled())
        compose.onNodeWithTag("screen-title").assertIsDisplayed()
    }

    private fun browse(key: Key, order: List<String>) = order.zipWithNext().forEachIndexed { index, (from, to) ->
        step(key, from, to)
        order.getOrNull(index + 2)?.let { compose.onNodeWithTag(it).assertIsDisplayed() }
    }

    private fun step(key: Key, from: String, to: String) {
        val shown = compose.onAllNodesWithTag(to).fetchSemanticsNodes().isNotEmpty() && whole(to)
        val before = scrolled()
        press(key)
        compose.onNodeWithTag(to).assertIsFocused()
        assertWhole(to)
        if (shown && to != controls.first() && to != "chip") assertEquals("$from to $to", before, scrolled())
    }

    private fun scrolled() = compose.onNodeWithTag("screen-content").fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    private fun whole(tag: String) = bounds(tag).let { it.top >= TsuyuSpacing.xs && it.bottom <= 540.dp - TsuyuSpacing.hintArea - TsuyuSpacing.xs }

    private fun assertWhole(tag: String) = assertTrue("$tag at ${bounds(tag)}", whole(tag))

    private fun showRestored(
        key: String,
        content: @Composable ColumnScope.() -> Unit = { controls.forEach { Control(it) } },
    ): List<String> {
        val recorded = mutableListOf<String>()
        val frame = ScreenFrame(Section.SETTINGS, SettingsOverview.backLabel, FocusKey(key), onFocused = { recorded += it.id })
        compose.setContent {
            focus = rememberScreenFocus(frame, FocusKey("main"))
            TsuyuScaffold(frame, focus, "Titre", Hints(), content = content)
        }
        compose.waitForIdle()
        return recorded
    }

    @Composable
    private fun Control(id: String, returns: Boolean = true) =
        key(id) { Button({}, Modifier.focusKey(focus, FocusKey(id), returns = returns).testTag(id)) { Text(id) } }

    private fun destructive(id: String): @Composable ColumnScope.() -> Unit = { controls.forEach { Control(it, returns = it != id) } }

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
