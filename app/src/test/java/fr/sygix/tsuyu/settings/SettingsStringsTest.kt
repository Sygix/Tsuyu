/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.assertTranslated
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsStringsTest {
    @Test fun everyTextIsTranslatedWithTheSameArguments() {
        assertTranslated("settings_", setOf("settings_pause", "settings_state", "settings_version"))
        if (R.string::class.java.fields.any { it.name.startsWith("update_") }) assertTranslated("update_")
    }
}
