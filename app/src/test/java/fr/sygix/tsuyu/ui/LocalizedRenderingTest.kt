/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import fr.sygix.tsuyu.access.ConsentFailure
import fr.sygix.tsuyu.access.ConsentScreen
import fr.sygix.tsuyu.access.ConsentUi
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34], qualifiers = "de-w960dp-h540dp-xhdpi")
class LocalizedRenderingTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aLabelQuotedInFrenchInTheSpecsRendersInGerman() {
        val state = mutableStateOf<ConsentUi>(ConsentUi.Failed(ConsentFailure.EXPIRED))
        compose.setContent { ConsentScreen(state.value, {}, {}) }
        compose.onNodeWithText("Schließen").assertIsFocused()
        compose.onNodeWithText("Anfrage abgelaufen").assertIsDisplayed()
        compose.runOnIdle { state.value = ConsentUi.Failed(ConsentFailure.UNCONFIRMED) }
        compose.onNodeWithText("Antwort nicht bestätigt").assertIsDisplayed()
    }
}
