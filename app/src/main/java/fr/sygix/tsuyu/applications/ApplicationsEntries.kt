/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import androidx.navigation3.runtime.EntryProviderScope
import fr.sygix.tsuyu.access.AccessActivity
import fr.sygix.tsuyu.host.ApplicationsList
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.legacy
import fr.sygix.tsuyu.host.TsuyuHost

fun EntryProviderScope<Destination>.applicationsEntries(host: TsuyuHost) {
    legacy<ApplicationsList>(AccessActivity::class.java)
}
