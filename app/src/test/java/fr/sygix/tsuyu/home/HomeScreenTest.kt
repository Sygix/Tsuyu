/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import fr.sygix.tsuyu.LostSetting
import fr.sygix.tsuyu.applications.ClientsState
import fr.sygix.tsuyu.host.ApplicationDetail
import fr.sygix.tsuyu.host.ApplicationsList
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.DiscoverList
import fr.sygix.tsuyu.host.HelpOverview
import fr.sygix.tsuyu.host.Section
import fr.sygix.tsuyu.host.SettingsBoot
import fr.sygix.tsuyu.host.SettingsDetails
import fr.sygix.tsuyu.host.SettingsLanguage
import fr.sygix.tsuyu.host.SettingsOverview
import fr.sygix.tsuyu.host.SettingsUpdates
import fr.sygix.tsuyu.host.Setup
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.persistence.StoredPersistence
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartState
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.theme.MascotCue
import fr.sygix.tsuyu.ui.theme.MascotMove
import fr.sygix.tsuyu.ui.theme.TsuyuSpacing
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-w960dp-h540dp-xhdpi")
class HomeScreenTest {
    @get:Rule val compose = createComposeRule()

    private val stopped = runningHome.copy(start = StartState(Phase.STOPPED), serverAlive = false)
    private var state by mutableStateOf(runningHome)
    private var frame by mutableStateOf(ScreenFrame(Section.HOME))
    private val opened = mutableListOf<Destination>()
    private val actions = mutableListOf<HeroAction>()
    private var stopAsked = 0
    private val startRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private var cue by mutableStateOf<MascotCue?>(null)

    private fun show(initial: HomeState = runningHome) {
        state = initial
        compose.setContent {
            key(frame) { HomeScreen(HomePresenter.present(state).copy(cue = cue), frame, actions::add, opened::add, { stopAsked++ }, {}, {}, startRequests) }
        }
    }
    private fun change(update: () -> Unit) {
        compose.runOnIdle(update)
        compose.waitForIdle()
    }
    private fun at(key: String) = ScreenFrame(Section.HOME, restored = FocusKey(key))
    private fun control(text: String): SemanticsNodeInteraction =
        compose.onNode(hasClickAction() and (hasText(text) or hasContentDescription(text)))
    private fun press(key: Key) = compose.onNode(isFocused()).performKeyInput { pressKey(key) }
    private fun assertMoves(vararg moves: Pair<Key, String>) = moves.forEach { (key, target) ->
        press(key)
        control(target).assertIsFocused()
    }

    @Test fun theRemoteReachesEveryBlockAndNeverWraps() {
        show()
        control("SygixOs").assertIsFocused()
        assertMoves(
            Key.DirectionLeft to "SygixOs", Key.DirectionRight to "Flicky", Key.DirectionRight to "Lounge",
            Key.DirectionRight to "Au démarrage", Key.DirectionRight to "Mises à jour", Key.DirectionRight to "Mises à jour",
            Key.DirectionDown to "Pause", Key.DirectionDown to "Pause", Key.DirectionLeft to "Langue",
            Key.DirectionLeft to "Découvrir plus d’applications", Key.DirectionDown to "Découvrir plus d’applications",
            Key.DirectionLeft to "Découvrir plus d’applications",
        )
    }

    @Test fun everyControlOpensItsScreen() {
        show()
        val targets = mapOf(
            "home-app-2" to ApplicationDetail(2), "home-applications" to ApplicationsList, "home-discover" to DiscoverList,
            "home-settings" to SettingsOverview, "home-help" to HelpOverview, "home-tile-boot" to SettingsBoot,
            "home-tile-updates" to SettingsUpdates, "home-tile-language" to SettingsLanguage,
        )
        targets.forEach { (key, target) ->
            change { frame = at(key) }
            press(Key.DirectionCenter)
            assertEquals(key, target, opened.last())
        }
        assertEquals(targets.size, opened.size)
    }

    @Test fun pauseAsksFirstWhileTsuyuRunsAndOpensTheDetailsOtherwise() {
        frame = at("home-tile-language")
        show()
        assertMoves(Key.DirectionRight to "Pause")
        press(Key.DirectionCenter)
        assertEquals(1, stopAsked)
        assertEquals(emptyList<Destination>(), opened)
        change {
            state = stopped
            frame = at("home-tile-pause")
        }
        press(Key.DirectionCenter)
        assertEquals(1, stopAsked)
        assertEquals(listOf<Destination>(SettingsDetails), opened)
    }

    @Test fun aStartRequestBringsTheFocusBackToTheMainAction() {
        show(stopped)
        assertMoves(Key.DirectionUp to "Aide")
        change { assertTrue(startRequests.tryEmit(Unit)) }
        control("Démarrer").assertIsFocused()
    }

