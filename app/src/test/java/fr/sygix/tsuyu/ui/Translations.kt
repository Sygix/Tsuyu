/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.util.Locale

val translations = listOf("fr", "de", "es", "it")

fun localized(language: String): Context = ApplicationProvider.getApplicationContext<Context>()
    .createConfigurationContext(Configuration().apply { setLocale(Locale.forLanguageTag(language)) })

fun assertTranslated(prefix: String, same: Set<String> = emptySet()) {
    val keys = R.string::class.java.fields.filter { it.name.startsWith(prefix) }.associate { it.name to it.getInt(null) }
    assertTrue(prefix, keys.isNotEmpty())
    val english = localized("en")
    translations.forEach { language ->
        val translated = localized(language)
        keys.forEach { (name, id) ->
            assertEquals("$name in $language", "%1\$s" in english.getString(id), "%1\$s" in translated.getString(id))
            if (name !in same) assertTrue("$name in $language", translated.getString(id) != english.getString(id))
        }
    }
}
