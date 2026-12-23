/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.language

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import fr.sygix.tsuyu.ui.capture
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
class LanguageStartupTest {
    @get:Rule val compose = createComposeRule()

    @Test fun loadingThenAnErrorThatFocusesItsRetry() {
        var ui by mutableStateOf(LanguageUi(loading = true))
        var retries = 0
        compose.setContent { LanguageStartup(ui, { retries++ }, {}) }
        compose.onNodeWithTag("loading").assertExists()
        compose.capture("language-startup-loading")
        compose.runOnIdle { ui = LanguageUi(error = true) }
        compose.onNodeWithText("Réessayer").assertIsFocused()
        compose.capture("language-startup-error")
        compose.onNodeWithText("Réessayer").performKeyInput { pressKey(Key.DirectionCenter) }
        compose.runOnIdle { assertEquals(1, retries) }
    }
}
