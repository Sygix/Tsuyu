/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.setup

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.start.Debugging
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartState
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "fr-w960dp-h540dp-xhdpi")
class SetupScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val everyStep = SetupPosition(SetupPlace.STEPS, planned = SetupStep.entries.toSet())
    private var ui by mutableStateOf(present(Phase.STOPPED, SetupPosition()))
    private val acted = mutableListOf<SetupAction>()

    private fun present(phase: Phase, position: SetupPosition, debugging: Debugging = Debugging.ENABLED, developer: Boolean = true, caller: String? = null) =
        SetupPresenter.present(StartState(phase, developer, debugging, null), position, PersistenceUi(), caller)

    private fun show(state: SetupUi) {
        ui = state
        compose.waitForIdle()
    }

    private fun SemanticsNodeInteraction.confirm() {
        performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
    }

    private fun start() = compose.setContent { SetupScreen(ui, ScreenFrame(Section.HOME)) { acted += it } }

    @Test fun eachPageFocusesItsMainActionAndRunsIt() {
        start()
        val understood = everyStep.copy(understood = true)
        val pages = listOf(
            Triple("SETUP.1", present(Phase.STOPPED, SetupPosition()), "Commencer"),
            Triple("SETUP.2", present(Phase.SETUP, everyStep, Debugging.DISABLED, developer = false), "Ouvrir les réglages de la TV"),
            Triple("SETUP.3", present(Phase.SETUP, everyStep, Debugging.DISABLED), "Ouvrir les réglages de la TV"),
            Triple("SETUP.4", present(Phase.STOPPED, everyStep), "J’ai compris"),
            Triple("SETUP.5", present(Phase.AUTHORIZING, understood), "Redemander l’autorisation"),
            Triple("SETUP.6", present(Phase.LAUNCHING, understood), "Annuler"),
            Triple("SETUP.7", present(Phase.RUNNING, everyStep.copy(place = SetupPlace.READY)), "Activer"),
            Triple("SETUP.8", present(Phase.SETUP, everyStep, Debugging.UNKNOWN), "Ouvrir les réglages de la TV"),
            Triple("SETUP.10", present(Phase.RUNNING, everyStep.copy(place = SetupPlace.DONE)), "Aller à l’accueil"),
            Triple("SETUP.11", present(Phase.AUTHORIZING, understood.copy(authorizedBefore = true)), "Redemander l’autorisation"),
        )
        for ((board, state, main) in pages) {
            show(state)
            val button = compose.onNode(hasClickAction() and hasText(main))
            button.assertIsFocused().assertIsDisplayed()
            compose.capture(board)
            acted.clear()
            button.confirm()
            assertEquals(board, listOf(state.focus), acted)
        }
    }

    @Test fun preparationOffersNoControl() {
        start()
        show(present(Phase.RUNNING, everyStep.copy(place = SetupPlace.PREPARING_RESTART)))
        compose.onAllNodes(hasClickAction() and isEnabled()).assertCountEquals(0)
        compose.onAllNodesWithText("Patientez…").assertCountEquals(2)
        compose.capture("SETUP.9")
    }

    @Test fun theWaitSaysThatAndroidAsksAgainOnlyWhenItDoes() {
        start()
        show(present(Phase.AUTHORIZING, everyStep.copy(understood = true, authorizedBefore = true)))
        compose.onNodeWithText("Android doit de nouveau autoriser Tsuyu.").assertIsDisplayed()
        show(present(Phase.AUTHORIZING, everyStep.copy(understood = true)))
        compose.onAllNodesWithText("Android doit de nouveau autoriser Tsuyu.").assertCountEquals(0)
    }

    @Test fun theBackHintSaysWhatBackDoes() {
        start()
        val understood = everyStep.copy(understood = true)
        for ((state, hint) in listOf(
            present(Phase.STOPPED, SetupPosition()) to "Retour à l’accueil",
            present(Phase.STOPPED, understood) to "Étape précédente",
            present(Phase.CONNECTING, understood) to "Annuler",
            present(Phase.AUTHORIZING, understood) to "Annuler",
            present(Phase.LAUNCHING, understood) to "Annuler",
        )) {
            show(state)
            compose.onNode(hasText(hint) and hasAnyAncestor(hasTestTag("hint-bar")), useUnmergedTree = true).assertIsDisplayed()
        }
    }

    @Test fun theLastPageNamesTheOpeningApplication() {
        start()
        show(present(Phase.RUNNING, everyStep.copy(place = SetupPlace.DONE), caller = "SygixOs"))
        compose.onNodeWithText("Revenir à SygixOs").assertIsFocused().confirm()
        assertEquals(listOf(SetupAction.RETURN), acted)
    }
}
