/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.distribution.UpdateSummary
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.SettingsDetails
import fr.sygix.tsuyu.host.SettingsLanguage
import fr.sygix.tsuyu.persistence.ManualPause
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.start.ManualServiceStatus
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartState
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.Section
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
class SettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    private val frame = ScreenFrame(Section.SETTINGS)
    private val summary = UpdateSummary(R.string.updates_title)
    private val running = ui(Phase.RUNNING)
    private val paused = ui(Phase.STOPPED, ManualPause.ACTIVE)
    private val opened = mutableListOf<Destination>()
    private val acted = mutableListOf<ServiceAction>()

    private fun ui(phase: Phase, pause: ManualPause = ManualPause.INACTIVE, updates: UpdateSummary? = null, confirming: Boolean = false) =
        SettingsPresenter.present(StartState(phase), ManualServiceStatus.IDLE, pause, phase == Phase.RUNNING, PersistenceUi(), updates, confirming)

    private fun node(text: String) = compose.onNode(hasText(text, substring = true) and hasClickAction())
    private fun press(text: String, key: Key) = node(text).performKeyInput { keyDown(key); keyUp(key) }

    private fun pressTile(state: String) =
        compose.onNode(hasText(state) and hasClickAction()).performKeyInput { keyDown(Key.DirectionCenter); keyUp(Key.DirectionCenter) }

    @Test fun theOverviewStartsOnDetailsAndOpensTheFocusedTile() {
        compose.setContent { SettingsScreen(running, null, frame, opened::add, acted::add, {}, {}) }
        node("Details").assertIsFocused()
        press("Details", Key.DirectionCenter)
        press("Details", Key.DirectionDown)
        node("Pause").assertIsFocused()
        press("Pause", Key.DirectionCenter)
        press("Pause", Key.DirectionRight)
        node("System language").assertIsFocused()
        press("System language", Key.DirectionCenter)
        assertEquals(listOf(SettingsDetails, SettingsLanguage), opened)
        assertEquals(listOf(ServiceAction.STOP), acted)
        node("Updates").assertDoesNotExist()
    }

    @Test fun theUpdatesTileExistsOnlyWithAnUpdater() {
        compose.setContent { SettingsScreen(ui(Phase.RUNNING, updates = summary), null, frame, opened::add, acted::add, {}, {}) }
        node("Updates").assertExists()
    }

    @Test fun aPausedOrStoppedTileSaysSoAndOpensDetailsWithoutStartingAnything() {
        val state = mutableStateOf(paused)
        compose.setContent { SettingsScreen(state.value, null, frame, opened::add, acted::add, {}, {}) }
        pressTile("Paused")
        compose.runOnIdle { state.value = ui(Phase.STOPPED) }
        pressTile("Stopped")
        assertEquals(listOf(SettingsDetails, SettingsDetails), opened)
        assertEquals(emptyList<ServiceAction>(), acted)
    }

    @Test fun theConfirmationStartsOnKeepingTsuyuAndReturnsToItsTile() {
        val state = mutableStateOf(running)
        var stops = 0
        compose.setContent { SettingsScreen(state.value, null, frame, opened::add, acted::add, { state.value = running }, { stops++ }) }
        press("Details", Key.DirectionDown)
        compose.runOnIdle { state.value = ui(Phase.RUNNING, confirming = true) }
        compose.onNodeWithTag("stop-keep").assertIsFocused()
        compose.onNodeWithTag("stop-keep").performKeyInput { keyDown(Key.DirectionRight); keyUp(Key.DirectionRight) }
        compose.onNodeWithTag("stop-confirm").assertIsFocused()
        compose.onNodeWithTag("stop-confirm").performKeyInput { keyDown(Key.DirectionCenter); keyUp(Key.DirectionCenter) }
        assertEquals(1, stops)
        compose.runOnIdle { state.value = running }
        node("Pause").assertIsFocused()
    }

    @Test fun detailsStartsOnItsMainActionAndKeepsTheAuthorPageBelow() {
        val state = mutableStateOf(running)
        var author = 0
        compose.setContent { DetailsScreen(state.value, "0.9.0", frame, { author++ }, acted::add, {}, {}) }
        node("Stop Tsuyu").assertIsFocused()
        press("Stop Tsuyu", Key.DirectionDown)
        node("Show QR code").assertIsFocused()
        press("Show QR code", Key.DirectionCenter)
        assertEquals(1, author)
        compose.onNodeWithTag("about").assertExists()
    }

    @Test fun detailsMovesToTheNextMainActionAfterAStop() {
        val state = mutableStateOf(running)
        val stopping = SettingsPresenter.present(
            StartState(Phase.RUNNING), ManualServiceStatus.STOPPING, ManualPause.INACTIVE, true, PersistenceUi(), null,
        )
        compose.setContent { DetailsScreen(state.value, "0.9.0", frame, {}, acted::add, {}, {}) }
        press("Stop Tsuyu", Key.DirectionCenter)
        compose.runOnIdle { state.value = stopping }
        node("Show QR code").assertIsFocused()
        compose.runOnIdle { state.value = paused }
        node("Start Tsuyu").assertIsFocused()
        press("Start Tsuyu", Key.DirectionCenter)
        assertEquals(listOf(ServiceAction.STOP, ServiceAction.START), acted)
    }

    @Test fun aStartNeverLeavesFocusOnTheStopThatFollowsIt() {
        val state = mutableStateOf(running)
        compose.setContent { DetailsScreen(state.value, "0.9.0", frame, {}, acted::add, {}, {}) }
        press("Stop Tsuyu", Key.DirectionCenter)
        compose.runOnIdle { state.value = paused }
        press("Start Tsuyu", Key.DirectionCenter)
        compose.runOnIdle { state.value = ui(Phase.LAUNCHING, ManualPause.ACTIVE) }
        node("Cancel").assertIsFocused()
        compose.runOnIdle { state.value = running }
        node("Show QR code").assertIsFocused()
        node("Stop Tsuyu").assertExists()
    }

    @Test fun aboutFollowsTheLastActionAndKeepsItsFocusWhenActionsChange() {
        val state = mutableStateOf(running)
        val unverified = SettingsPresenter.present(
            StartState(Phase.RUNNING), ManualServiceStatus.SHUTDOWN_UNVERIFIED, ManualPause.INACTIVE, true, PersistenceUi(), null,
        )
        assertEquals(listOf(ServiceAction.CHECK, ServiceAction.STOP), unverified.actions)
        compose.setContent { DetailsScreen(state.value, "0.9.0", frame, {}, acted::add, {}, {}) }
        press("Stop Tsuyu", Key.DirectionDown)
        listOf(running to "Stop Tsuyu", unverified to "Stop Tsuyu", paused to "Start Tsuyu").forEach { (ui, last) ->
            compose.runOnIdle { state.value = ui }
            val gap = compose.onNodeWithTag("about").getUnclippedBoundsInRoot().top - node(last).getUnclippedBoundsInRoot().bottom
            assertEquals(last, 25f, gap.value, 0.5f)
            node("Show QR code").assertIsFocused()
        }
    }

    @Test fun theAuthorPageFocusesItsQrCode() {
        compose.setContent { AuthorScreen("0.9.0", frame) }
        compose.onNodeWithTag("qr-card").assertIsFocused()
        compose.onNode(hasText("Site: github.com/Sygix")).assertExists()
        compose.onNode(isFocusable() and hasText("Site: github.com/Sygix")).assertDoesNotExist()
    }
}
