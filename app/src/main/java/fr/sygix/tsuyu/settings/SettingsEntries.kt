/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.Section
import fr.sygix.tsuyu.host.SettingsAuthor
import fr.sygix.tsuyu.host.SettingsBoot
import fr.sygix.tsuyu.host.SettingsDetails
import fr.sygix.tsuyu.host.SettingsExpiry
import fr.sygix.tsuyu.host.SettingsLanguage
import fr.sygix.tsuyu.host.SettingsOverview
import fr.sygix.tsuyu.host.TsuyuHost
import fr.sygix.tsuyu.host.destinationViewModel
import fr.sygix.tsuyu.language.LanguageScreen
import fr.sygix.tsuyu.language.LanguageViewModel

fun EntryProviderScope<Destination>.settingsEntries(host: TsuyuHost) {
    entry<SettingsOverview> {
        val model = destinationViewModel(::settingsModel)
        val ui by model.ui.collectAsStateWithLifecycle()
        val language by host.models[LanguageViewModel::class.java].ui.collectAsStateWithLifecycle()
        WhileShown(model::watch)
        SettingsScreen(
            ui, language.language?.selected?.nativeName, host.frame(SettingsOverview),
            host::open, model::act, model::keepRunning, model::confirmStop,
        )
    }
    entry<SettingsDetails> {
        val model = destinationViewModel(::settingsModel)
        val ui by model.ui.collectAsStateWithLifecycle()
        WhileShown(model::watch)
        DetailsScreen(ui, installedVersion(), host.frame(SettingsDetails), { host.open(SettingsAuthor) }, { action ->
            if (action == ServiceAction.OPEN_ANDROID) host.openSettings(model.developer, model::androidUnavailable) else model.act(action)
        }, model::keepRunning, model::confirmStop)
    }
    entry<SettingsAuthor> { AuthorScreen(installedVersion(), host.frame(SettingsAuthor)) }
    entry<SettingsBoot> {
        val model = destinationViewModel { StartupViewModel(it.persistenceController) }
        val ui by model.ui.collectAsStateWithLifecycle()
        WhileShown(model::watch)
        StartupScreen(ui, host.frame(SettingsBoot), { host.open(SettingsExpiry) }) { action ->
            when (action) {
                StartupAction.GO_TO_START -> host.section(Section.HOME)
                StartupAction.OPEN_ANDROID -> host.openSettings(model.developer, model::androidUnavailable)
                else -> model.act(action)
            }
        }
    }
    entry<SettingsExpiry> {
        val model = destinationViewModel { ExpiryViewModel(it.persistenceController) }
        val ui by model.ui.collectAsStateWithLifecycle()
        WhileShown(model::watch)
        ExpiryScreen(ui, host.frame(SettingsExpiry)) { if (it == ExpiryAction.KEEP) host.back() else model.act(it) }
    }
    entry<SettingsLanguage> {
        val model = host.models[LanguageViewModel::class.java]
        val ui by model.ui.collectAsStateWithLifecycle()
        LanguageScreen(ui, host.frame(SettingsLanguage), model::select, model::refresh)
    }
}

private fun settingsModel(graph: TsuyuGraph) =
    SettingsViewModel(graph.coordinator, graph.manualService, graph.persistenceController, graph.distribution.updateSummary, graph.scope)

@Composable
private fun installedVersion(): String {
    val context = LocalContext.current
    return remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
}

@Composable
internal fun WhileShown(refresh: suspend () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { refresh() } }
}
