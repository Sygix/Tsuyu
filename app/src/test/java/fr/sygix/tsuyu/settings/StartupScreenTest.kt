/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import fr.sygix.tsuyu.ipc.Preparation
import fr.sygix.tsuyu.persistence.FakePersistenceStorage
import fr.sygix.tsuyu.persistence.KeyRefreshOutcome
import fr.sygix.tsuyu.persistence.PersistenceController
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.start.Debugging
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.ServerAccess
import fr.sygix.tsuyu.start.ServerLauncher
import fr.sygix.tsuyu.start.StartCoordinator
import fr.sygix.tsuyu.start.StartState
import fr.sygix.tsuyu.start.SystemSettings
import fr.sygix.tsuyu.start.TestServerStub
import fr.sygix.tsuyu.start.direct
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.Section
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
class StartupScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val models = ViewModelStore()
    private val frame = ScreenFrame(Section.SETTINGS)
    private val off = PersistenceUi(loading = false, enabledKnown = true)
    private val ready = off.copy(enabled = true, uid = Preparation.READY, pkg = Preparation.READY, expiry = 604_800_000)

    @After fun cleanup() = models.clear()

    private fun startup(state: PersistenceUi, phase: Phase = Phase.RUNNING) = StartupPresenter.present(state, StartState(phase), false)
    private fun node(text: String) = compose.onNode(hasText(text) and hasClickAction())
    private fun press(text: String, key: Key) = node(text).performKeyInput { keyDown(key); keyUp(key) }

    @Test fun aHealthyStartupFocusesTheExpiryEntryAndReachesTurnOff() {
        val acted = mutableListOf<StartupAction>()
        var expiry = 0
        compose.setContent { StartupScreen(startup(ready), frame, { expiry++ }, acted::add) }
        node("Permanent authorization").assertIsFocused()
        press("Permanent authorization", Key.DirectionCenter)
        press("Permanent authorization", Key.DirectionRight)
        node("Turn off").assertIsFocused()
        press("Turn off", Key.DirectionUp)
        node("Repair startup").assertIsFocused()
        press("Repair startup", Key.DirectionDown)
        press("Turn off", Key.DirectionDown)
        node("Permanent authorization").assertIsFocused()
        press("Permanent authorization", Key.DirectionRight)
        press("Turn off", Key.DirectionCenter)
        assertEquals(1, expiry)
        assertEquals(listOf(StartupAction.DISABLE), acted)
    }

    @Test fun focusFollowsTheMainActionWhenTheFocusedOneDisappears() {
        val state = mutableStateOf(startup(ready.copy(keyRefresh = KeyRefreshOutcome.AUTHORIZATION_REQUIRED)))
        compose.setContent { StartupScreen(state.value, frame, {}, {}) }
        node("Renew authorization").assertIsFocused()
        press("Renew authorization", Key.DirectionDown)
        press("Repair startup", Key.DirectionDown)
        node("Turn off").assertIsFocused()
        compose.runOnIdle { state.value = startup(off) }
        node("Turn on").assertIsFocused()
        compose.runOnIdle { state.value = startup(off.copy(loading = true), Phase.AUTHORIZING) }
        node("Ask for authorization again").assertIsFocused()
        compose.runOnIdle { state.value = startup(off.copy(error = true)) }
        node("Repair startup").assertIsFocused()
    }

    @Test fun theExpiryPageStartsOnKeepingTheSettingAndNeverOnRemovingIt() {
        val state = mutableStateOf(StartupPresenter.expiry(ready, false))
        val acted = mutableListOf<ExpiryAction>()
        compose.setContent { ExpiryScreen(state.value, frame, acted::add) }
        node("Keep the current setting").assertIsFocused()
        press("Keep the current setting", Key.DirectionDown)
        node("Remove the time limit").assertIsFocused()
        press("Remove the time limit", Key.DirectionCenter)
        assertEquals(listOf(ExpiryAction.REMOVE), acted)
        compose.runOnIdle { state.value = StartupPresenter.expiry(ready.copy(expiry = 0), true) }
        node("Keep the current setting").assertIsFocused()
        compose.runOnIdle { state.value = StartupPresenter.expiry(ready.copy(expiry = null, error = true), true) }
        node("Refresh").assertIsFocused()
    }

    @Test fun turningStartupOnAndOffOnATelevisionKeepsTheRailClosed() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        compose.activityRule.scenario.recreate()
        assertFalse(compose.activity.window.decorView.isInTouchMode)
        val storage = FakePersistenceStorage()
        val server = object : TestServerStub() {
            override fun preparePersistence() = Bundle().apply { putString("uid", "READY"); putString("package", "READY"); putBoolean("schedulable", true) }
            override fun getPersistence() = preparePersistence().apply { putLong("expiry", 604_800_000) }
        }
        val coordinator = StartCoordinator(
            object : SystemSettings { override fun read() = true to Debugging.ENABLED },
            object : ServerAccess { override suspend fun alive() = true },
            object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit }, direct,
        )
        val controller = PersistenceController(storage, coordinator, { server }, direct)
        runBlocking { controller.refresh() }
        val model = StartupViewModel(controller)
        models.put("model", model)
        compose.setContent { StartupScreen(model.ui.collectAsState().value, frame, {}, model::act) }
        node("Turn on").assertIsFocused()
        val rail = compose.onNodeWithTag("rail").getUnclippedBoundsInRoot()
        repeat(2) {
            press("Turn on", Key.DirectionCenter)
            compose.waitForIdle()
            assertTrue(storage.value.enabled)
            node("Permanent authorization").assertIsFocused()
            assertEquals(rail, compose.onNodeWithTag("rail").getUnclippedBoundsInRoot())
            press("Permanent authorization", Key.DirectionRight)
            press("Turn off", Key.DirectionCenter)
            compose.waitForIdle()
            assertFalse(storage.value.enabled)
            node("Turn on").assertIsFocused()
            assertEquals(rail, compose.onNodeWithTag("rail").getUnclippedBoundsInRoot())
        }
    }

    @Test fun turningOffOrRemovingNeverTakesFocusBack() {
        val shown = mutableStateOf(startup(ready))
        val expiry = mutableStateOf(StartupPresenter.expiry(ready, false))
        val onExpiry = mutableStateOf(false)
        compose.setContent {
            if (onExpiry.value) ExpiryScreen(expiry.value, frame) {} else StartupScreen(shown.value, frame, {}, {})
        }
        press("Permanent authorization", Key.DirectionRight)
        press("Turn off", Key.DirectionCenter)
        compose.runOnIdle { shown.value = startup(off) }
        node("Turn on").assertIsFocused()
        compose.runOnIdle { shown.value = startup(ready) }
        node("Permanent authorization").assertIsFocused()
        compose.runOnIdle { onExpiry.value = true }
        press("Keep the current setting", Key.DirectionDown)
        press("Remove the time limit", Key.DirectionCenter)
        compose.runOnIdle { expiry.value = StartupPresenter.expiry(ready.copy(expiry = null, error = true), true) }
        compose.runOnIdle { expiry.value = StartupPresenter.expiry(ready, true) }
        node("Keep the current setting").assertIsFocused()
    }
}
