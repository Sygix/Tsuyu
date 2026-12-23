/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.host

import android.os.Bundle
import android.os.Parcel
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.lifecycle.ViewModel
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.start.forgetGraph
import fr.sygix.tsuyu.ui.scaffold.Chrome
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.Hints
import fr.sygix.tsuyu.ui.scaffold.TsuyuScaffold
import fr.sygix.tsuyu.ui.scaffold.focusKey
import fr.sygix.tsuyu.ui.scaffold.rememberScreenFocus
import fr.sygix.tsuyu.ui.theme.TsuyuMotion
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

private val probes = mutableListOf<Probe>()

private class Probe(val io: BoundedIo) : ViewModel() {
    var cleared = false
    override fun onCleared() { cleared = true }
}

class HostActivity : ComponentActivity() {
    private val path = SavedPath(this)
    lateinit var host: TsuyuHost

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        host = TsuyuHost(this, path.stack(::finish)) { host ->
            entry<Home> {
                HomeExit(host.stack)
                val focus = rememberScreenFocus(host.frame(Home), FocusKey("home-main"))
                TsuyuScaffold(host.frame(Home), focus, null, Hints(), chrome = Chrome.None) {
                    for (id in listOf("home-main", "home-card")) {
                        Button({ host.open(SettingsDetails) }, Modifier.focusKey(focus, FocusKey(id)).testTag(id)) { Text(id) }
                    }
                }
            }
            entry<SettingsDetails> {
                val probe = destinationViewModel { graph -> Probe(graph.screenIo()) }
                if (probe !in probes) probes += probe
                val focus = rememberScreenFocus(host.frame(SettingsDetails), FocusKey("details-main"))
                TsuyuScaffold(host.frame(SettingsDetails), focus, "Details", Hints()) {
                    for (id in listOf("details-main", "details-author")) {
                        Button({ host.open(SettingsAuthor) }, Modifier.focusKey(focus, FocusKey(id)).testTag(id)) { Text(id) }
                    }
                }
            }
            entry<SettingsAuthor> {
                val focus = rememberScreenFocus(host.frame(SettingsAuthor), FocusKey("author-main"))
                TsuyuScaffold(host.frame(SettingsAuthor), focus, "Author", Hints()) {
                    Button({}, Modifier.focusKey(focus, FocusKey("author-main")).testTag("author-main")) { Text("author") }
                }
            }
            for (section in listOf(SettingsOverview, HelpOverview)) {
                val id = "${section.section.name.lowercase()}-main"
                entry(section) {
                    val focus = rememberScreenFocus(host.frame(section), FocusKey(id))
                    TsuyuScaffold(host.frame(section), focus, id, Hints()) {
                        Button({}, Modifier.focusKey(focus, FocusKey(id)).testTag(id)) { Text(id) }
                    }
                }
            }
        }
        setContent { host.Display() }
    }
}

private object NoMotion : MotionDurationScale {
    override val scaleFactor = 0f
}

abstract class HostTest(motion: CoroutineContext) {
    @get:Rule val compose = createEmptyComposeRule(motion)
    private var controller: ActivityController<HostActivity>? = null
    private val activity get() = controller!!.get()
    protected val stack get() = activity.host.stack
    protected val finishing get() = activity.isFinishing

    @After fun close() {
        controller?.close()
        probes.clear()
        forgetGraph()
    }

    protected fun launch(state: Bundle? = null) {
        controller = Robolectric.buildActivity(HostActivity::class.java).also { if (state == null) it.setup() else it.setup(state) }
        compose.waitForIdle()
    }

    protected fun recreate() {
        controller!!.recreate()
        compose.waitForIdle()
    }

    protected fun restoreInANewProcess() {
        val state = Bundle()
        controller!!.pause().stop().saveInstanceState(state).destroy()
        forgetGraph()
        launch(state.parceled())
    }

    protected fun back() = compose.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
    protected fun press(key: Key) {
        compose.onNode(isFocused()).performKeyInput { pressKey(key) }
    }
    protected fun assertFocused(tag: String) {
        compose.onNodeWithTag(tag).assertIsFocused()
    }

