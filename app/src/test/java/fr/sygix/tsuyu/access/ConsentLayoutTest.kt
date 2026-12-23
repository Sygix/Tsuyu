/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import fr.sygix.tsuyu.clients.readableLabel
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.LargeText
import fr.sygix.tsuyu.ui.capture
import fr.sygix.tsuyu.ui.inLanguage
import fr.sygix.tsuyu.ui.languages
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
class ConsentLayoutTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val label = requireNotNull(readableLabel("Wohnzimmer Mediensteuerung Application interminable ".repeat(20)))

    private fun app(index: Int) = AccessApp(
        "$index $label", Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) },
        "org.example.mediensteuerung.wohnzimmer.application.interminable.client$index",
    )

    @Test fun everythingNeededToDecideStaysOnScreenInEveryLanguageWithLargeTextAndLongLabels() {
        var language by mutableStateOf("en")
        var apps by mutableStateOf(listOf(app(1)))
        compose.setContent { LargeText(language) { key(language, apps) { ConsentScreen(ConsentUi.Asking(apps), {}, {}) } } }
        val found = mutableListOf<String>()
        for (tag in languages) for (count in listOf(1, 2, 3, 12)) {
            language = tag
            apps = List(count) { app(it + 1) }
            compose.waitForIdle()
            val case = "$tag $count"
            val resources = compose.activity.inLanguage(tag).resources
            compose.capture("CONS.large.$tag.$count")
            found += compose.textProblems(case, resources.getString(R.string.consent_title))
            found += compose.textProblems(case, resources.getString(R.string.consent_body))
            for (app in apps.take(3)) {
                found += compose.textProblems(case, app.name, mayBeCut = true)
                found += compose.textProblems(case, app.packageName, mayBeCut = true)
            }
            if (count in 2..3) found += compose.textProblems(case, resources.getString(R.string.consent_group))
            if (count == 12) found += compose.textProblems(case, resources.getString(R.string.consent_group_count, 12))
            for (tile in ConsentTile.entries) for (text in listOf(tile.label, tile.effect)) {
                found += compose.textProblems(case, resources.getString(text), inside = hasClickAction())
            }
        }
        assertEquals(emptyList<String>(), found)
    }
}
