/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.content.Intent
import android.os.Build
import android.os.Bundle
import fr.sygix.tsuyu.language.LocalizedActivity
import androidx.activity.compose.BackHandler
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.tsuyuViewModel

class AccessActivity : LocalizedActivity() {
    private var back: () -> Unit = ::finish
    private var resumed: () -> Unit = {}
    private var closing: Job? = null
    override fun onLanguageGateBack() = back()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try { window.setHideOverlayWindows(true) }
            catch (denied: SecurityException) { android.util.Log.w("Tsuyu", "Overlay hiding unavailable on this firmware", denied) }
        }
        val token = intent.getStringExtra(REQUEST)
        if (token == null) showList() else showRequest(token)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val token = intent.getStringExtra(REQUEST) ?: return
        if (token == this.intent.getStringExtra(REQUEST)) return
        setIntent(intent)
        val dismissPrevious = back
        closing?.cancel()
        showRequest(token)
        dismissPrevious()
    }

    private fun showRequest(token: String) {
        val graph = TsuyuGraph.get(application)
        val model = ViewModelProvider(this, viewModelFactory {
            initializer {
                ConsentViewModel(
                    applicationContext.packageManager, { graph.broker.server.value }, token, graph.screenIo(),
                    ended = graph.requestEnded, serverUpdates = graph.broker.server,
                )
            }
        })[token, ConsentViewModel::class.java]
        back = model::back
        resumed = {}
        closing = lifecycleScope.launch { model.ui.first { it == ConsentUi.Finished }; finish() }
        setLocalizedContent {
            ConsentScreen(model.ui.collectAsStateWithLifecycle().value, model::choose, model::back, request = token)
        }
    }

    private fun showList() {
        val model = tsuyuViewModel { graph ->
            AccessViewModel(
                applicationContext, { graph.broker.server.value }, graph.screenIo(),
                accessRevisions = graph.accessRevision, serverUpdates = graph.broker.server,
                fromDiagnostics = intent.getBooleanExtra(FROM_DIAGNOSTICS, false),
            )
        }
        back = model::back
        resumed = model::resumed
        closing = lifecycleScope.launch { model.ui.first { it.finished }; finish() }
        setLocalizedContent {
            BackHandler(onBack = model::back)
            AccessScreen(model.ui.collectAsStateWithLifecycle().value, model::revoke, model::refresh, model::back, model::reset, model::focused)
        }
    }

    override fun onResume() {
        super.onResume()
        resumed()
    }

    companion object {
        internal const val FROM_DIAGNOSTICS = "fromDiagnostics"
        private const val REQUEST = "request"
    }
}
