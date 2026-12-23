/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.distribution

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.SettingsBoot
import fr.sygix.tsuyu.host.SettingsUpdates
import fr.sygix.tsuyu.host.TsuyuHost
import fr.sygix.tsuyu.host.WhileShown
import fr.sygix.tsuyu.host.destinationViewModel
import fr.sygix.tsuyu.persistence.ManualPause
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.update.UpdateAction
import fr.sygix.tsuyu.update.UpdateViewModel
import fr.sygix.tsuyu.update.UpdatesScreen
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

fun EntryProviderScope<Destination>.updateEntries(host: TsuyuHost) {
    entry<SettingsUpdates> {
        val model = destinationViewModel(::updateModel)
        val ui by model.ui.collectAsStateWithLifecycle()
        WhileShown(Lifecycle.State.RESUMED, model::watch)
        LaunchedEffect(model) { model.preparation.collect { host.open(SettingsBoot) } }
        UpdatesScreen(ui, host.frame(SettingsUpdates)) { if (it == UpdateAction.OPEN_STARTUP) host.open(SettingsBoot) else model.act(it) }
    }
}

private fun updateModel(graph: TsuyuGraph): UpdateViewModel {
    val running = combine(graph.coordinator.state, graph.activation.state) { state, pause ->
        state.phase == Phase.RUNNING && pause == ManualPause.INACTIVE
    }
    graph.scope.launch { graph.updates.load() }
    return UpdateViewModel(graph.updates, running, graph.updateHost::prepared, graph.scope, graph.manualService::refresh)
}
