/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.setup

import android.app.Application
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.R
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FirstLaunchStringsTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val fields = R.string::class.java.fields.filter { it.name.startsWith("first_launch_") }
    private val texts = listOf("en", "fr", "de", "es", "it").associateWith { language ->
        val resources = application.createConfigurationContext(Configuration().apply { setLocale(Locale.forLanguageTag(language)) }).resources
        fields.associate { it.name to resources.getString(it.getInt(null)) }
    }

    @Test fun everyTextIsTranslatedWithTheSameArguments() {
        val arguments = Regex("%\\d\\$[sd]")
        val english = texts.getValue("en")
        for ((language, translated) in texts - "en") for ((name, text) in translated) {
            assertTrue("$language $name", text != english.getValue(name))
            assertEquals("$language $name", arguments.findAll(english.getValue(name)).map { it.value }.toSet(), arguments.findAll(text).map { it.value }.toSet())
        }
    }

    @Test fun noFirstLaunchTextSpeaksOfRestoring() {
        val restore = Regex("restaur|restor|wiederherst|ripristin", RegexOption.IGNORE_CASE)
        assertEquals(emptyList<String>(), texts.flatMap { (language, translated) ->
            translated.filterValues(restore::containsMatchIn).keys.map { "$language $it" }
        })
    }

    @Test fun theDebuggingStepSaysThatThePortStaysOpenForAuthorizedDevicesOnly() {
        val note = "first_launch_debugging_note"
        assertEquals(R.string.first_launch_debugging_note, SetupPage.DEBUGGING.note)
        assertTrue(texts.getValue("fr").getValue(note).run { contains("réseau local") && contains("seuls les appareils autorisés") })
    }
}
