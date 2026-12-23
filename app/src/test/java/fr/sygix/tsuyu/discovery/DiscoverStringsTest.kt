/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.assertTranslated
import fr.sygix.tsuyu.ui.localized
import fr.sygix.tsuyu.ui.translations
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DiscoverStringsTest {
    @Test fun everyTextIsTranslatedWithTheSameArguments() =
        assertTranslated("discovery_", setOf("discovery_source", "discovery_site_label", "discovery_community"))

    @Test fun theNumberOfAppsAgreesInEveryLanguage() = (translations + "en").forEach { language ->
        fun count(apps: Int) = localized(language).resources.getQuantityString(R.plurals.discovery_count, apps, apps)
        listOf(1, 2, 1800).forEach { assertTrue("$it in $language", "$it" in count(it)) }
        assertNotEquals(language, count(1).replace("1", "2"), count(2))
    }
}
