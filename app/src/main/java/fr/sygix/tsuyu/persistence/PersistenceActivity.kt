/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.persistence

import android.os.Bundle
import android.content.Intent
import fr.sygix.tsuyu.MainActivity
import fr.sygix.tsuyu.language.LocalizedActivity
import androidx.activity.compose.BackHandler
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.ui.*

class PersistenceActivity : LocalizedActivity() {
    private lateinit var model: PersistenceViewModel
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = TsuyuGraph.get(this)
        model = ViewModelProvider(this, object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return PersistenceViewModel(graph.persistenceController) as T
            }
        })[PersistenceViewModel::class.java]
        setLocalizedContent {
            val ui = model.ui.collectAsStateWithLifecycle().value
            BackHandler { back() }
            PersistenceScreen(ui) { action ->
                when (action) {
                    Action.BACK -> back()
                    Action.RESUME_HOME -> {
                        startActivity(Intent(this, MainActivity::class.java).setAction(MainActivity.SHOW_START)
                            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                        finish()
                    }
                    Action.SETTINGS -> {
                        SettingsNavigation.open(
                            { startActivity(SettingsNavigation.intent(graph.coordinator.state.value.developer)) },
                            model::settingsFailed,
                        )
                    }
                    else -> model.act(action)
                }
            }
        }
    }
    private fun back() { if (model.optional) model.act(Action.BACK) else finish() }
    override fun onResume() { super.onResume(); model.refresh() }
}
