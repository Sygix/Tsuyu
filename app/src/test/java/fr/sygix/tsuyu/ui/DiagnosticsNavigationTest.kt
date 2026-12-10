/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import fr.sygix.tsuyu.diagnostics.*
import fr.sygix.tsuyu.ipc.ClientDiagnostic
import fr.sygix.tsuyu.ipc.DiagnosticAttachment
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.DiagnosticDelivery
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-w960dp-h540dp-xhdpi")
class DiagnosticsNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun groupEvidenceAndRefusalAreSeparateAndBackRestoresTheApp() {
        val apps = listOf(app(1), app(2))
        val state = mutableStateOf(DiagnosticsUi(DiagnosticsStatus.READY, apps, focus = apps[0].id))
        val actions = mutableListOf<DiagnosticAction>()
        compose.setContent {
            DiagnosticsScreen(state.value, { control ->
                actions += control.action
                if (control.action == DiagnosticAction.OPEN) {
                    state.value = state.value.copy(selected = control.app, focus = DiagnosticsUi.RECOVERY)
                }
            }, {
                state.value = state.value.copy(selected = null, focus = state.value.selected?.id)
            }, {})
        }
        nodeFor(1).assertIsFocused()
        press("diagnostics-app-1", Key.DirectionUp)
        press("diagnostics-app-1", Key.DirectionRight)
        nodeFor(1).assertIsFocused()
        press("diagnostics-app-1", Key.DirectionDown)
        nodeFor(2).assertIsFocused()
        press("diagnostics-app-2", Key.DirectionCenter)
        compose.onNodeWithTag(DiagnosticsUi.RECOVERY).assertIsFocused()
        compose.onNodeWithTag("diagnostics-delivery-value").assertTextEquals("Transmission observée")
        compose.onNodeWithTag("diagnostics-attachment-value").assertTextEquals("Groupe partagé connecté ; application non confirmée")
        compose.onNodeWithTag("diagnostics-consent-value").assertTextEquals("Refusé")
        press(DiagnosticsUi.RECOVERY, Key.DirectionCenter)
        assertEquals(listOf(DiagnosticAction.OPEN, DiagnosticAction.ACCESS), actions)
        compose.runOnIdle {
            val detail = requireNotNull(state.value.selected)
            state.value = state.value.copy(selected = detail.copy(evidence = detail.evidence.copy(consent = DiagnosticConsent.UNDECIDED)),
                focus = DiagnosticsUi.BACK)
        }
        compose.onNodeWithTag(DiagnosticsUi.RECOVERY).assertDoesNotExist()
        compose.onNodeWithTag(DiagnosticsUi.BACK).assertIsFocused()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        nodeFor(2).assertIsFocused()
    }

    @Test fun listScrollsToFocusedAppsAndFallsBackWhenTheSelectedAppDisappears() {
        val apps = (1..15).map(::app)
        val state = mutableStateOf(DiagnosticsUi(DiagnosticsStatus.READY, apps, focus = apps.first().id))
        compose.setContent { DiagnosticsScreen(state.value, {}, {}, {}) }
        for (index in 1..13) {
            nodeFor(index).assertIsFocused().assertIsDisplayed()
            press("diagnostics-app-$index", Key.DirectionDown)
        }
        nodeFor(14).assertIsFocused().assertIsDisplayed()
        compose.runOnIdle {
            val remaining = apps.filterNot { it.id == "14" }
            state.value = state.value.copy(apps = remaining, focus = "15")
        }
        nodeFor(15).assertIsFocused().assertIsDisplayed()
        press("diagnostics-app-15", Key.DirectionDown)
        compose.onNodeWithTag(DiagnosticsUi.REFRESH).assertIsFocused().assertIsDisplayed()
        press(DiagnosticsUi.REFRESH, Key.DirectionDown)
        compose.onNodeWithTag(DiagnosticsUi.REFRESH).assertIsFocused()
    }

    @Test fun loadingEmptyUnavailableAndStoppedHaveDistinctRecovery() {
        val state = mutableStateOf(DiagnosticsUi())
        val actions = mutableListOf<DiagnosticAction>()
        compose.setContent { DiagnosticsScreen(state.value, { actions += it.action }, {}, {}) }
        compose.onNodeWithTag(DiagnosticsUi.BACK).assertIsFocused()
        compose.onNodeWithTag("operation-progress").assertExists()
        compose.runOnIdle { state.value = DiagnosticsUi(DiagnosticsStatus.READY) }
        compose.onNodeWithTag(DiagnosticsUi.REFRESH).assertIsFocused()
        compose.onNodeWithTag("diagnostics-body").assertTextContains("Aucune application", substring = true)
        compose.runOnIdle { state.value = DiagnosticsUi(DiagnosticsStatus.UNAVAILABLE) }
        compose.onNodeWithTag(DiagnosticsUi.REFRESH).assertIsFocused()
        compose.onNodeWithTag("diagnostics-body").assertTextContains("n’a pas pu vérifier", substring = true)
        press(DiagnosticsUi.REFRESH, Key.DirectionCenter)
        compose.runOnIdle { state.value = DiagnosticsUi(DiagnosticsStatus.STOPPED) }
        compose.onNodeWithTag(DiagnosticsUi.RECOVERY).assertIsFocused()
        press(DiagnosticsUi.RECOVERY, Key.DirectionCenter)
        assertEquals(listOf(DiagnosticAction.REFRESH, DiagnosticAction.START), actions)
    }

    private fun app(index: Int) = DiagnosticApp(ClientDiagnostic(index.toString(), index.toString(), DiagnosticDelivery.OBSERVED,
        DiagnosticAttachment.GROUP, DiagnosticConsent.REFUSED), "App $index")
    private fun nodeFor(index: Int) = compose.onNodeWithTag("diagnostics-app-$index")
    private fun press(tag: String, key: Key) = compose.onNodeWithTag(tag).performKeyInput { keyDown(key); keyUp(key) }
}
