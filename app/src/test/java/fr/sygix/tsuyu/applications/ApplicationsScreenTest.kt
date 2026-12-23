/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import fr.sygix.tsuyu.clients.ClientGroup
import fr.sygix.tsuyu.clients.ClientsState
import fr.sygix.tsuyu.host.ApplicationsList
import fr.sygix.tsuyu.host.backLabel
import fr.sygix.tsuyu.host.Home
import fr.sygix.tsuyu.ipc.DiagnosticAttachment
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.DiagnosticDelivery
import fr.sygix.tsuyu.ui.capture
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.Section
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "fr-w960dp-h540dp-xhdpi")
class ApplicationsScreenTest {
    @get:Rule val compose = createComposeRule()
    private val events = mutableListOf<Any>()
    private var clients by mutableStateOf<ClientsState>(ClientsState.Loading)
    private var list by mutableStateOf<ApplicationsUi>(ApplicationsPresenter.list(ClientsState.Loading))
    private var focused by mutableStateOf<ApplicationAction?>(null)

    private val sygix = ClientGroup(1, "sygixos", listOf("SygixOs"), DiagnosticConsent.ALLOWED, DiagnosticDelivery.OBSERVED, DiagnosticAttachment.APP)
    private val flicky = ClientGroup(2, "dev.flicky", listOf("Flicky"), DiagnosticConsent.CONNECTION, DiagnosticDelivery.OBSERVED, DiagnosticAttachment.APP)
    private val lounge = ClientGroup(3, "app.lounge", listOf("Lounge"), DiagnosticConsent.UNTIL_STOP, DiagnosticDelivery.OBSERVED)
    private val prune = ClientGroup(4, "remoteplus", listOf("Prune"), DiagnosticConsent.REFUSED, attachment = DiagnosticAttachment.APP)
    private val remote = ClientGroup(5, "app.remote", listOf("Remote+"))
    private val groups = listOf(flicky, lounge, prune, remote, sygix)

    private fun show(vararg groups: ClientGroup) = update(ClientsState.Ready(groups.toList()))

    private fun update(state: ClientsState) {
        clients = state
        list = ApplicationsPresenter.list(state, list)
        compose.waitForIdle()
    }

    private fun change(change: (ApplicationsUi.Content) -> ApplicationsUi.Content) { list = change(list as ApplicationsUi.Content) }

    private fun openList() = compose.setContent {
        ApplicationsScreen(
            list, ScreenFrame(Section.APPLICATIONS), events::add,
            onSelect = { filter -> change { it.copy(filter = filter, focus = ApplicationsFocus.Chip(filter)) } },
            onFocus = { focus -> change { it.copy(focus = focus) } },
            onRetry = { events += "retry" }, onStart = { events += "start" },
        )
    }

    private fun openDetail(uid: Int) = compose.setContent {
        ApplicationDetailScreen(
            ApplicationsPresenter.detail(clients, uid, focused = focused),
            ScreenFrame(Section.APPLICATIONS, ApplicationsList.backLabel), events::add,
            onFocus = { focused = it }, onRetry = { events += "retry" }, onStart = { events += "start" },
        )
    }

    private fun press(key: Key, times: Int = 1) = repeat(times) {
        compose.onNode(isFocused()).performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }

    private fun assertFocus(text: String) = compose.onNode(hasText(text) and isFocusable()).assertIsFocused()

    @Test fun rowsAndChipsFollowTheRemoteWithoutWrapping() {
        openList()
        show(*groups.toTypedArray())
        assertFocus("Flicky")
        press(Key.DirectionDown, times = 3)
        assertFocus("SygixOs")
        press(Key.DirectionCenter)
        assertEquals(listOf<Any>(1), events)
        press(Key.DirectionUp, times = 3)
        assertFocus("Autorisées")
        press(Key.DirectionRight)
        press(Key.DirectionCenter)
        assertFocus("Refusées")
        press(Key.DirectionDown)
        assertFocus("Prune")
    }

    @Test fun focusKeepsTheAppAndFallsBackToTheNextRowThenThePreviousRowThenTheChipThenTheContent() {
        openList()
        show(flicky, lounge, sygix)
        press(Key.DirectionDown)
        assertFocus("Lounge")
        show(remote.copy(consent = DiagnosticConsent.ALLOWED), flicky, lounge, sygix)
        assertFocus("Lounge")
        show(flicky, sygix)
        assertFocus("SygixOs")
        show(flicky)
        assertFocus("Flicky")
        show(remote)
        assertFocus("Autorisées")
        show()
        compose.onNodeWithTag("screen-content").assertIsFocused()
    }

