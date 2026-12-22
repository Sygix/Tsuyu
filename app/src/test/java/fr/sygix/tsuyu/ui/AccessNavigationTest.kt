/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import fr.sygix.tsuyu.access.*
import fr.sygix.tsuyu.ipc.ConsentChoice
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-w960dp-h540dp-xhdpi")
class AccessNavigationTest {
    @get:Rule val compose = createComposeRule()
    private fun press(tag: String, key: Key) = compose.onNodeWithTag(tag).performKeyInput { keyDown(key); keyUp(key) }
    @Test fun refusalIsInitialAndOpeningTheDurationListDoesNotGrantAccess() {
        val decisions = mutableListOf<ConsentChoice>()
        val state = mutableStateOf(AccessUi(loading = false, permission = true))
        compose.setContent {
            AccessScreen(state.value, { decisions.add(it) }, {}, {}, {}, chooseDuration = {
                state.value = state.value.copy(step = RequestStep.DURATION)
            })
        }
        compose.onNodeWithTag("access-deny").assertIsFocused()
        press("access-deny", Key.DirectionDown)
        compose.onNodeWithTag("access-deny").assertIsFocused()
        press("access-deny", Key.DirectionRight)
        compose.onNodeWithTag("access-choose-duration").assertIsFocused()
        press("access-choose-duration", Key.DirectionRight)
        compose.onNodeWithTag("access-choose-duration").assertIsFocused()
        press("access-choose-duration", Key.DirectionCenter)
        assertTrue(decisions.isEmpty())
        compose.onNodeWithTag("access-connection").assertIsFocused().assertTextEquals("Jusqu’à la déconnexion")
        press("access-connection", Key.DirectionUp)
        press("access-connection", Key.DirectionLeft)
        compose.onNodeWithTag("access-connection").assertIsFocused()
        press("access-connection", Key.DirectionDown)
        compose.onNodeWithTag("access-until-stop").assertIsFocused()
        press("access-until-stop", Key.DirectionDown)
        compose.onNodeWithTag("access-permanent").assertIsFocused()
        press("access-permanent", Key.DirectionDown)
        compose.onNodeWithTag("access-permanent").assertIsFocused()
        press("access-permanent", Key.DirectionUp)
        press("access-until-stop", Key.DirectionCenter)
        assertEquals(listOf(ConsentChoice.UNTIL_STOP), decisions)
        compose.runOnIdle { state.value = state.value.copy(step = RequestStep.RETURNED) }
        compose.onNodeWithTag("access-choose-duration").assertIsFocused()
        press("access-choose-duration", Key.DirectionLeft)
        press("access-deny", Key.DirectionCenter)
        assertEquals(listOf(ConsentChoice.UNTIL_STOP, ConsentChoice.REFUSE), decisions)
        compose.runOnIdle {
            state.value = state.value.copy(step = RequestStep.DURATION, error = true, requestFailure = RequestFailure.EXPIRED)
        }
        compose.onNodeWithTag("access-close").assertIsFocused()
        compose.onNodeWithTag("access-permanent").assertDoesNotExist()
    }
    @Test fun verificationLossShowsRecoveryWithoutTakingFocusFromTheReturnAction() {
        var left = false
        val state = mutableStateOf(AccessUi(loading = false))
        compose.setContent { AccessScreen(state.value, {}, {}, {}, { left = true }) }
        compose.onNodeWithTag("access-connection-lost").assertDoesNotExist()
        compose.onNodeWithTag("access-back").assertIsFocused()
        compose.runOnIdle { state.value = state.value.copy(unverifiedConnections = listOf("Client TV")) }
        compose.onNodeWithTag("access-connection-lost").assertTextContains("Rouvrez l’application", substring = true)
        compose.onNodeWithTag("access-back").assertIsFocused()
        press("access-back", Key.DirectionCenter)
        assertTrue(left)
    }

    @Test fun emptyListHasReturnAndFallbackNeverTargetsRemovedRow() {
        compose.setContent { AccessScreen(AccessUi(loading = false), {}, {}, {}, {}) }
        compose.onNodeWithTag("access-back").assertIsFocused()
        assertEquals(3, FocusPolicy.neighbour(2, listOf(2, 3), listOf(3, 4)) { null })
        assertNull(FocusPolicy.neighbour(2, listOf(2, 3), emptyList<Int?>()) { null })
    }
    @Test fun focusMovesToTheNextActionWhenAConnectionGrantDisappears() {
        val icon = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
        val rows = listOf(
            AccessRow(10001, listOf(AccessApp("First", icon))),
            AccessRow(10002, listOf(AccessApp("Temporary", icon)), duration = ConsentChoice.CONNECTION),
            AccessRow(10003, listOf(AccessApp("Last", icon)), duration = ConsentChoice.UNTIL_STOP),
        )
        val state = mutableStateOf(AccessUi(loading = false, rows = rows))
        compose.setContent {
            AccessScreen(state.value, {}, {}, {}, {}, focused = {
                state.value = state.value.copy(focus = it, returnFocused = it == null)
            })
        }
        press("revoke-10001", Key.DirectionDown)
        compose.onNodeWithTag("revoke-10002").assertIsFocused()
        compose.onNodeWithTag("status-revoke-10002").assertTextEquals("Accès jusqu’à la déconnexion")
        compose.runOnIdle {
            val remaining = rows.filterNot { it.uid == 10002 }
            val focus = FocusPolicy.neighbour(state.value.focus, rows.map { it.uid }, remaining.map { it.uid }) { null }
            state.value = state.value.copy(rows = remaining, focus = focus)
        }
        compose.onNodeWithTag("revoke-10002").assertDoesNotExist()
        compose.onNodeWithTag("revoke-10003").assertIsFocused()
        compose.onNodeWithTag("status-revoke-10003").assertTextEquals("Accès jusqu’à l’arrêt de Tsuyu")
    }

