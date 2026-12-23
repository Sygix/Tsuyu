/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.home

import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.lifecycle.Lifecycle
import fr.sygix.tsuyu.LostSetting
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.host.ApplicationsList
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.Home
import fr.sygix.tsuyu.host.SettingsBoot
import fr.sygix.tsuyu.host.Setup
import fr.sygix.tsuyu.host.TsuyuBackStack
import fr.sygix.tsuyu.host.TsuyuHost
import fr.sygix.tsuyu.persistence.StoredPersistence
import fr.sygix.tsuyu.setup.setupEntries
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.forgetGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-w960dp-h540dp-xhdpi")
class HomeDestinationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val fixture = HomeFixture(scope)
    private val path = mutableStateListOf<Destination>(Home)
    private lateinit var model: HomeViewModel
    private var left = 0

    @After fun stop() {
        scope.cancel()
        forgetGraph()
    }

    private fun show() {
        compose.runOnUiThread { model = fixture.home() }
        val host = TsuyuHost(compose.activity, TsuyuBackStack(path, mutableMapOf()) { left++ }) { host ->
            entry<Home> { HomeDestination(host, model) {} }
            entry<ApplicationsList> { }
            entry<SettingsBoot> { }
            setupEntries(host)
        }
        compose.setContent { host.Display() }
        compose.runOnUiThread { model.resume() }
        compose.waitForIdle()
    }
    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }
    private fun press(key: Key) = compose.onNode(isFocused()).performKeyInput { pressKey(key) }

    @Test fun backEndsTheWaitThenLeavesTheApp() {
        fixture.answered = false
        show()
        compose.runOnUiThread { model.act(HeroAction.START) }
        compose.waitForIdle()
        assertEquals(Phase.AUTHORIZING, fixture.coordinator.state.value.phase)
        back()
        assertEquals(Phase.STOPPED, fixture.coordinator.state.value.phase)
        assertEquals(0, left)
        back()
        assertEquals(1, left)
    }

    @Test fun configuringOpensTheAssistant() {
        fixture.storage.value = StoredPersistence()
        show()
        compose.onNode(hasClickAction() and hasText("Configurer")).assertIsFocused()
        press(Key.DirectionCenter)
        compose.waitForIdle()
        assertEquals(listOf(Home, Setup), path.toList())
        compose.onNode(hasText(compose.activity.getString(R.string.first_launch_welcome_title))).assertExists()
    }

    @Test fun aStartGoesOnWhileAnotherScreenIsOpen() {
        fixture.answered = false
        show()
        compose.onNode(hasClickAction() and hasText("Démarrer")).assertIsFocused()
        press(Key.DirectionCenter)
        compose.waitForIdle()
        compose.onNode(hasClickAction() and hasText("Annuler")).assertIsFocused()
        compose.onNode(hasClickAction() and hasText("Au démarrage")).performSemanticsAction(SemanticsActions.RequestFocus)
        press(Key.DirectionCenter)
        compose.waitForIdle()
        assertEquals(listOf(Home, SettingsBoot), path.toList())
        assertEquals(Phase.AUTHORIZING, fixture.coordinator.state.value.phase)
        compose.runOnUiThread { fixture.answer.complete(Unit) }
        compose.waitForIdle()
        back()
        assertEquals(1, fixture.launches)
        assertEquals(HomeHero.RUNNING, model.ui.value.hero)
        compose.onNode(hasText("Annuler")).assertDoesNotExist()
    }

    @Test fun comingBackRestoresTheBlockThatWasOpened() {
        fixture.server.value = fixture.live
        show()
        press(Key.DirectionUp)
        press(Key.DirectionCenter)
        compose.waitForIdle()
        assertEquals(listOf(Home, ApplicationsList), path.toList())
        back()
        compose.onNode(hasClickAction() and hasText("Tout voir")).assertIsFocused()
    }

    @Test fun aLossIsKeptWhenHomeIsOnlyRecreated() {
        fixture.lost.value = setOf(LostSetting.AUTHORIZATIONS)
        show()
        compose.onNode(hasText("Un problème a effacé vos autorisations.")).assertExists()
        compose.activityRule.scenario.recreate()
        assertTrue(fixture.clearedLosses.isEmpty())
    }

    @Test fun aLossIsForgottenOnceHomeIsLeft() {
        fixture.lost.value = setOf(LostSetting.AUTHORIZATIONS)
        show()
        assertTrue(fixture.clearedLosses.isEmpty())
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertEquals(listOf(setOf(LostSetting.AUTHORIZATIONS)), fixture.clearedLosses)
    }

    @Test fun aLossIsForgottenOnceAnotherScreenOpens() {
        fixture.server.value = fixture.live
        fixture.lost.value = setOf(LostSetting.SOURCES)
        show()
        press(Key.DirectionUp)
        assertTrue(fixture.clearedLosses.isEmpty())
        press(Key.DirectionCenter)
        compose.waitForIdle()
        assertEquals(listOf(setOf(LostSetting.SOURCES)), fixture.clearedLosses)
    }

    @Test fun aStopIsConfirmedAndBackReturnsToThePauseTile() {
        fixture.server.value = fixture.live
        show()
        val pause = compose.onNode(hasClickAction() and hasText("Pause"))
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        pause.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.onNodeWithTag("stop-keep").assertIsFocused()
        compose.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithTag("stop-confirmation").assertDoesNotExist()
        assertEquals(0, fixture.stopped)
        pause.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.onNodeWithTag("stop-keep").performKeyInput { pressKey(Key.DirectionRight) }
        compose.onNodeWithTag("stop-confirm").assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
        compose.onNodeWithTag("stop-confirmation").assertDoesNotExist()
        assertEquals(1, fixture.stopped)
    }
}
