/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import android.content.Intent
import android.os.Bundle
import fr.sygix.tsuyu.language.LocalizedActivity
import androidx.lifecycle.lifecycleScope
import fr.sygix.tsuyu.home.HomeDestination
import fr.sygix.tsuyu.home.HomeViewModel
import fr.sygix.tsuyu.home.homeViewModel
import fr.sygix.tsuyu.host.Home
import fr.sygix.tsuyu.host.SavedPath
import fr.sygix.tsuyu.host.Section
import fr.sygix.tsuyu.host.SettingsLanguage
import fr.sygix.tsuyu.host.TsuyuHost
import fr.sygix.tsuyu.host.sectionEntries
import fr.sygix.tsuyu.setup.openingApplication
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.launch

class MainActivity : LocalizedActivity() {
    private lateinit var model: HomeViewModel
    private lateinit var host: TsuyuHost
    private val path = SavedPath(this)
    private var observer: AutoCloseable? = null
    override val gatesUncertainLanguage get() = host.stack.top != SettingsLanguage
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = TsuyuGraph.get(this)
        model = tsuyuViewModel {
            it.distribution.homeCreated()
            it.homeViewModel()
        }
        host = TsuyuHost(this, path.stack { model.cancelPending(); finish() }) { host ->
            entry<Home> { HomeDestination(host, model, ::refresh) }
            sectionEntries(host)
        }
        performEvents(model.openSettings) { host.openSettings(it, model::settingsFailed) }
        lifecycleScope.launch { languageModel.ui.collect { ui -> ui.language?.let { model.language(it.selected) } } }
        lifecycleScope.launch { graph.broker.server.withIndex().collect { (index, server) -> if (server == null) model.died() else if (index > 0) model.resume() } }
        lifecycleScope.launch {
            graph.persistence.state
                .catch { failure -> android.util.Log.e("Tsuyu", "Persistence state unreadable", failure); graph.persistenceController.refresh() }
                .collect { graph.persistenceController.storageChanged(it) }
        }
        setLocalizedContent { host.Display() }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == SHOW_START) {
            host.section(Section.HOME)
            model.showStart()
        }
    }
    override fun onStart() {
        super.onStart()
        try { observer = TsuyuGraph.get(this).settings.observe { model.resume() } }
        catch (unavailable: Exception) { model.settingsFailed() }
    }
    override fun onResume() { super.onResume(); model.caller(openingApplication()); refresh() }
    private fun refresh() {
        model.resume()
        lifecycleScope.launch { TsuyuGraph.get(this@MainActivity).persistenceController.refresh() }
    }
    override fun onStop() {
        try { observer?.close() } catch (failure: Exception) { model.settingsFailed() }
        observer = null
        super.onStop()
    }
    companion object { const val SHOW_START = "fr.sygix.tsuyu.SHOW_START" }
}
