/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.help

import fr.sygix.tsuyu.ui.assertTranslated
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HelpStringsTest {
    @Test fun everyTextIsTranslatedWithTheSameArguments() = assertTranslated("help_")
}
