/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import androidx.navigation3.runtime.EntryProviderScope
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.legacy
import fr.sygix.tsuyu.host.SettingsBoot
import fr.sygix.tsuyu.host.SettingsLanguage
import fr.sygix.tsuyu.host.TsuyuHost
import fr.sygix.tsuyu.language.LanguageActivity
import fr.sygix.tsuyu.persistence.PersistenceActivity

fun EntryProviderScope<Destination>.settingsEntries(host: TsuyuHost) {
    legacy<SettingsBoot>(PersistenceActivity::class.java)
    legacy<SettingsLanguage>(LanguageActivity::class.java)
}
