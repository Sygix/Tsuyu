/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import fr.sygix.tsuyu.host.ApplicationDetail
import fr.sygix.tsuyu.host.ApplicationsList
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.Section
import fr.sygix.tsuyu.host.TsuyuHost
import fr.sygix.tsuyu.host.destinationViewModel

fun EntryProviderScope<Destination>.applicationsEntries(host: TsuyuHost) {
    entry<ApplicationsList> { destination ->
        val model = destinationViewModel { ApplicationsViewModel(it.clientFeed(it.screenIo())) }
        val ui by model.ui.collectAsStateWithLifecycle()
        WhileShown(model::watch)
        ApplicationsScreen(
            ui, host.frame(destination),
            onOpen = {
                model.opened(it)
                host.open(ApplicationDetail(it))
            },
            onSelect = model::select, onFocus = model::focused, onRetry = model::refresh, onStart = { host.section(Section.HOME) },
        )
    }
    entry<ApplicationDetail> { destination ->
        val model = destinationViewModel { graph ->
            val io = graph.screenIo()
            ApplicationDetailViewModel(destination.uid, graph.clientFeed(io), { graph.broker.server.value }, io)
        }
        val ui by model.ui.collectAsStateWithLifecycle()
        WhileShown(model::watch)
        ApplicationDetailScreen(
            ui, host.frame(destination),
            onAction = model::act, onFocus = model::focused, onRetry = model::refresh, onStart = { host.section(Section.HOME) },
        )
        if (ui == ApplicationDetailUi.Closed && host.stack.top == destination) LaunchedEffect(Unit) { host.back() }
    }
}

@Composable
private fun WhileShown(watch: suspend () -> Unit) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) { owner.repeatOnLifecycle(Lifecycle.State.STARTED) { watch() } }
}