    @Test fun missingListsOfferTheirAction() {
        openList()
        update(ClientsState.Stopped)
        assertFocus("Démarrer Tsuyu")
        press(Key.DirectionCenter)
        update(ClientsState.Unavailable)
        assertFocus("Réessayer")
        press(Key.DirectionCenter)
        assertEquals(listOf<Any>("start", "retry"), events)
    }

    @Test fun removingAccessIsReachedOnlyByMovingToIt() {
        show(*groups.toTypedArray())
        openDetail(sygix.uid)
        assertFocus("Actualiser l’état")
        press(Key.DirectionDown)
        assertFocus("Retirer l’accès")
        press(Key.DirectionCenter)
        assertEquals(listOf<Any>(ApplicationAction.REVOKE), events)
        show(sygix.copy(consent = DiagnosticConsent.REVOCATION_PENDING))
        assertFocus("Terminer le retrait")
        show(sygix.copy(consent = DiagnosticConsent.REFUSED))
        assertFocus("Permettre une nouvelle demande")
        show(sygix)
        assertFocus("Actualiser l’état")
    }

    @Test fun aLongSharedGroupNamesItsMembersAndKeepsItsActionsReachable() {
        val names = (1..4).map { "Une application au nom particulièrement long pour un écran de télévision $it" }
        show(sygix.copy(names = names))
        openDetail(sygix.uid)
        compose.onNodeWithText(names.joinToString()).assertIsDisplayed()
        assertFocus("Actualiser l’état")
        compose.onNode(isFocused()).assertIsDisplayed()
        press(Key.DirectionDown)
        assertFocus("Retirer l’accès")
        compose.onNode(isFocused()).assertIsDisplayed()
    }

    @Test fun aPressStartedOnAnActionNeverRunsTheOneThatReplacesIt() {
        show(sygix)
        openDetail(sygix.uid)
        assertFocus("Actualiser l’état")
        compose.onNode(isFocused()).performKeyInput { keyDown(Key.DirectionCenter) }
        show(sygix.copy(consent = DiagnosticConsent.REVOCATION_PENDING))
        assertFocus("Terminer le retrait")
        compose.onNode(isFocused()).performKeyInput { keyUp(Key.DirectionCenter) }
        compose.waitForIdle()
        assertEquals(emptyList<Any>(), events)
    }

    @Test fun captures() {
        val pages = mapOf(
            "APP.9" to sygix,
            "APP.10" to flicky.copy(names = listOf("Flicky", "Fluffy"), attachment = DiagnosticAttachment.GROUP),
            "APP.11" to lounge,
            "APP.12" to flicky.copy(delivery = DiagnosticDelivery.FAILED, attachment = DiagnosticAttachment.UNCONFIRMED),
            "APP.13" to flicky.copy(consent = DiagnosticConsent.UNDECIDED, attachment = DiagnosticAttachment.UNCONFIRMED, connectionLost = true),
            "APP.14" to prune,
            "APP.15" to sygix.copy(consent = DiagnosticConsent.REVOCATION_PENDING),
            "APP.17" to remote,
            "APP.unverified" to remote.copy(consent = DiagnosticConsent.UNVERIFIED),
        )
        val lists = mapOf(
            "APP.1" to ClientsState.Ready(listOf(sygix, flicky, lounge, prune, remote)),
            "APP.3" to ClientsState.Ready(listOf(prune, remote)),
            "APP.16" to ClientsState.Ready(listOf(remote)),
            "APP.notices" to ClientsState.Ready(listOf(pages.getValue("APP.12"), pages.getValue("APP.15"))),
            "APP.5" to ClientsState.Ready(emptyList()),
            "APP.6" to ClientsState.Loading,
            "APP.7" to ClientsState.Stopped,
            "APP.8" to ClientsState.Unavailable,
        )
        var name by mutableStateOf("APP.1")
        compose.setContent {
            key(name) {
                val page = pages[name]
                val frame = ScreenFrame(Section.APPLICATIONS, (if (page != null) ApplicationsList else Home).backLabel)
                if (page != null) ApplicationDetailScreen(ApplicationsPresenter.detail(ClientsState.Ready(listOf(page)), page.uid), frame, {}, {}, {}, {})
                else ApplicationsScreen(ApplicationsPresenter.list(lists.getValue(name)), frame, {}, {}, {}, {}, {})
            }
        }
        (lists.keys + pages.keys).forEach {
            name = it
            compose.waitForIdle()
            compose.capture("applications/$it")
        }
    }
}