    private fun Bundle.parceled(): Bundle {
        val parcel = Parcel.obtain()
        return try {
            parcel.writeBundle(this)
            parcel.setDataPosition(0)
            requireNotNull(parcel.readBundle(HostActivity::class.java.classLoader))
        } finally { parcel.recycle() }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
class TsuyuHostTest : HostTest(EmptyCoroutineContext) {
    @Test fun eachBackReturnsToTheControlThatOpenedTheScreen() {
        launch()
        assertFocused("home-main")
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        assertFocused("details-main")
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        assertFocused("author-main")
        back()
        assertFocused("details-author")
        back()
        assertFocused("home-card")
    }

    @Test fun twoQuickBacksFromASectionStopOnHomeAndAPressMadeOnHomeLeaves() {
        launch()
        press(Key.DirectionCenter)
        assertFocused("details-main")
        compose.mainClock.autoAdvance = false
        back()
        back()
        compose.mainClock.advanceTimeByFrame()
        back()
        assertEquals(Home, stack.top)
        assertFalse(finishing)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertFalse(finishing)
        back()
        assertTrue(finishing)
    }

    @Test fun backClosesTheRailBeforeLeavingTheScreen() {
        launch()
        press(Key.DirectionCenter)
        press(Key.DirectionLeft)
        back()
        assertFocused("details-main")
        assertEquals(listOf(Home, SettingsDetails), stack.path.toList())
        back()
        assertFocused("home-main")
    }

    @Test fun choosingAnotherSectionInTheRailResetsThePathUnderHome() {
        launch()
        press(Key.DirectionCenter)
        press(Key.DirectionLeft)
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        assertEquals(listOf(Home, HelpOverview), stack.path.toList())
        assertFocused("help-main")
        back()
        assertEquals(listOf(Home), stack.path.toList())
        assertFocused("home-main")
    }

    @Test fun choosingHomeInTheRailShowsHomeOnItsMainAction() {
        launch()
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        press(Key.DirectionLeft)
        repeat(3) { press(Key.DirectionUp) }
        press(Key.DirectionCenter)
        assertEquals(listOf(Home), stack.path.toList())
        assertFocused("home-main")
    }

    @Test fun choosingTheSameSectionFromASubPageOpensItsTopScreen() {
        launch()
        press(Key.DirectionCenter)
        press(Key.DirectionLeft)
        press(Key.DirectionCenter)
        assertEquals(listOf(Home, SettingsOverview), stack.path.toList())
        assertFocused("settings-main")
    }

    @Test fun aReopenedScreenGetsANewViewModelWithItsOwnIoAndRecreationKeepsIt() {
        launch()
        press(Key.DirectionCenter)
        compose.waitForIdle()
        recreate()
        val first = probes.single()
        assertFalse(first.cleared)
        back()
        compose.waitForIdle()
        assertTrue(first.cleared)
        press(Key.DirectionCenter)
        compose.waitForIdle()
        assertEquals(2, probes.size)
        assertNotSame(first.io, probes.last().io)
    }

    @Test fun thePathAndItsFocusSurviveANewProcess() {
        launch()
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        assertFocused("author-main")
        restoreInANewProcess()
        assertEquals(listOf(Home, SettingsDetails, SettingsAuthor), stack.path.toList())
        back()
        assertFocused("details-author")
        back()
        assertFocused("home-card")
    }

    @Test fun aKeyPressedDuringATransitionActsOnTheNewScreenAtOnce() {
        launch()
        compose.mainClock.autoAdvance = false
        press(Key.DirectionCenter)
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        compose.onNodeWithTag("home-main").assertExists()
        assertFocused("details-main")
        press(Key.DirectionDown)
        assertFocused("details-author")
        compose.onNodeWithTag("home-main").assertExists()
        compose.mainClock.advanceTimeBy(TsuyuMotion.NAVIGATION_MILLIS * 2L)
        compose.onNodeWithTag("home-main").assertDoesNotExist()
        assertFocused("details-author")
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
class StillHostTest : HostTest(NoMotion) {
    @Test fun screensAndRailChangeWithoutMotionWhenAnimationsAreOff() {
        launch()
        compose.mainClock.autoAdvance = false
        press(Key.DirectionCenter)
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        compose.onNodeWithTag("home-main").assertDoesNotExist()
        assertFocused("details-main")
        press(Key.DirectionLeft)
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        val expanded = compose.onNodeWithTag("rail").getUnclippedBoundsInRoot()
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(expanded, compose.onNodeWithTag("rail").getUnclippedBoundsInRoot())
    }
}
