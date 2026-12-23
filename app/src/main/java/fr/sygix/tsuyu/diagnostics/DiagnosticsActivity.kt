/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.diagnostics

import android.os.Bundle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import fr.sygix.tsuyu.access.readableLabel
import fr.sygix.tsuyu.language.LocalizedActivity
import fr.sygix.tsuyu.performEvents
import fr.sygix.tsuyu.tsuyuViewModel
import kotlinx.coroutines.launch

internal class DiagnosticsActivity : LocalizedActivity() {
    private lateinit var model: DiagnosticsViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model = tsuyuViewModel { graph ->
            val manager = applicationContext.packageManager
            DiagnosticsViewModel(graph.broker.server, { readableLabel(manager.getApplicationInfo(it, 0).loadLabel(manager)) ?: it }, graph.screenIo())
        }
        performEvents(model.events, ::perform)
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { model.observe() } }
        setLocalizedContent {
            DiagnosticsScreen(model.ui.collectAsStateWithLifecycle().value, { model.act(it.action, it.id) }, { model.act(DiagnosticAction.BACK) }, model::focused)
        }
    }

    private fun perform(event: DiagnosticsEvent) {
        when (event) {
            DiagnosticsEvent.START_RECOVERY -> {
                setResult(START_RECOVERY)
                finish()
            }
            DiagnosticsEvent.ACCESS -> {
                setResult(OPEN_APPLICATIONS)
                finish()
            }
            DiagnosticsEvent.CLOSE -> finish()
        }
    }

    companion object {
        const val START_RECOVERY = RESULT_FIRST_USER
        const val OPEN_APPLICATIONS = RESULT_FIRST_USER + 1
    }
}
