/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.content.Context
import android.graphics.Bitmap
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ipc.ConsentEnd
import fr.sygix.tsuyu.ipc.ConsentOutcome
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.start.BoundedIo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AccessApp(val name: String, val icon: Bitmap)
data class AccessRow(
    val uid: Int,
    val apps: List<AccessApp>,
    val cleanupPending: Boolean = false,
    val refused: Boolean = false,
    val duration: ConsentChoice = ConsentChoice.PERMANENT,
    val actionToken: String = "",
)

enum class RequestStep { INITIAL, DURATION, RETURNED }
enum class RequestFailure { UNAVAILABLE, EXPIRED, CONNECTION_UNAVAILABLE, OWNER_UNVERIFIED }

data class AccessUi(
    val loading: Boolean = true,
    val rows: List<AccessRow> = emptyList(),
    val error: Boolean = false,
    val finished: Boolean = false,
    val focus: Int? = null,
    val permission: Boolean = false,
    val retryRevoke: AccessRow? = null,
    val deliveryFailures: List<AccessApp> = emptyList(),
    val resetFailed: Int? = null,
    val step: RequestStep = RequestStep.INITIAL,
    val requestFailure: RequestFailure? = null,
    val returnFocused: Boolean = false,
    val unverifiedConnections: List<String> = emptyList(),
) {
    val presentation = AccessPresentation.from(this)
}

