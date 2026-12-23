/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.clients

import android.util.Log
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsObserver
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.start.tryCall
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ClientFeed(
    private val clients: MutableStateFlow<ClientsState>,
    private val servers: StateFlow<ITsuyuServer?>,
    private val changes: Flow<Unit>,
    private val read: (ITsuyuServer) -> List<ClientGroup>,
    private val io: BoundedIo,
) {
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val mutableRefreshing = MutableStateFlow(false)
    val state = clients.asStateFlow()
    val refreshing = mutableRefreshing.asStateFlow()
    private var kept = false

    fun refresh() {
        mutableRefreshing.value = true
        requests.trySend(Unit)
    }

    fun changed() {
        markOutdated()
        requests.trySend(Unit)
    }

    private fun markOutdated() = clients.update { (it as? ClientsState.Ready)?.copy(outdated = true) ?: it }

    fun keep() { kept = true }

    suspend fun watch() {
        var required = !kept
        kept = false
        servers.collectLatest { service ->
            if (service == null) {
                mutableRefreshing.value = false
                clients.value = ClientsState.Stopped
            } else {
                val known = (clients.value as? ClientsState.Ready)?.takeIf { it.server == service.asBinder() }
                if (known == null) clients.value = ClientsState.Loading
                if (required || known == null) requests.trySend(Unit)
                required = false
                serve(service)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun serve(service: ITsuyuServer): Unit = coroutineScope {
        val watch = DiagnosticsWatch(service, object : ITsuyuDiagnosticsObserver.Stub() {
            override fun changed() { requests.trySend(Unit) }
        })
        val listening = launch(start = CoroutineStart.UNDISPATCHED) { changes.collect { requests.trySend(Unit) } }
        val renewing = launch(start = CoroutineStart.UNDISPATCHED) {
            clients.collect { if (it is ClientsState.Ready && it.outdated) requests.trySend(Unit) }
        }
        var reading = false
        try {
            var watching = register(watch)
            if (!watching) clients.value = ClientsState.Unavailable
            for (request in requests) {
                reading = true
                if (!watching) watching = register(watch)
                val groups = if (watching) bounded(SNAPSHOT_TIMEOUT, "Client snapshot unavailable") { read(service) } else null
                reading = false
                when {
                    !service.asBinder().isBinderAlive -> clients.value = ClientsState.Stopped
                    groups != null -> clients.value = ClientsState.Ready(groups, service.asBinder())
                    requests.isEmpty -> clients.value = ClientsState.Unavailable
                }
                if (requests.isEmpty) mutableRefreshing.value = false
            }
        } finally {
            listening.cancel()
            renewing.cancel()
            if (reading || !requests.isEmpty) markOutdated()
            mutableRefreshing.value = false
            watch.close()
            withContext(NonCancellable) {
                if (service.asBinder().isBinderAlive) bounded(WATCH_TIMEOUT, "Client watch could not be removed") { watch.unregister() }
            }
        }
    }

    private suspend fun register(watch: DiagnosticsWatch): Boolean =
        bounded(WATCH_TIMEOUT, "Client watch unavailable") { watch.register() } != null

    private suspend fun <T> bounded(timeout: Long, error: String, block: () -> T): T? =
        io.tryCall(timeout, block = block).onFailure { Log.w("Tsuyu", error, it) }.getOrNull()

    private companion object {
        const val WATCH_TIMEOUT = 2_000L
        const val SNAPSHOT_TIMEOUT = 8_000L
    }
}
