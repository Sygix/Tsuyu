/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.start.tryCall
import fr.sygix.tsuyu.ui.FocusPolicy
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AccessRow(
    val uid: Int,
    val apps: List<AccessApp>,
    val cleanupPending: Boolean = false,
    val refused: Boolean = false,
    val duration: ConsentChoice = ConsentChoice.PERMANENT,
    val actionToken: String = "",
)

data class AccessUi(
    val loading: Boolean = true,
    val rows: List<AccessRow> = emptyList(),
    val error: Boolean = false,
    val finished: Boolean = false,
    val focus: Int? = null,
    val retryRevoke: AccessRow? = null,
    val deliveryFailures: List<AccessApp> = emptyList(),
    val resetFailed: Int? = null,
    val returnFocused: Boolean = false,
    val unverifiedConnections: List<String> = emptyList(),
) {
    val presentation by lazy(LazyThreadSafetyMode.NONE) { AccessPresentation.from(this) }
}

class AccessViewModel(
    private val context: Context,
    private val server: () -> ITsuyuServer?,
    private val io: BoundedIo,
    accessRevisions: Flow<Long> = emptyFlow(),
    serverUpdates: Flow<ITsuyuServer?> = emptyFlow(),
    private val fromDiagnostics: Boolean = false,
) : ViewModel() {
    private data class Snapshot(
        val rows: List<AccessRow>,
        val deliveryFailures: List<AccessApp>,
        val unverifiedConnections: List<String>,
    )

    private val mutable = MutableStateFlow(AccessUi())
    private var revocation: Job? = null
    private var shown = false
    private var reloading: Job? = null
    private var reloadPending = false
    val ui = mutable.asStateFlow()
    fun resumed() {
        val current = mutable.value
        if (shown && !current.loading && !current.error) reload()
        shown = true
    }
    fun focused(uid: Int?) {
        val current = mutable.value
        if (!current.loading && !current.error && (current.focus != uid || current.returnFocused != (uid == null))) {
            mutable.value = current.copy(focus = uid, returnFocused = uid == null)
        }
    }

    private fun reload() {
        val current = mutable.value
        if (current.finished) return
        if (current.loading) {
            reloadPending = true
            return
        }
        if (current.retryRevoke != null) return
        reloading?.cancel()
        reloading = viewModelScope.launch {
            bounded(LOOKUP_TIMEOUT_MS, "Access lookup failed") { load() }.onSuccess { snapshot ->
                if (!mutable.value.finished && !mutable.value.loading) {
                    applySnapshot(snapshot)
                }
            }.onFailure {
                if (!mutable.value.finished && !mutable.value.loading) mutable.value = mutable.value.copy(error = true)
            }
        }
    }

    fun back() {
        mutable.value = mutable.value.copy(finished = true)
    }

    init {
        viewModelScope.launch { accessRevisions.drop(1).collect { reload() } }
        viewModelScope.launch { serverUpdates.drop(1).collect { reload() } }
        refresh()
    }

    fun refresh() {
        mutable.value.retryRevoke?.let { revoke(it); return }
        reloading?.cancel()
        reloading = viewModelScope.launch {
            mutable.value = mutable.value.copy(loading = true, error = false, resetFailed = null)
            bounded(LOOKUP_TIMEOUT_MS, "Access lookup failed") { load() }.onSuccess { snapshot ->
                if (!mutable.value.finished) applySnapshot(snapshot)
            }.onFailure {
                if (!mutable.value.finished) mutable.value = mutable.value.copy(loading = false, error = true)
            }
            reloadIfPending()
        }
    }

    private fun applySnapshot(snapshot: Snapshot) {
        val current = mutable.value
        mutable.value = withRows(current, snapshot.rows).copy(
            loading = false, error = false, deliveryFailures = snapshot.deliveryFailures,
            unverifiedConnections = snapshot.unverifiedConnections,
        )
    }

    private fun withRows(current: AccessUi, rows: List<AccessRow>): AccessUi {
        val previous = current.rows.map { it.uid }
        val uids = rows.map { it.uid }
        val focus = if (current.returnFocused) null else FocusPolicy.neighbour(current.focus, previous, uids) { known ->
            if (known) null else uids.firstOrNull()
        }
        return current.copy(
            rows = rows,
            focus = focus,
            returnFocused = current.returnFocused || current.focus != null && focus == null,
        )
    }

    private fun reloadIfPending() {
        if (reloadPending) {
            reloadPending = false
            reload()
        }
    }

    private fun load(): Snapshot {
        val service = server() ?: error("Start Tsuyu first")
        val bundle = if (fromDiagnostics) service.accessForDiagnosticsRecovery else service.access
        val uids = bundle.getIntArray("uids") ?: intArrayOf()
        val pending = bundle.getIntArray("cleanupPending") ?: intArrayOf()
        val refused = bundle.getIntArray("refused") ?: intArrayOf()
        val rows = uids.map { uid ->
            val names = requireNotNull(bundle.getStringArrayList(uid.toString()))
            AccessRow(
                uid, names.map(context.packageManager::accessApp), uid in pending, uid in refused && uid !in pending,
                ConsentChoice.fromWire(bundle.getInt("choice-$uid", ConsentChoice.PERMANENT.wire)),
                bundle.getString("action-$uid").orEmpty(),
            )
        }.sortedWith(compareBy<AccessRow> { it.refused }.thenBy { row -> row.apps.joinToString { it.name }.lowercase() })
        return Snapshot(
            rows, bundle.getStringArrayList("deliveryFailures").orEmpty().map(context.packageManager::accessApp),
            bundle.getStringArrayList("unverifiedConnections").orEmpty().map {
                context.packageManager.getApplicationLabelForAccess(it)
            },
        )
    }

    private fun PackageManager.getApplicationLabelForAccess(name: String): String = try {
        getApplicationLabel(getApplicationInfo(name, 0)).toString()
    } catch (missing: PackageManager.NameNotFoundException) {
        name
    }

    fun revoke(row: AccessRow) {
        if (revocation?.isActive == true) return
        reloading?.cancel()
        revocation = viewModelScope.launch {
            mutable.value = mutable.value.copy(loading = true, error = false, retryRevoke = row, resetFailed = null)
            bounded(REVOKE_TIMEOUT_MS, "Revocation incomplete") {
                requireNotNull(server()).applyAccessAction(row.uid, row.actionToken, false)
            }.onSuccess { revoked ->
                val current = mutable.value.copy(loading = false, error = false, retryRevoke = null)
                if (revoked) {
                    mutable.value = withRows(current, current.rows.filterNot { it.uid == row.uid })
                    reloadIfPending()
                } else {
                    mutable.value = current
                    reload()
                }
            }.onFailure { mutable.value = mutable.value.copy(loading = false, error = true) }
        }
    }

    fun reset(row: AccessRow) {
        if (revocation?.isActive == true) return
        reloading?.cancel()
        revocation = viewModelScope.launch {
            mutable.value = mutable.value.copy(loading = true, error = false, resetFailed = null)
            bounded(RESET_TIMEOUT_MS, "Refusal reset failed") {
                requireNotNull(server()).applyAccessAction(row.uid, row.actionToken, true)
            }.onSuccess { reset ->
                if (!reset) {
                    mutable.value = mutable.value.copy(loading = false)
                    revocation = null
                    refresh()
                    return@onSuccess
                }
                val rows = mutable.value.rows.filterNot { it.uid == row.uid }
                mutable.value = withRows(mutable.value, rows).copy(loading = false)
                reloadIfPending()
            }.onFailure { mutable.value = mutable.value.copy(loading = false, resetFailed = row.uid, focus = row.uid) }
        }
    }

    private suspend fun <T> bounded(timeout: Long, failureMessage: String, block: () -> T): Result<T> =
        io.tryCall(timeout, block = block).onFailure { Log.e("Tsuyu", failureMessage, it) }

    companion object {
        private const val RESET_TIMEOUT_MS = 10_000L
        private const val LOOKUP_TIMEOUT_MS = 10_000L
        private const val REVOKE_TIMEOUT_MS = 60_000L
    }
}
