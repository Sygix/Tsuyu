/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTextExactly
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.toSize

const val LARGE_TEXT = 1.3f
val languages = listOf("en", "fr", "de", "es", "it")

fun Context.inLanguage(language: String): Context = createConfigurationContext(
    Configuration(resources.configuration).apply { setLocales(LocaleList.forLanguageTags(language)); fontScale = LARGE_TEXT },
)

@Composable
fun LargeText(language: String, content: @Composable () -> Unit) {
    val resources = LocalContext.current.inLanguage(language).resources
    CompositionLocalProvider(
        LocalConfiguration provides resources.configuration, LocalResources provides resources,
        LocalDensity provides Density(2f, LARGE_TEXT), content = content,
    )
}

fun ComposeTestRule.textProblems(case: String, text: String, mayBeCut: Boolean = false, inside: SemanticsMatcher? = null): List<String> {
    val matcher = hasTextExactly(text).let { if (inside == null) it else it and hasAnyAncestor(inside) }
    val node = onNode(matcher, useUnmergedTree = true)
    val shown = node.fetchSemanticsNode()
    val layouts = mutableListOf<TextLayoutResult>()
    node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
    val hints = onNodeWithTag("hint-bar", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
    return listOfNotNull(
        "clipped".takeIf { shown.size.toSize() != Size(shown.boundsInRoot.width, shown.boundsInRoot.height) },
        "under the hints".takeIf { shown.positionInRoot.y + shown.size.height > hints },
        "cut".takeIf { !mayBeCut && layouts.single().hasVisualOverflow },
        "too many lines".takeIf { mayBeCut && layouts.single().lineCount > 2 },
    ).map { "$case: $it: $text" }
}