class AccessViewModel(
    private val context: Context,
    private val server: () -> ITsuyuServer?,
    private val token: String?,
    private val io: BoundedIo = BoundedIo(),
    ended: Flow<ConsentEnd> = emptyFlow(),
    accessRevisions: Flow<Long> = emptyFlow(),
    serverUpdates: Flow<ITsuyuServer?> = emptyFlow(),
    private val fromDiagnostics: Boolean = false,
) : ViewModel() {
    private data class Snapshot(
        val rows: List<AccessRow>,
        val deliveryFailures: List<AccessApp>,
        val unverifiedConnections: List<String>,
        val requestFailure: RequestFailure? = null,
    )

    private val mutable = MutableStateFlow(AccessUi(permission = token != null))
    private var revocation: Job? = null
    private var confirmation: Job? = null
    private var shown = false
    private var reloading: Job? = null
    private var reloadPending = false
    val ui = mutable.asStateFlow()
    fun resumed() {
        val current = mutable.value
        if (token == null && shown && !current.loading && !current.error) reload()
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

    fun chooseDuration() {
        val current = mutable.value
        if (token != null && !current.loading && !current.error && !current.finished && confirmation?.isActive != true) {
            mutable.value = current.copy(step = RequestStep.DURATION)
        }
    }

    fun back() {
        val current = mutable.value
        when {
            token == null || current.error -> mutable.value = current.copy(finished = true)
            current.step == RequestStep.DURATION -> mutable.value = current.copy(step = RequestStep.RETURNED)
            else -> confirm(ConsentChoice.DISMISS)
        }
    }

    init {
        viewModelScope.launch {
            ended.collect { if (it.token == token) failRequest(failureFor(it.outcome)) }
        }
        if (token == null) {
            viewModelScope.launch { accessRevisions.drop(1).collect { reload() } }
        }
        viewModelScope.launch {
            serverUpdates.drop(1).collect {
                if (token == null) reload() else failRequest(RequestFailure.UNAVAILABLE)
            }
        }
        refresh()
    }

    fun refresh() {
        mutable.value.retryRevoke?.let { revoke(it); return }
        reloading?.cancel()
        reloading = viewModelScope.launch {
            mutable.value = mutable.value.copy(loading = true, error = false, resetFailed = null)
            bounded(LOOKUP_TIMEOUT_MS, "Access lookup failed") { load() }.onSuccess { snapshot ->
                if (!mutable.value.finished && mutable.value.requestFailure == null) {
                    val failure = snapshot.requestFailure
                    if (failure != null) failRequest(failure) else applySnapshot(snapshot)
                }
            }.onFailure {
                if (token != null) failRequest(RequestFailure.UNAVAILABLE)
                else if (!mutable.value.finished) mutable.value = mutable.value.copy(loading = false, error = true)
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
        val focus = if (current.returnFocused) null else fallback(current.focus, rows.map { it.uid }, current.rows.map { it.uid })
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
        val bundle = when {
            token != null -> service.getRequest(token)
            fromDiagnostics -> service.accessForDiagnosticsRecovery
            else -> service.access
        }
        if (token != null && bundle.containsKey("outcome")) {
            return Snapshot(emptyList(), emptyList(), emptyList(), failureFor(ConsentOutcome.fromWire(bundle.getInt("outcome"))))
        }
        val uids = if (token == null) bundle.getIntArray("uids") ?: intArrayOf() else intArrayOf(bundle.getInt("uid"))
        val pending = bundle.getIntArray("cleanupPending") ?: intArrayOf()
        val refused = bundle.getIntArray("refused") ?: intArrayOf()
        val rows = uids.map { uid ->
            val key = if (token == null) uid.toString() else "packages"
            val names = requireNotNull(bundle.getStringArrayList(key))
            AccessRow(
                uid, names.map(::app), uid in pending, uid in refused && uid !in pending,
                ConsentChoice.fromWire(bundle.getInt("choice-$uid", ConsentChoice.PERMANENT.wire)),
                bundle.getString("action-$uid").orEmpty(),
            )
        }.sortedWith(compareBy<AccessRow> { it.refused }.thenBy { row -> row.apps.joinToString { it.name }.lowercase() })
        return Snapshot(
            rows, bundle.getStringArrayList("deliveryFailures").orEmpty().map(::app),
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

    private fun app(name: String): AccessApp {
        val manager = context.packageManager
        return try {
            val info = manager.getApplicationInfo(name, 0)
            AccessApp(info.loadLabel(manager).toString(), info.loadIcon(manager).toBitmap(64, 64))
        } catch (missing: PackageManager.NameNotFoundException) {
            AccessApp(name, manager.defaultActivityIcon.toBitmap(64, 64))
        }
    }

    fun confirm(choice: ConsentChoice) {
        if (confirmation?.isActive == true) return
        val current = mutable.value
        if (token == null || current.finished || current.error ||
            (choice.grantsAccess && current.step != RequestStep.DURATION)) return
        confirmation = viewModelScope.launch {
            bounded(CONFIRM_TIMEOUT_MS, "Confirmation failed") {
                ConsentOutcome.fromWire(requireNotNull(server()).chooseAccess(token, choice.wire))
            }.onSuccess { outcome ->
                if (outcome == ConsentOutcome.ACCEPTED || choice == ConsentChoice.DISMISS) {
                    mutable.value = mutable.value.copy(finished = true)
                } else {
                    failRequest(failureFor(outcome, choice))
                }
            }.onFailure { failRequest(RequestFailure.UNAVAILABLE) }
        }
    }

    private fun failureFor(outcome: ConsentOutcome, choice: ConsentChoice? = null): RequestFailure = when (outcome) {
        ConsentOutcome.EXPIRED -> RequestFailure.EXPIRED
        ConsentOutcome.OWNER_UNVERIFIED -> if (choice == ConsentChoice.CONNECTION) {
            RequestFailure.CONNECTION_UNAVAILABLE
        } else RequestFailure.OWNER_UNVERIFIED
        else -> RequestFailure.UNAVAILABLE
    }

    private fun failRequest(failure: RequestFailure) {
        val current = mutable.value
        if (!current.finished && (current.requestFailure == null ||
                current.requestFailure == RequestFailure.EXPIRED && failure == RequestFailure.OWNER_UNVERIFIED)) {
            mutable.value = current.copy(loading = false, error = true, requestFailure = failure)
        }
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

    private suspend fun <T> bounded(timeout: Long, failureMessage: String, block: () -> T): Result<T> = try {
        Result.success(io.call(timeout, block = block))
    } catch (expired: TimeoutCancellationException) {
        Log.e("Tsuyu", failureMessage, expired)
        Result.failure(expired)
    } catch (cancelled: CancellationException) { throw cancelled }
    catch (failure: Exception) {
        Log.e("Tsuyu", failureMessage, failure)
        Result.failure(failure)
    }

    companion object {
        private const val RESET_TIMEOUT_MS = 10_000L
        private const val LOOKUP_TIMEOUT_MS = 10_000L
        private const val CONFIRM_TIMEOUT_MS = 5_000L
        private const val REVOKE_TIMEOUT_MS = 60_000L
        fun fallback(wanted: Int?, uids: List<Int>, previous: List<Int> = emptyList()): Int? {
            if (wanted in uids) return wanted
            val index = previous.indexOf(wanted)
            if (index < 0) return uids.firstOrNull()
            return previous.drop(index + 1).firstOrNull { it in uids }
                ?: previous.take(index).lastOrNull { it in uids }
        }
    }
}
