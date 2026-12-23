/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.host

import androidx.navigation3.runtime.EntryProviderScope
import fr.sygix.tsuyu.applications.applicationsEntries
import fr.sygix.tsuyu.discovery.discoverEntries
import fr.sygix.tsuyu.distribution.updateEntries
import fr.sygix.tsuyu.help.helpEntries
import fr.sygix.tsuyu.settings.settingsEntries
import fr.sygix.tsuyu.setup.setupEntries

fun EntryProviderScope<Destination>.sectionEntries(host: TsuyuHost) {
    applicationsEntries(host)
    discoverEntries(host)
    settingsEntries(host)
    updateEntries(host)
    helpEntries(host)
    setupEntries(host)
}
