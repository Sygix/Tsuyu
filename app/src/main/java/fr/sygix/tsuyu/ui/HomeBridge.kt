/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.sygix.tsuyu.host.HelpOverview
import fr.sygix.tsuyu.host.Home
import fr.sygix.tsuyu.host.Section
import fr.sygix.tsuyu.host.SettingsDetails
import fr.sygix.tsuyu.host.Setup
import fr.sygix.tsuyu.host.TsuyuHost
import fr.sygix.tsuyu.host.homeBlock

private val blocks = mapOf(
    Section.APPLICATIONS.homeBlock.id to "action-apps",
    Section.DISCOVER.homeBlock.id to "action-discovery",
    Section.SETTINGS.homeBlock.id to "action-persistence",
    Section.HELP.homeBlock.id to "action-help",
)

@Composable
internal fun HomeBridge(host: TsuyuHost, model: HomeViewModel, refresh: () -> Unit) {
    val ui = model.ui.collectAsStateWithLifecycle().value
    val onTop = host.stack.top == Home
    BackHandler(enabled = onTop) { if (ui.screen == Screen.HOME) host.back() else model.back() }
    LifecycleResumeEffect(host) {
        host.stack.homeShown = true
        onPauseOrDispose { host.stack.homeShown = false }
    }
    LaunchedEffect(onTop) {
        if (onTop && host.stack.lastMove != null) {
            model.returned(host.stack.focusOf(Home)?.let { blocks[it.id] ?: it.id } ?: "action-main")
            refresh()
        }
    }
    HomeScreen(ui, onTop) { action ->
        val destination = when (action) {
            Action.ENABLE -> Setup
            Action.HELP -> HelpOverview
            Action.DETAILS -> SettingsDetails
            else -> null
        }
        if (destination != null && host.has(destination)) {
            model.open(destination, if (action == Action.HELP) "action-help" else "action-main")
        } else model.act(action)
    }
}
