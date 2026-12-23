/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.os.Build
import android.os.Bundle
import fr.sygix.tsuyu.language.LocalizedActivity
import androidx.activity.compose.BackHandler
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.sygix.tsuyu.tsuyuViewModel

class AccessActivity : LocalizedActivity() {
    private var back: () -> Unit = ::finish
    private var resumed: () -> Unit = {}
    override fun onLanguageGateBack() = back()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try { window.setHideOverlayWindows(true) }
            catch (denied: SecurityException) { android.util.Log.w("Tsuyu", "Overlay hiding unavailable on this firmware", denied) }
        }
        val token = intent.getStringExtra("request")
        if (token == null) showList() else showRequest(token)
    }

    private fun showRequest(token: String) {
        val model = tsuyuViewModel { graph ->
            ConsentViewModel(
                applicationContext.packageManager, { graph.broker.server.value }, token, graph.screenIo(),
                ended = graph.requestEnded, serverUpdates = graph.broker.server,
            )
        }
        back = model::back
        lifecycleScope.launch { model.ui.first { it == ConsentUi.Finished }; finish() }
        setLocalizedContent {
            ConsentScreen(model.ui.collectAsStateWithLifecycle().value, model::choose, model::back)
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
        lifecycleScope.launch { model.ui.first { it.finished }; finish() }
        setLocalizedContent {
            BackHandler(onBack = model::back)
            AccessScreen(model.ui.collectAsStateWithLifecycle().value, model::revoke, model::refresh, model::back, model::reset, model::focused)
        }
    }

    override fun onResume() {
        super.onResume()
        resumed()
    }

    companion object { internal const val FROM_DIAGNOSTICS = "fromDiagnostics" }
}
