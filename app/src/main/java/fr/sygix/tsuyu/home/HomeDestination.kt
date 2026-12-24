/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.home

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.host.ApplicationDetail
import fr.sygix.tsuyu.host.ApplicationsList
import fr.sygix.tsuyu.host.Home
import fr.sygix.tsuyu.host.HomeExit
import fr.sygix.tsuyu.host.TsuyuHost
import fr.sygix.tsuyu.host.WhileShown
import fr.sygix.tsuyu.start.BoundedIo
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

@Composable
internal fun HomeDestination(host: TsuyuHost, model: HomeViewModel, refresh: () -> Unit) {
    val ui by model.ui.collectAsStateWithLifecycle()
    val onTop = host.stack.top == Home
    val activity = LocalActivity.current
    HomeExit(host.stack)
    BackHandler(onTop && ui.canCancel, model::cancel)
    LifecycleResumeEffect(ui.notice) {
        ui.notice?.let(model::shown)
        onPauseOrDispose { }
    }
    LifecycleStartEffect(model) {
        onStopOrDispose { if (activity?.isChangingConfigurations != true) model.left() }
    }
    WhileShown(Lifecycle.State.STARTED, model.feed::watch)
    LaunchedEffect(onTop) { if (onTop && host.stack.lastMove != null) refresh() }
    HomeScreen(
        ui, host.frame(Home),
        onAction = { if (it == HeroAction.RETURN) host.back() else model.act(it) },
        onOpen = { destination ->
            if (destination is ApplicationDetail || destination == ApplicationsList) model.feed.keep()
            host.open(destination)
        },
        onAskStop = model.stopping::ask, onKeep = model.stopping::keep, onStop = model.stopping::confirm,
    )
}

internal fun TsuyuGraph.homeViewModel() = HomeViewModel(
    coordinator, manualService, clientFeed(BoundedIo()),
    HomeSources(
        compatible = compatibility,
        persistence = persistenceController.state,
        saved = persistence.state,
        lost = lostSettings.lost,
        catalogCount = catalogStore.catalogs.map { saved -> saved.sumOf { it.snapshot?.apps.orEmpty().size }.takeIf { it > 0 } }
            .onStart { emit(null) }
            .catch { Log.e("Tsuyu", "Catalog count unavailable", it); emit(null) },
        updates = distribution.updateStatus?.combine(distribution.notice, ::HomeUpdates) ?: flowOf(null),
        clearLost = { lost -> scope.launch { lostSettings.clear(lost) } },
        clearUpdated = distribution::homeStopped,
    ),
)
