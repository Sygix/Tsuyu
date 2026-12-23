/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.distribution

import androidx.navigation3.runtime.EntryProviderScope
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.legacy
import fr.sygix.tsuyu.host.SettingsUpdates
import fr.sygix.tsuyu.host.TsuyuHost
import fr.sygix.tsuyu.update.UpdateActivity

fun EntryProviderScope<Destination>.updateEntries(host: TsuyuHost) {
    legacy<SettingsUpdates>(UpdateActivity::class.java)
}
