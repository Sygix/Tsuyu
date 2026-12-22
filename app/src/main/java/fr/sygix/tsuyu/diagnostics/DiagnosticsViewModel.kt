/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.diagnostics

import android.content.pm.PackageManager
import android.util.Log
import androidx.lifecycle.ViewModel
import fr.sygix.tsuyu.ipc.ClientDiagnostic
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsObserver
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.start.attempt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

internal enum class DiagnosticsStatus { LOADING, READY, STOPPED, UNAVAILABLE }

internal enum class DiagnosticsEvent { START_RECOVERY, ACCESS, CLOSE }

internal data class DiagnosticApp(val evidence: ClientDiagnostic, val label: String) {
    val id get() = evidence.installation
}

internal data class DiagnosticsUi(
    val status: DiagnosticsStatus = DiagnosticsStatus.LOADING,
    val apps: List<DiagnosticApp> = emptyList(),
    val selected: DiagnosticApp? = null,
    val focus: String? = null,
    val refreshing: Boolean = false,
) {
    companion object {
        const val REFRESH = "diagnostics-refresh"
        const val BACK = "diagnostics-back"
        const val RECOVERY = "diagnostics-recovery"
    }
}

internal class DiagnosticsViewModel(
    private val servers: StateFlow<ITsuyuServer?>,
    private val label: (String) -> String,
    private val io: BoundedIo,
) : ViewModel() {
    private val mutable = MutableStateFlow(DiagnosticsUi())
    val ui = mutable.asStateFlow()
    private val outgoing = Channel<DiagnosticsEvent>(Channel.BUFFERED)
    val events = outgoing.receiveAsFlow()
    private var selected: String? = null
    private var listFocus: String? = null
    private var detailFocus: String? = null
    private var previousOrder: List<String> = emptyList()
    private var refreshRequests: Channel<Unit>? = null

    fun act(action: DiagnosticAction, id: String = "") {
        when (action) {
            DiagnosticAction.OPEN -> open(id)
            DiagnosticAction.REFRESH -> refresh()
            DiagnosticAction.BACK -> if (!back()) outgoing.trySend(DiagnosticsEvent.CLOSE)
            DiagnosticAction.START -> outgoing.trySend(DiagnosticsEvent.START_RECOVERY)
            DiagnosticAction.ACCESS -> outgoing.trySend(DiagnosticsEvent.ACCESS)
        }
    }

    suspend fun observe() {
        servers.collectLatest { service ->
            mutable.value = DiagnosticsUi(if (service == null) DiagnosticsStatus.STOPPED else DiagnosticsStatus.LOADING)
            if (service != null) observe(service)
        }
    }

    private suspend fun observe(service: ITsuyuServer): Unit = coroutineScope {
        val requests = Channel<Unit>(Channel.CONFLATED)
        val revisions = MutableStateFlow(0L)
        var publishedRevision = -1L
        val observer = object : ITsuyuDiagnosticsObserver.Stub() {
            override fun changed() = synchronized(revisions) { revisions.value += 1 }
        }
        val watch = DiagnosticsWatch(service, observer)
        val invalidations = launch(start = CoroutineStart.UNDISPATCHED) {
            revisions.drop(1).collect { revision ->
                if (publishedRevision < revision) {
                    mutable.value = DiagnosticsUi()
                    requests.trySend(Unit)
                }
            }
        }
        refreshRequests = requests
        requests.trySend(Unit)
        var watching = false
        try {
            for (request in requests) {
                if (!watching) watching = bounded(WATCH_TIMEOUT, "Diagnostics watch unavailable") {
                    watch.register()
                    true
                } ?: false
                val revision = revisions.value
                val apps = if (watching) bounded(SNAPSHOT_TIMEOUT, "Diagnostics snapshot unavailable") { load(service) } else null
                val binder = service.asBinder()
                synchronized(revisions) {
                    if (revisions.value == revision && servers.value?.asBinder() == binder) {
                        publishedRevision = revision
                        if (!binder.isBinderAlive) mutable.value = DiagnosticsUi(DiagnosticsStatus.STOPPED)
                        else if (apps == null) mutable.value = DiagnosticsUi(DiagnosticsStatus.UNAVAILABLE)
                        else show(apps)
                    }
                }
            }
        } finally {
            watch.close()
            invalidations.cancel()
            refreshRequests = null
            requests.close()
            mutable.value = DiagnosticsUi()
            withContext(NonCancellable) {
                if (service.asBinder().isBinderAlive) bounded(WATCH_TIMEOUT, "Diagnostics watch could not be removed") {
                    watch.unregister()
                }
            }
        }
    }

    private fun load(service: ITsuyuServer): List<DiagnosticApp> {
        val snapshot = service.clientDiagnostics
        val apps = mutableListOf<DiagnosticApp>()
        var expected: Int? = null
        do {
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            val page = snapshot.getPage(apps.size)
            val total = page.getInt("total", -1)
            val count = page.size() - 1
            check(total >= apps.size && (expected == null || total == expected))
            check(count <= total - apps.size && (count > 0 || total == apps.size))
            expected = total
            repeat(count) { index ->
                val evidence = ClientDiagnostic.from(requireNotNull(page.getBundle(index.toString())))
                val display = try { label(evidence.packageName) }
                catch (missing: PackageManager.NameNotFoundException) { evidence.packageName }
                apps += DiagnosticApp(evidence, display.ifBlank { evidence.packageName })
            }
        } while (apps.size < expected)
        return apps.sortedWith(compareBy<DiagnosticApp> { it.label.lowercase() }.thenBy { it.evidence.packageName })
    }

    fun refresh() {
        if (refreshRequests?.trySend(Unit)?.isSuccess != true) return
        mutable.value = mutable.value.copy(refreshing = true)
    }

    fun focused(id: String) {
        val current = mutable.value
        if (current.status != DiagnosticsStatus.READY) return
        if (current.selected == null) listFocus = id else detailFocus = id
    }

    fun open(id: String) {
        if (mutable.value.apps.none { it.id == id }) return
        selected = id
        listFocus = id
        detailFocus = null
        show(mutable.value.apps)
    }

    fun back(): Boolean {
        val status = mutable.value.status
        if (selected == null || status == DiagnosticsStatus.STOPPED || status == DiagnosticsStatus.UNAVAILABLE) return false
        selected = null
        detailFocus = null
        if (status == DiagnosticsStatus.READY) show(mutable.value.apps)
        return true
    }

    private fun show(apps: List<DiagnosticApp>) {
        val order = apps.map { it.id }
        val detail = apps.firstOrNull { it.id == selected }
        if (detail == null) {
            selected = null
            detailFocus = null
        }
        val focus = if (detail != null) {
            if (detail.evidence.consent == DiagnosticConsent.REFUSED &&
                detailFocus != DiagnosticsUi.BACK
            ) DiagnosticsUi.RECOVERY else DiagnosticsUi.BACK
        } else restore(listFocus, previousOrder, order)
        previousOrder = order
        mutable.value = DiagnosticsUi(DiagnosticsStatus.READY, apps, detail, focus)
    }

    private suspend fun <T> bounded(timeout: Long, error: String, block: () -> T): T? =
        io.attempt(timeout, block = block).onFailure { Log.w("Tsuyu", error, it) }.getOrNull()

    companion object {
        private const val WATCH_TIMEOUT = 2_000L
        private const val SNAPSHOT_TIMEOUT = 8_000L

        fun restore(focus: String?, old: List<String>, current: List<String>): String {
            if (focus in current || focus == DiagnosticsUi.REFRESH || focus == DiagnosticsUi.BACK) return requireNotNull(focus)
            val index = old.indexOf(focus)
            return if (index < 0) current.firstOrNull() ?: DiagnosticsUi.REFRESH
            else old.drop(index + 1).firstOrNull { it in current }
                ?: old.take(index).lastOrNull { it in current }
                ?: DiagnosticsUi.REFRESH
        }
    }
}

internal class DiagnosticsWatch(
    private val service: ITsuyuServer,
    private val observer: ITsuyuDiagnosticsObserver,
) {
    private val closed = AtomicBoolean()

    fun register() {
        if (closed.get()) return
        try { service.watchClientDiagnostics(observer, true) }
        finally {
            if (closed.get()) {
                try { unregister() }
                catch (failure: Exception) { Log.w("Tsuyu", "Late diagnostics watch cleanup failed", failure) }
            }
        }
    }

    fun close() { closed.set(true) }

    fun unregister() { service.watchClientDiagnostics(observer, false) }
}
