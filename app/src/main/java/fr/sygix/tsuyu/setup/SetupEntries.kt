/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.setup

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.Setup
import fr.sygix.tsuyu.host.TsuyuHost
import fr.sygix.tsuyu.host.destinationViewModel
import fr.sygix.tsuyu.persistence.PersistenceStorage
import java.io.IOException

fun EntryProviderScope<Destination>.setupEntries(host: TsuyuHost) = entry<Setup> {
    val model = destinationViewModel { graph ->
        val persistence = graph.persistenceController
        SetupViewModel(graph.coordinator, graph.manualService, persistence.state, { graph.persistence.authorizedBefore() },
            persistence::recovered, persistence::enable)
    }
    val activity = LocalActivity.current
    val ui by model.ui.collectAsStateWithLifecycle()
    LifecycleResumeEffect(model) {
        model.caller(activity?.openingApplication())
        onPauseOrDispose { }
    }
    val back = { if (!model.back()) host.back() }
    BackHandler(onBack = back)
    SetupScreen(ui, host.frame(Setup)) { action ->
        when (action) {
            SetupAction.SETTINGS -> host.openSettings(ui.developer, model::settingsUnavailable)
            SetupAction.SHOW_REQUEST -> activity?.moveTaskToBack(true)
            SetupAction.LATER, SetupAction.HOME -> host.back()
            SetupAction.RETURN -> activity?.finish()
            else -> model.act(action)
        }
    }
}

private suspend fun PersistenceStorage.authorizedBefore() = try { read().authorizedBefore } catch (failure: IOException) {
    Log.e("Tsuyu", "Earlier authorization unreadable", failure)
    false
}
