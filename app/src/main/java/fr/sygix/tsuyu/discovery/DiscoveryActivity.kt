/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.language.LocalizedActivity

class DiscoveryActivity : LocalizedActivity() {
    private lateinit var model: DiscoveryViewModel
    private var returningFromPage: DiscoveryReturn? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = savedInstanceState?.getBundle("discovery-external-return")
        val restored = saved?.getString("entry")?.let { DiscoveryReturn(it, saved.getStringArrayList("fallbacks").orEmpty()) }
        val graph = TsuyuGraph.get(this)
        val factory = viewModelFactory {
            initializer { DiscoveryViewModel(graph.catalogStore, graph.catalogReader, restored) }
        }
        model = ViewModelProvider(this, factory)[DiscoveryViewModel::class.java]
        returningFromPage = restored
        setLocalizedContent {
            BackHandler { back() }
            DiscoveryScreen(model.ui.collectAsStateWithLifecycle().value, model, ::openPage, ::back)
        }
    }

    override fun onResume() {
        super.onResume()
        if (returningFromPage != null) {
            returningFromPage = null
            model.externalReturned()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        returningFromPage?.let { saved ->
            outState.putBundle("discovery-external-return", Bundle().apply {
                putString("entry", saved.entry)
                putStringArrayList("fallbacks", ArrayList(saved.fallbacks))
            })
        }
        super.onSaveInstanceState(outState)
    }

    private fun openPage(app: CatalogApp) {
        val returning = model.rememberExternal(app) ?: return
        if (openCatalogPage(app, ::startActivity)) returningFromPage = returning
        else model.openFailed()
    }

    private fun back() {
        if (!model.back()) finish()
    }
}

internal fun openCatalogPage(app: CatalogApp, launch: (Intent) -> Unit): Boolean = try {
    launch(Intent(Intent.ACTION_VIEW, Uri.parse(app.page.toASCIIString())).addCategory(Intent.CATEGORY_BROWSABLE))
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}
