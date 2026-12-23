/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.distribution

import android.app.Application
import android.content.Context
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.update.AndroidUpdateFiles
import fr.sygix.tsuyu.update.AndroidUpdateHost
import fr.sygix.tsuyu.update.ForegroundTracker
import fr.sygix.tsuyu.update.GitHubReleases
import fr.sygix.tsuyu.update.ReleaseSource
import fr.sygix.tsuyu.update.UpdateController
import fr.sygix.tsuyu.update.UpdateStore
import fr.sygix.tsuyu.update.UpdatesPresenter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

class StandaloneDistribution(
    context: Context,
    private val graph: TsuyuGraph,
    releases: (String) -> ReleaseSource = { GitHubReleases(it) },
) : Distribution {
    private val tracker = ForegroundTracker().also { (context.applicationContext as Application).registerActivityLifecycleCallbacks(it) }
    private val storage = UpdateStore(context)
    val host = AndroidUpdateHost(context, graph.coordinator, graph.activation, { graph.broker.server.value }, graph.broker::authenticateServer, tracker, storage, io = graph.io, commitIo = graph.updateCommitIo)
    private val agent = "Tsuyu/${host.installedVersion}"
    val updates = UpdateController(storage, releases(agent), AndroidUpdateFiles(context, agent), host, io = graph.updateIo)
    override val notice = updates.notice
    override val updateSummary = updates.state.map(UpdatesPresenter::summary)
    override val updateStatus = updates.state.map {
        when {
            it.blocked -> UpdateStatus.BLOCKED
            it.offer != null -> UpdateStatus.AVAILABLE
            it.checkedAt == null -> UpdateStatus.UNCHECKED
            else -> UpdateStatus.CURRENT
        }
    }
    init {
        graph.scope.launch {
            graph.broker.server.filterNotNull().collect { updates.serviceConnected() }
        }
    }
    override fun homeCreated() {
        graph.scope.launch {
            updates.load()
            if (!updates.state.value.auto) updates.check(false)
        }
    }
    override fun homeStopped() { graph.scope.launch { updates.consumeNotice() } }
    override suspend fun settleUpdateBeforePause(target: ITsuyuServer) = host.settleUpdateBeforePause(target)
}

internal fun createDistribution(context: Context, graph: TsuyuGraph): Distribution = StandaloneDistribution(context, graph)

internal fun onApplicationStart(application: Application) = Unit

val TsuyuGraph.updates: UpdateController get() = (distribution as StandaloneDistribution).updates
val TsuyuGraph.updateHost: AndroidUpdateHost get() = (distribution as StandaloneDistribution).host
