/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.content.Intent
import android.os.Build
import android.os.Bundle
import fr.sygix.tsuyu.language.LocalizedActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.start.BoundedIo

class AccessActivity : LocalizedActivity() {
    private var back: () -> Unit = ::finish
    private var closing: Job? = null
    override fun onLanguageGateBack() = back()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try { window.setHideOverlayWindows(true) }
            catch (denied: SecurityException) { android.util.Log.w("Tsuyu", "Overlay hiding unavailable on this firmware", denied) }
        }
        intent.getStringExtra(REQUEST)?.let(::showRequest) ?: finish()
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
                    applicationContext.packageManager, { graph.broker.server.value }, token, BoundedIo(),
                    ended = graph.requestEnded, serverUpdates = graph.broker.server,
                )
            }
        })[token, ConsentViewModel::class.java]
        back = model::back
        closing = lifecycleScope.launch { model.ui.first { it == ConsentUi.Finished }; finish() }
        setLocalizedContent {
            ConsentScreen(model.ui.collectAsStateWithLifecycle().value, model::choose, model::back, request = token)
        }
    }

    private companion object { const val REQUEST = "request" }
}
