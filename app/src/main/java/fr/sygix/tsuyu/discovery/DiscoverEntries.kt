/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.DiscoverAddSource
import fr.sygix.tsuyu.host.DiscoverDetail
import fr.sygix.tsuyu.host.DiscoverList
import fr.sygix.tsuyu.host.DiscoverQr
import fr.sygix.tsuyu.host.DiscoverSources
import fr.sygix.tsuyu.host.TsuyuHost
import fr.sygix.tsuyu.host.destinationViewModel

internal fun EntryProviderScope<Destination>.discoverEntries(host: TsuyuHost, catalogs: (TsuyuGraph) -> Catalogs = { it.catalogs }) {
    entry<DiscoverList> {
        val model = destinationViewModel { DiscoverViewModel(catalogs(it), restoredEntry(host.frame(DiscoverList).restored)) }
        DiscoverScreen(
            model.ui.collectAsStateWithLifecycle().value, host.frame(DiscoverList), model,
            openEntry = { host.open(DiscoverDetail(it)) }, openSources = { host.open(DiscoverSources) },
        )
    }
    entry<DiscoverDetail> { page ->
        val model = destinationViewModel { DiscoverDetailViewModel(page.entry, catalogs(it)) }
        DiscoverDetailScreen(
            model.ui.collectAsStateWithLifecycle().value, host.frame(page), model,
            launch = { app -> openCatalogPage(app, host::launch) }, openQr = { host.open(DiscoverQr(page.entry)) }, gone = host::back,
        )
    }
    entry<DiscoverQr> { page ->
        val model = destinationViewModel { DiscoverDetailViewModel(page.entry, catalogs(it)) }
        DiscoverQrScreen(model.ui.collectAsStateWithLifecycle().value, host.frame(page), gone = host::back)
    }
    entry<DiscoverSources> {
        val model = destinationViewModel { SourcesViewModel(catalogs(it)) }
        SourcesScreen(model.ui.collectAsStateWithLifecycle().value, host.frame(DiscoverSources), model) { host.open(DiscoverAddSource) }
    }
    entry<DiscoverAddSource> {
        val model = destinationViewModel { AddSourceViewModel(catalogs(it)) }
        AddSourceScreen(model.ui.collectAsStateWithLifecycle().value, host.frame(DiscoverAddSource), model::input, model::confirm, added = host::back)
    }
}

internal fun openCatalogPage(app: CatalogApp, launch: (Intent) -> Unit): Boolean = try {
    launch(Intent(Intent.ACTION_VIEW, Uri.parse(app.page.toASCIIString())).addCategory(Intent.CATEGORY_BROWSABLE))
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}
