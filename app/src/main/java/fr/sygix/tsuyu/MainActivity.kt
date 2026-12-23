/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import android.content.Intent
import android.os.Bundle
import fr.sygix.tsuyu.language.LocalizedActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.savedstate.serialization.saved
import fr.sygix.tsuyu.diagnostics.DiagnosticsActivity
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.Home
import fr.sygix.tsuyu.host.Section
import fr.sygix.tsuyu.host.TsuyuBackStack
import fr.sygix.tsuyu.host.TsuyuHost
import fr.sygix.tsuyu.host.sectionEntries
import fr.sygix.tsuyu.ui.*
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.launch

class MainActivity : LocalizedActivity() {
    private lateinit var model: HomeViewModel
    private lateinit var host: TsuyuHost
    private val path by saved(NavBackStackSerializer(Destination.serializer()), key = "path") { NavBackStack<Destination>(Home) }
    private val focused by saved<MutableMap<String, String>>(key = "focused") { mutableMapOf() }
    private var observer: AutoCloseable? = null
    private val diagnostics = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == DiagnosticsActivity.START_RECOVERY) model.diagnosticsRecovery()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = TsuyuGraph.get(this)
        model = tsuyuViewModel {
            it.distribution.homeCreated()
            HomeViewModel(it.coordinator, it.compatibility, it.persistenceController.state, it.distribution.notice,
                it.distribution.updateBlocked, it.persistenceController::startRoute, it.persistenceController::recovered, it.distribution.offersUpdates, it.manualService)
        }
        host = TsuyuHost(this, TsuyuBackStack(path, focused, model::leave)) { host ->
            entry<Home> { HomeBridge(host, model, ::refresh) }
            sectionEntries(host)
        }
        performEvents(model.events, ::perform)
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
            model.focusStart()
        }
    }
    private fun perform(event: HomeEvent) {
        when (event) {
            is HomeEvent.Open -> {
                host.stack.focused(Home, FocusKey(event.from))
                host.open(event.destination)
            }
            HomeEvent.Diagnostics -> diagnostics.launch(Intent(this, DiagnosticsActivity::class.java))
            is HomeEvent.Settings -> host.openSettings(event.developer, model::settingsFailed)
            HomeEvent.Close -> finish()
        }
    }
    override fun onStart() {
        super.onStart()
        try { observer = TsuyuGraph.get(this).settings.observe { model.resume() } }
        catch (unavailable: Exception) { model.settingsFailed() }
    }
    private fun resolveCaller(): String? {
        if (android.os.Build.VERSION.SDK_INT < 34) return null
        val name = launchedFromPackage?.takeIf { it != packageName } ?: return null
        return try { packageManager.getApplicationInfo(name, 0).loadLabel(packageManager).toString() }
        catch (missing: android.content.pm.PackageManager.NameNotFoundException) { null }
    }
    override fun onResume() { super.onResume(); model.caller(resolveCaller()); refresh() }
    private fun refresh() {
        model.resume()
        lifecycleScope.launch { TsuyuGraph.get(this@MainActivity).persistenceController.refresh() }
    }
    override fun onStop() {
        TsuyuGraph.get(this).distribution.homeStopped()
        try { observer?.close() } catch (failure: Exception) { model.settingsFailed() }
        observer = null
        super.onStop()
    }
    companion object { const val SHOW_START = "fr.sygix.tsuyu.SHOW_START" }
}