    @Test fun refusedRowOffersResetAndListFocusFollowsRowsWithoutWrapping() {
        val icon = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
        val rows = listOf(AccessRow(10001, listOf(AccessApp("Allowed", icon))), AccessRow(10002, listOf(AccessApp("SygixOs", icon)), refused = true))
        val resets = mutableListOf<Int>()
        val focused = mutableListOf<Int?>()
        compose.setContent { AccessScreen(AccessUi(loading = false, rows = rows), {}, {}, {}, {}, { resets += it.uid }, focused::add) }
        compose.onNodeWithTag("access-title").assertTextEquals("Accès des applications")
        compose.onNodeWithTag("revoke-10001").assertIsFocused()
        compose.onNodeWithTag("status-reset-10002").assertTextEquals("Accès refusé")
        compose.onNodeWithTag("status-revoke-10001").assertTextEquals("Accès permanent")
        press("revoke-10001", Key.DirectionUp)
        press("revoke-10001", Key.DirectionRight)
        compose.onNodeWithTag("revoke-10001").assertIsFocused()
        press("revoke-10001", Key.DirectionDown)
        compose.onNodeWithTag("reset-10002").assertIsFocused().assertTextEquals("Autoriser une nouvelle demande")
        assertEquals(10002, focused.last())
        press("reset-10002", Key.DirectionDown)
        compose.onNodeWithTag("access-back").assertIsFocused()
        press("access-back", Key.DirectionDown)
        compose.onNodeWithTag("access-back").assertIsFocused()
        press("access-back", Key.DirectionUp)
        press("reset-10002", Key.DirectionCenter)
        assertEquals(listOf(10002), resets)
    }
    @Test fun longSharedGroupsKeepEveryMemberAndTheirActionReachable() {
        val icon = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
        val long = "Une application au nom particulièrement long pour un écran de télévision"
        val rows = (1..4).map { index -> AccessRow(10000 + index, listOf(AccessApp("$long $index", icon), AccessApp("Membre $index", icon))) }
        compose.setContent { AccessScreen(AccessUi(loading = false, rows = rows), {}, {}, {}, {}) }
        for (index in 1..4) {
            if (index > 1) press("revoke-${10000 + index - 1}", Key.DirectionDown)
            compose.onNodeWithTag("revoke-${10000 + index}").assertIsFocused().assertIsDisplayed()
            compose.onNodeWithTag("group-revoke-${10000 + index}").assert(hasAnyDescendant(hasText("Membre $index")))
        }
        press("revoke-10004", Key.DirectionDown)
        compose.onNodeWithTag("access-back").assertIsFocused().assertIsDisplayed()
    }
    @Test fun permissionRequestUsesTheCenteredSurface() {
        compose.setContent { AccessScreen(AccessUi(loading = false, permission = true), {}, {}, {}, {}) }
        val root = compose.onRoot().getBoundsInRoot()
        val surface = compose.onNodeWithTag("access-request-surface").getBoundsInRoot()
        assertTrue(surface.left > root.left + (root.right - root.left) * 0.05f)
        assertEquals((root.left + root.right).value / 2, (surface.left + surface.right).value / 2, 2f)
        compose.onNodeWithTag("access-request-surface").assert(hasAnyDescendant(hasTestTag("access-deny")) and hasAnyDescendant(hasTestTag("access-choose-duration")))
    }
    @Test fun eachRevokeActionIdentifiesItsOwnGroup() {
        val icon = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
        val rows = listOf(AccessRow(10001, listOf(AccessApp("First", icon))), AccessRow(10002, listOf(AccessApp("Second", icon))))
        compose.setContent { AccessScreen(AccessUi(loading = false, rows = rows), {}, {}, {}, {}) }
        compose.onNodeWithTag("group-revoke-10001").assert(hasAnyDescendant(hasText("First")))
        compose.onNodeWithTag("group-revoke-10001").assert(hasAnyDescendant(hasTestTag("revoke-10001")))
        compose.onNodeWithTag("group-revoke-10002").assert(hasAnyDescendant(hasText("Second")) and hasAnyDescendant(hasTestTag("revoke-10002")))
        compose.onNodeWithTag("group-revoke-10001").assert(hasAnyDescendant(hasTestTag("revoke-10002")).not())
    }
    @Test fun permissionTextUsesReadableForegroundOnTheDarkBackground() {
        compose.setContent { AccessScreen(AccessUi(loading = false, permission = true), {}, {}, {}, {}) }
        for ((tag, color) in listOf("access-title" to fr.sygix.tsuyu.ui.theme.TsuyuColors.text, "access-body" to fr.sygix.tsuyu.ui.theme.TsuyuColors.secondary)) {
            compose.onNodeWithTag(tag).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { action ->
                val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                assertTrue(action(layouts))
                assertEquals(color, layouts.single().layoutInput.style.color)
            }
        }
    }
}