    @Test fun aNewHeroActionTakesTheFocusAndALostOneGivesItBack() {
        show(runningHome.copy(clients = ClientsState.Ready(emptyList())))
        control("Découvrir plus d’applications").assertIsFocused()
        change { state = stopped }
        control("Démarrer").assertIsFocused()
        press(Key.DirectionCenter)
        assertEquals(listOf(HeroAction.START), actions)
        change { state = runningHome }
        control("SygixOs").assertIsFocused()
    }

    @Test fun theWaitOffersTwoActionsAndTheFirstUseOpensTheSetup() {
        show(stopped.copy(start = StartState(Phase.AUTHORIZING)))
        control("Redemander l’autorisation").assertIsFocused()
        assertMoves(Key.DirectionRight to "Annuler")
        press(Key.DirectionCenter)
        assertEquals(listOf(HeroAction.CANCEL), actions)
        change { state = stopped.copy(saved = StoredPersistence(), persistence = PersistenceUi(loading = false, enabledKnown = true)) }
        control("Configurer").assertIsFocused()
        press(Key.DirectionCenter)
        assertEquals(listOf<Destination>(Setup), opened)
    }

    private fun assertCancelFocusedAt(vararg phases: Phase) = phases.forEach { phase ->
        change { state = stopped.copy(start = StartState(phase)) }
        control("Annuler").assertIsFocused()
    }

    @Test fun theStopTileNeverGetsTheFocusBackByItself() {
        frame = at("home-tile-pause")
        show()
        control("SygixOs").assertIsFocused()
    }

    @Test fun theFocusStaysOnCancelFromTheStartToAndroidsQuestion() {
        show(stopped)
        control("Démarrer").assertIsFocused()
        press(Key.DirectionCenter)
        assertEquals(listOf(HeroAction.START), actions)
        assertCancelFocusedAt(Phase.CONNECTING, Phase.AUTHORIZING)
        press(Key.DirectionCenter)
        assertEquals(listOf(HeroAction.START, HeroAction.CANCEL), actions)
        change { state = stopped }
        control("Démarrer").assertIsFocused()
    }

    @Test fun askingAgainLeavesTheFocusOnCancelWhenTheQuestionComesBack() {
        show(stopped.copy(start = StartState(Phase.AUTHORIZING)))
        control("Redemander l’autorisation").assertIsFocused()
        press(Key.DirectionCenter)
        assertEquals(listOf(HeroAction.ASK_AGAIN), actions)
        change { state = stopped }
        assertCancelFocusedAt(Phase.CONNECTING, Phase.AUTHORIZING)
        press(Key.DirectionCenter)
        assertEquals(listOf(HeroAction.ASK_AGAIN, HeroAction.CANCEL), actions)
    }

    @Test fun askingAgainWithoutAStoppedStateAlsoLeavesTheFocusOnCancel() {
        show(stopped.copy(start = StartState(Phase.AUTHORIZING)))
        press(Key.DirectionCenter)
        assertCancelFocusedAt(Phase.CONNECTING, Phase.AUTHORIZING)
        press(Key.DirectionCenter)
        assertEquals(listOf(HeroAction.ASK_AGAIN, HeroAction.CANCEL), actions)
        assertMoves(Key.DirectionLeft to "Redemander l’autorisation")
    }

    @Test fun theMascotPlaysTheReactionOfTheScreen() {
        show()
        fun place() = compose.onNodeWithTag("mascot", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val rest = place()
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { cue = MascotCue(MascotMove.Rejoice) }
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(160)
        assertNotEquals(rest, place())
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(rest, place())
    }

    @Test fun aNoticeNeverTakesTheFocusAndAStoreBuildHasNoUpdates() {
        show(runningHome.copy(updates = null, lost = setOf(LostSetting.SOURCES)))
        compose.onNode(hasText("Un problème a effacé vos sources ajoutées.")).assertExists()
        compose.onNode(hasText("Mises à jour")).assertDoesNotExist()
        control("SygixOs").assertIsFocused()
        assertMoves(Key.DirectionUp to "Tout voir", Key.DirectionUp to "Aide", Key.DirectionUp to "Aide")
    }

    @Test fun withLargeTextTheFocusedBlockStaysInTheSafeArea() {
        asTelevision()
        frame = at("home-help")
        compose.setContent {
            LargeText { key(frame) { HomeScreen(HomePresenter.present(state), frame, {}, {}, {}, {}, {}) } }
        }
        listOf("home-help", "home-tile-boot", "home-tile-language", "home-discover").forEach { key ->
            change { frame = at(key) }
            val bounds = compose.onNode(isFocused()).getUnclippedBoundsInRoot()
            assertTrue("$key $bounds", bounds.top >= TsuyuSpacing.safeVertical && bounds.bottom <= 540.dp - TsuyuSpacing.safeVertical)
        }
    }
}
