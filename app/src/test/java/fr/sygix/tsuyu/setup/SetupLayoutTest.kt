/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.setup

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import fr.sygix.tsuyu.ui.LargeText
import fr.sygix.tsuyu.ui.capture
import fr.sygix.tsuyu.ui.inLanguage
import fr.sygix.tsuyu.ui.languages
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.Section
import fr.sygix.tsuyu.ui.textProblems
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
class SetupLayoutTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun everyActionStaysAboveTheHintsWithoutScrollingInEveryLanguageWithLargeText() {
        val pages = SetupPage.entries.map { SetupUi(it, SetupPresenter.actions(it), it.step?.let { SetupProgress(4, 4) }, askedAgain = it == SetupPage.WAITING) } +
            SetupUi(SetupPage.DONE, listOf(SetupAction.RETURN), caller = "Wohnzimmer Mediensteuerung")
        var language by mutableStateOf("en")
        var ui by mutableStateOf(pages.first())
        compose.setContent { LargeText(language) { key(language, ui) { SetupScreen(ui, ScreenFrame(Section.HOME)) {} } } }
        val found = mutableListOf<String>()
        for (tag in languages) for (page in pages) {
            language = tag
            ui = page
            compose.waitForIdle()
            val case = "$tag ${page.page}"
            val resources = compose.activity.inLanguage(tag).resources
            if (page.page in setOf(SetupPage.WAITING, SetupPage.READY, SetupPage.HELP)) compose.capture("SETUP.large.$tag.${page.page}")
            val hints = compose.onNodeWithTag("hint-bar", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
            found += compose.textProblems(case, resources.getString(page.page.title))
            found += compose.textProblems(case, resources.getString(page.page.body))
            page.page.note?.let { found += compose.textProblems(case, resources.getString(it)) }
            for (action in page.actions) {
                val label = if (action == SetupAction.RETURN) resources.getString(action.label, page.caller) else resources.getString(action.label)
                found += compose.textProblems(case, label, inside = hasClickAction())
                val button = compose.onNode(hasClickAction() and hasText(label)).fetchSemanticsNode()
                if (button.positionInRoot.y + button.size.height > hints) found += "$case: button under the hints: $label"
            }
        }
        assertEquals(emptyList<String>(), found)
    }
}
