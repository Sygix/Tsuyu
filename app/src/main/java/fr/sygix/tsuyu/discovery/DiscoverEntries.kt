/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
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
        val ui by model.ui.collectAsStateWithLifecycle()
        DiscoverScreen(
            ui, host.frame(DiscoverList), onFocus = model::focused, onSelect = model::select, onRetry = model.catalogs::retry,
            openEntry = { host.open(DiscoverDetail(it)) },
            openSources = {
                model.openingSources()
                host.open(DiscoverSources)
            },
        )
    }
    entry<DiscoverDetail> { page ->
        val model = destinationViewModel { DiscoverDetailViewModel(page.entry, catalogs(it)) }
        val ui by model.ui.collectAsStateWithLifecycle()
        DiscoverDetailScreen(
            ui, host.frame(page), onSeen = model::identityVisible,
            open = { model.open { app -> openCatalogPage(app, host::launch) } }, openQr = { host.open(DiscoverQr(page.entry)) },
        )
        host.CloseWhen(ui == DiscoverDetailUi.Gone, page)
    }
    entry<DiscoverQr> { page ->
        val model = destinationViewModel { DiscoverDetailViewModel(page.entry, catalogs(it)) }
        val ui by model.ui.collectAsStateWithLifecycle()
        DiscoverQrScreen(ui, host.frame(page))
        host.CloseWhen(ui == DiscoverDetailUi.Gone, page)
    }
    entry<DiscoverSources> {
        val model = destinationViewModel { SourcesViewModel(catalogs(it)) }
        val ui by model.ui.collectAsStateWithLifecycle()
        SourcesScreen(
            ui, host.frame(DiscoverSources), onFocus = model::focused,
            onRetry = model.catalogs::retry, onRefresh = model.catalogs::refresh, onRemove = model.catalogs::remove,
            openAdd = { host.open(DiscoverAddSource) },
        )
    }
    entry<DiscoverAddSource> {
        val model = destinationViewModel { AddSourceViewModel(catalogs(it)) }
        val ui by model.ui.collectAsStateWithLifecycle()
        AddSourceScreen(ui, host.frame(DiscoverAddSource), model::input, model::confirm)
        host.CloseWhen(ui.added, DiscoverAddSource)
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
