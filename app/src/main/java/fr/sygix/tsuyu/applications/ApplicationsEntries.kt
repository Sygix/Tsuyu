/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import fr.sygix.tsuyu.host.ApplicationDetail
import fr.sygix.tsuyu.host.ApplicationsList
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.TsuyuHost
import fr.sygix.tsuyu.host.WhileShown
import fr.sygix.tsuyu.host.destinationViewModel
import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.ui.scaffold.Section

fun EntryProviderScope<Destination>.applicationsEntries(host: TsuyuHost) {
    entry<ApplicationsList> { destination ->
        val model = destinationViewModel { ApplicationsViewModel(it.clientFeed(BoundedIo())) }
        val ui by model.ui.collectAsStateWithLifecycle()
        WhileShown(Lifecycle.State.STARTED, model.feed::watch)
        ApplicationsScreen(
            ui, host.frame(destination),
            onOpen = {
                model.opened(it)
                host.open(ApplicationDetail(it))
            },
            onSelect = model::select, onFocus = model::focused, onRetry = model.feed::refresh, onStart = { host.section(Section.HOME) },
        )
    }
    entry<ApplicationDetail> { destination ->
        val model = destinationViewModel { graph ->
            val io = BoundedIo()
            ApplicationDetailViewModel(destination.uid, graph.clientFeed(io), { graph.broker.server.value }, io)
        }
        val ui by model.ui.collectAsStateWithLifecycle()
        WhileShown(Lifecycle.State.STARTED, model.feed::watch)
        ApplicationDetailScreen(
            ui, host.frame(destination),
            onAction = model::act, onFocus = model::focused, onRetry = model::refresh, onStart = { host.section(Section.HOME) },
        )
        host.CloseWhen(ui == ApplicationDetailUi.Closed, destination)
    }
}
