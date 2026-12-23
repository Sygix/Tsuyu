/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import androidx.navigation3.runtime.EntryProviderScope
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.DiscoverList
import fr.sygix.tsuyu.host.legacy
import fr.sygix.tsuyu.host.TsuyuHost

fun EntryProviderScope<Destination>.discoverEntries(host: TsuyuHost) {
    legacy<DiscoverList>(DiscoveryActivity::class.java)
}
