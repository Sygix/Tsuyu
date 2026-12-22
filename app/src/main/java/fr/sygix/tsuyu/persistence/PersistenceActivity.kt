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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.sygix.tsuyu.performEvents
import fr.sygix.tsuyu.tsuyuViewModel
import fr.sygix.tsuyu.ui.*

class PersistenceActivity : LocalizedActivity() {
    private lateinit var model: PersistenceViewModel
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model = tsuyuViewModel { PersistenceViewModel(it.persistenceController) }
        performEvents(model.events, ::perform)
        setLocalizedContent {
            val ui = model.ui.collectAsStateWithLifecycle().value
            BackHandler { model.act(Action.BACK) }
            PersistenceScreen(ui, model::act)
        }
    }
    private fun perform(event: PersistenceEvent) {
        when (event) {
            PersistenceEvent.ResumeHome -> {
                startActivity(Intent(this, MainActivity::class.java).setAction(MainActivity.SHOW_START)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                finish()
            }
            is PersistenceEvent.Settings -> SettingsNavigation.open({ startActivity(SettingsNavigation.intent(event.developer)) }, model::settingsFailed)
            PersistenceEvent.Close -> finish()
        }
    }
    override fun onResume() { super.onResume(); model.refresh() }
}
