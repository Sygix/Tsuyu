/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTextExactly
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.toSize
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.capture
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
class ConsentLayoutTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val label = requireNotNull(readableLabel("Wohnzimmer Mediensteuerung Application interminable ".repeat(20)))

    private fun app(index: Int) = AccessApp(
        "$index $label", Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) },
        "org.example.mediensteuerung.wohnzimmer.application.interminable.client$index",
    )

    private fun problems(case: String, text: String, mayBeCut: Boolean = false, inside: SemanticsMatcher? = null): List<String> {
        val matcher = hasTextExactly(text).let { if (inside == null) it else it and hasAnyAncestor(inside) }
        val node = compose.onNode(matcher, useUnmergedTree = true)
        val shown = node.fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val hints = compose.onNodeWithTag("hint-bar", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        return listOfNotNull(
            "clipped".takeIf { shown.size.toSize() != Size(shown.boundsInRoot.width, shown.boundsInRoot.height) },
            "under the hints".takeIf { shown.positionInRoot.y + shown.size.height > hints },
            "cut".takeIf { !mayBeCut && layouts.single().hasVisualOverflow },
            "too many lines".takeIf { mayBeCut && layouts.single().lineCount > 2 },
        ).map { "$case: $it: $text" }
    }

    @Test fun everythingNeededToDecideStaysOnScreenInEveryLanguageWithLargeTextAndLongLabels() {
        var language by mutableStateOf("en")
        var apps by mutableStateOf(listOf(app(1)))
        fun context(base: Context) = base.createConfigurationContext(
            Configuration(base.resources.configuration).apply { setLocales(LocaleList.forLanguageTags(language)); fontScale = 1.3f },
        )
        compose.setContent {
            val localized = context(LocalContext.current)
            CompositionLocalProvider(
                LocalConfiguration provides localized.resources.configuration, LocalResources provides localized.resources,
                LocalDensity provides Density(2f, 1.3f),
            ) { key(language, apps) { ConsentScreen(ConsentUi.Asking(apps), {}, {}) } }
        }
        val found = mutableListOf<String>()
        for (tag in listOf("en", "fr", "de", "es", "it")) for (count in listOf(1, 2, 3, 12)) {
            language = tag
            apps = List(count) { app(it + 1) }
            compose.waitForIdle()
            val case = "$tag $count"
            val resources = context(compose.activity).resources
            compose.capture("CONS.large.$tag.$count")
            found += problems(case, resources.getString(R.string.consent_title))
            found += problems(case, resources.getString(R.string.consent_body))
            for (app in apps.take(3)) {
                found += problems(case, app.name, mayBeCut = true)
                found += problems(case, app.packageName, mayBeCut = true)
            }
            if (count in 2..3) found += problems(case, resources.getString(R.string.consent_group))
            if (count == 12) found += problems(case, resources.getString(R.string.consent_group_count, 12))
            for (tile in ConsentTile.entries) found += problems(case, resources.getString(tile.label), inside = hasClickAction())
        }
        assertEquals(emptyList<String>(), found)
    }
}
