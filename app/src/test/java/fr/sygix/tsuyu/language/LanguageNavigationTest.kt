/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.language

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.Section
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 33, 34], qualifiers = "w960dp-h540dp-xhdpi")
class LanguageNavigationTest {
    @get:Rule val compose = createComposeRule()
    private val frame = ScreenFrame(Section.SETTINGS)
    private fun press(tag: String, key: Key) = compose.onNodeWithTag(tag).performKeyInput { keyDown(key); keyUp(key) }

    @Test fun uncertainWriteRemovesConfirmationAndFocusesReconciliationUntilRefresh() {
        val state = mutableStateOf(LanguageUi(LanguageState(AppLanguage.FRENCH), error = true, uncertain = true))
        compose.setContent {
            LanguageScreen(state.value, frame, { fail("Uncertain selection must stay disabled") }, {
                state.value = LanguageUi(LanguageState(AppLanguage.GERMAN))
            })
        }
        compose.onNodeWithTag("language-fr").assertIsNotSelected().assertHasNoClickAction()
        compose.onNodeWithTag("language-retry").assertIsFocused()
        press("language-retry", Key.DirectionCenter)
        compose.onNodeWithTag("language-de").assertIsSelected().assertIsFocused()
        compose.onNodeWithTag("notice-panel").assertDoesNotExist()
    }

    @Test fun selectionAndFocusAreIndependentAndCenterAppliesTheFocusedChoice() {
        val state = mutableStateOf(LanguageUi(LanguageState(AppLanguage.FRENCH, AppLanguage.GERMAN)))
        val selections = mutableListOf<AppLanguage?>()
        compose.setContent {
            LanguageScreen(state.value, frame, { selections += it; state.value = LanguageUi(state.value.language!!.copy(selected = it)) }, {})
        }
        compose.onNodeWithTag("language-fr").assertIsFocused().assertIsSelected()
        press("language-fr", Key.DirectionUp)
        compose.onNodeWithTag("language-es").assertIsFocused().assertIsNotSelected()
        compose.onNodeWithTag("language-fr").assertIsSelected()
        press("language-es", Key.DirectionCenter)
        assertEquals(listOf(AppLanguage.SPANISH), selections)
        compose.onNodeWithTag("language-es").assertIsFocused().assertIsSelected()
        compose.onNodeWithTag("language-fr").assertIsNotSelected()
    }

    @Test fun systemDefaultIsSelectedEvenWhenEnglishIsTheFallbackAndEdgesDoNotWrap() {
        compose.setContent { LanguageScreen(LanguageUi(LanguageState()), frame, {}, {}) }
        compose.onNodeWithTag("language-system").assertIsFocused().assertIsSelected()
        compose.onNodeWithTag("language-en").assertIsNotSelected()
        compose.onNodeWithTag("language-system-detail").assertTextContains("English", substring = true)
        press("language-system", Key.DirectionUp)
        press("language-system", Key.DirectionRight)
        compose.onNodeWithTag("language-system").assertIsFocused()
        var previous = "system"
        for (language in AppLanguage.entries) {
            press("language-$previous", Key.DirectionDown)
            compose.onNodeWithTag("language-${language.tag}").assertIsFocused().assertIsDisplayed()
            previous = language.tag
        }
        press("language-it", Key.DirectionDown)
        compose.onNodeWithTag("language-it").assertIsFocused()
    }

    @Test fun readFailureOffersARetryAndSuccessfulRetryFocusesTheActualPreference() {
        val state = mutableStateOf(LanguageUi(error = true))
        compose.setContent { LanguageScreen(state.value, frame, {}, { state.value = LanguageUi(LanguageState(AppLanguage.ITALIAN)) }) }
        compose.onNodeWithTag("language-retry").assertIsFocused()
        compose.onNodeWithTag("language-system").assertHasNoClickAction()
        press("language-retry", Key.DirectionCenter)
        compose.onNodeWithTag("notice-panel").assertDoesNotExist()
        compose.onNodeWithTag("language-it").assertIsFocused().assertIsSelected()
    }

    @Test fun pendingWriteKeepsTheFocusAndFailureKeepsTheConfirmedChoice() {
        val state = mutableStateOf(LanguageUi(LanguageState(AppLanguage.FRENCH)))
        compose.setContent { LanguageScreen(state.value, frame, {}, {}) }
        compose.onNodeWithTag("language-fr").assertIsFocused()
        compose.runOnIdle { state.value = state.value.copy(loading = true) }
        compose.onNodeWithTag("language-fr").assertIsFocused().assertIsSelected()
        compose.runOnIdle { state.value = state.value.copy(loading = false, error = true) }
        compose.onNodeWithTag("language-fr").assertIsFocused().assertIsSelected()
        compose.onNodeWithTag("notice-panel").assertExists()
        for (above in listOf("language-fr", "language-es", "language-en", "language-de", "language-system")) press(above, Key.DirectionUp)
        compose.onNodeWithTag("language-retry").assertIsFocused()
    }
}
