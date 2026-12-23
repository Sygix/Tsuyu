/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ApplicationsStringsTest {
    @Test fun everyTextIsTranslatedWithTheSameArguments() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val keys = R.string::class.java.fields.filter { it.name.startsWith("applications_") }
        val english = texts(context, "en", keys.map { it.getInt(null) })
        assertTrue(keys.isNotEmpty())
        listOf("fr", "de", "es", "it").forEach { language ->
            texts(context, language, keys.map { it.getInt(null) }).forEachIndexed { index, text ->
                assertEquals("${keys[index].name} in $language", "%1\$s" in english[index], "%1\$s" in text)
                if (keys[index].name != "applications_title") assertTrue("${keys[index].name} in $language", text != english[index])
            }
        }
    }

    private fun texts(context: Context, language: String, keys: List<Int>): List<String> {
        val localized = context.createConfigurationContext(Configuration().apply { setLocale(Locale.forLanguageTag(language)) })
        return keys.map(localized::getString)
    }
}
