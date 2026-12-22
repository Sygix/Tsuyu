/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.diagnostics

import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.access.AccessActivity
import fr.sygix.tsuyu.language.LocalizedActivity
import kotlinx.coroutines.launch

internal class DiagnosticsActivity : LocalizedActivity() {
    private lateinit var model: DiagnosticsViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = TsuyuGraph.get(this)
        model = ViewModelProvider(this, object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val manager = applicationContext.packageManager
                @Suppress("UNCHECKED_CAST")
                return DiagnosticsViewModel(graph.broker.server, { manager.getApplicationInfo(it, 0).loadLabel(manager).toString() }, graph.screenIo()) as T
            }
        })[DiagnosticsViewModel::class.java]
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { model.observe() } }
        setLocalizedContent {
            DiagnosticsScreen(model.ui.collectAsStateWithLifecycle().value, ::handle, ::back, model::focused)
        }
    }

    private fun handle(control: DiagnosticControl) {
        when (control.action) {
            DiagnosticAction.OPEN -> model.open(control.id)
            DiagnosticAction.REFRESH -> model.refresh()
            DiagnosticAction.BACK -> back()
            DiagnosticAction.START -> {
                setResult(START_RECOVERY)
                finish()
            }
            DiagnosticAction.ACCESS -> startActivity(Intent(this, AccessActivity::class.java).putExtra(AccessActivity.FROM_DIAGNOSTICS, true))
        }
    }

    private fun back() {
        if (!model.back()) finish()
    }

    companion object { const val START_RECOVERY = RESULT_FIRST_USER }
}
