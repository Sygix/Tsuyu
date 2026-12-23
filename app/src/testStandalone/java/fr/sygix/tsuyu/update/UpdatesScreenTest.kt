/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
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
class UpdatesScreenTest {
    @get:Rule val compose = createComposeRule()

    private val frame = ScreenFrame(Section.SETTINGS)
    private val offer = Release("v0.3.0", "0.3.0", 300099, false, "https://example.org/a.apk", 4, "c".repeat(64), "https://example.org/v0.3.0")
    private val available = UpdateUi(installed = "0.2.0", offer = offer, checkedAt = 1, result = UpdateController.AVAILABLE)
    private val state = mutableStateOf(UpdatesPresenter.present(available, true))
    private val acted = mutableListOf<UpdateAction>()

    private fun node(text: String) = compose.onNode(hasText(text) and hasClickAction())
    private fun press(text: String, key: Key) = node(text).performKeyInput { keyDown(key); keyUp(key) }
    private fun show(ui: UpdateUi, running: Boolean = true) = compose.runOnIdle { state.value = UpdatesPresenter.present(ui, running) }

    @Test fun theOfferTakesFocusAndInformationNeverDoes() {
        compose.setContent { UpdatesScreen(state.value, frame, onAct = acted::add) }
        node("Update to 0.3.0").assertIsFocused()
        compose.onNodeWithTag("update-checked").assertExists()
        compose.onNodeWithTag("update-notes").assertExists()
        compose.onAllNodes((hasTestTag("update-notes") or hasTestTag("update-checked") or hasAnyAncestor(hasTestTag("update-notes"))) and isFocusable())
            .assertCountEquals(0)
        press("Update to 0.3.0", Key.DirectionDown)
        press("Check for updates", Key.DirectionCenter)
        assertEquals(listOf(UpdateAction.CHECK), acted)
    }

    @Test fun aFailureSaysWhyNextToTheOfferUntilANewAttempt() {
        compose.setContent { UpdatesScreen(state.value, frame, onAct = acted::add) }
        listOf("NETWORK" to "Connection lost. Try again.", "LIMITED" to "GitHub is very busy. Try again later.").forEach { (cause, reason) ->
            show(available.copy(result = cause))
            compose.onNode(hasText(reason) and hasParent(hasTestTag("notice-panel"))).assertExists()
            compose.onAllNodes(hasTestTag("notice-panel") and isFocusable()).assertCountEquals(0)
            node("Update to 0.3.0").assertIsFocused()
        }
        show(available.copy(result = "LIMITED", phase = UpdatePhase.CHECKING))
        compose.onNodeWithTag("notice-panel").assertDoesNotExist()
    }

    @Test fun togglesKeepFocusWithTheirNewState() {
        compose.setContent { UpdatesScreen(state.value, frame, onAct = acted::add) }
        press("Update to 0.3.0", Key.DirectionDown)
        press("Check for updates", Key.DirectionLeft)
        val row = if (compose.onAllNodes(hasText("Automatic updates") and isFocused()).fetchSemanticsNodes().isEmpty()) "Test versions" else "Automatic updates"
        press(row, Key.DirectionCenter)
        show(available.copy(auto = true, prereleases = true))
        compose.onNode(hasText(row) and hasText("On")).assertIsFocused()
    }

    @Test fun focusReturnsToThePressedActionWhenItsWorkEnds() {
        compose.setContent { UpdatesScreen(state.value, frame, onAct = acted::add) }
        press("Update to 0.3.0", Key.DirectionCenter)
        show(available.copy(phase = UpdatePhase.DOWNLOADING))
        node("Automatic updates").assertIsFocused()
        show(available.copy(phase = UpdatePhase.INSTALLING))
        show(available.copy(result = "TIMEOUT"))
        node("Update to 0.3.0").assertIsFocused()
        press("Update to 0.3.0", Key.DirectionDown)
        press("Check for updates", Key.DirectionCenter)
        show(available.copy(phase = UpdatePhase.CHECKING))
        node("Automatic updates").assertIsFocused()
        show(available)
        node("Check for updates").assertIsFocused()
        assertEquals(listOf(UpdateAction.INSTALL, UpdateAction.CHECK), acted)
    }

    @Test fun focusGoesToTheCheckWhenTheOfferIsGoneButStaysOnAToggleTheUserChose() {
        compose.setContent { UpdatesScreen(state.value, frame, onAct = acted::add) }
        press("Update to 0.3.0", Key.DirectionCenter)
        show(available.copy(phase = UpdatePhase.DOWNLOADING))
        show(available.copy(offer = null, result = "WITHDRAWN"))
        node("Check for updates").assertIsFocused()
        press("Check for updates", Key.DirectionCenter)
        show(available.copy(phase = UpdatePhase.CHECKING))
        press("Automatic updates", Key.DirectionDown)
        show(available)
        node("Test versions").assertIsFocused()
    }

    @Test fun aStoppedServiceKeepsTheOfferWithoutInstalling() {
        state.value = UpdatesPresenter.present(available, false)
        compose.setContent { UpdatesScreen(state.value, frame, onAct = acted::add) }
        node("Check for updates").assertIsFocused()
        node("Update to 0.3.0").assertDoesNotExist()
        compose.onNode(hasText("Version 0.3.0 available")).assertExists()
    }
}
