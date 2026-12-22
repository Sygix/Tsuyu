/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.persistence

import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.ipc.PersistenceWire
import fr.sygix.tsuyu.ipc.Preparation
import fr.sygix.tsuyu.start.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import android.util.Log

enum class StartRoute { START, DISCLOSURE, ERROR }
data class PersistenceUi(
    val enabled: Boolean = false,
    val uid: Preparation = Preparation.UNKNOWN,
    val pkg: Preparation = Preparation.UNKNOWN,
    val expiry: Long? = null,
    val outcome: RestartOutcome = RestartOutcome.NONE,
    val loading: Boolean = true,
    val error: Boolean = false,
    val setup: Boolean = false,
    val enabledKnown: Boolean = false,
    val settingsError: Boolean = false,
    val keyRefresh: KeyRefreshOutcome = KeyRefreshOutcome.NONE,
    val renewing: Boolean = false,
) {
    val ready get() = uid == Preparation.READY && pkg == Preparation.READY
    val unsupported get() = uid == Preparation.UNSUPPORTED && pkg == Preparation.UNSUPPORTED
}
class PersistenceController(
    private val store: PersistenceStorage,
    private val coordinator: StartCoordinator,
    private val server: () -> ITsuyuServer?,
    private val io: BoundedIo,
    private val scheduleKeyRefresh: suspend () -> Unit = {},
    private val currentEvent: (String) -> Boolean = { true },
    private val renewKey: suspend (awaiting: () -> Unit) -> Unit = {},
    private val cancelKeyRefresh: () -> Unit = {},
    private val activation: ActivationPolicy = ActivationPolicy(store),
) {
    private val mutable = MutableStateFlow(PersistenceUi())
    val state = mutable.asStateFlow()
    val pause = activation.state
    val startState get() = coordinator.state
    fun cancelStart() = coordinator.cancel()
    suspend fun retryAuthorization() {
        coordinator.cancelAndJoin()
        enable()
    }
    private val mutex = Mutex()
    private var inspected: StoredPersistence? = null
    suspend fun startRoute(): StartRoute = mutex.withLock {
        try {
            val saved = withTimeout(STORAGE_TIMEOUT_MS) { store.read() }
            mutable.value = mutable.value.copy(enabled = saved.enabled, enabledKnown = true)
            if (saved.enabled || saved.paused) StartRoute.START else StartRoute.DISCLOSURE
        } catch (cancelled: CancellationException) {
            if (cancelled !is TimeoutCancellationException) throw cancelled
            mutable.value = mutable.value.copy(loading = false, error = true, enabledKnown = false)
            StartRoute.ERROR
        } catch (failure: Exception) {
            Log.e("Tsuyu", "Persistence configuration unavailable", failure)
            mutable.value = mutable.value.copy(loading = false, error = true, enabledKnown = false)
            StartRoute.ERROR
        }
    }
    fun settingsFailed() {
        mutable.value = mutable.value.copy(loading = false, error = true, settingsError = true)
    }
    suspend fun refresh(showProgress: Boolean = false) = operation(showProgress) { inspect() }
    suspend fun storageChanged(saved: StoredPersistence) = operation(showProgress = false) { if (saved != inspected) inspect() }
    suspend fun recovered() = operation {
        withTimeout(STORAGE_TIMEOUT_MS) { store.recovered() }
        inspect()
    }
    suspend fun enable() = operation {
        if (activation.activate { coordinator.start() } == null) {
            inspect()
            return@operation
        }
        if (coordinator.state.value.phase != Phase.RUNNING) {
            mutable.value = mutable.value.copy(loading = false, error = true, setup = coordinator.state.value.debugging != Debugging.ENABLED)
            return@operation
        }
        val snapshot = PersistenceWire.fromBundle(io.call(PREPARE_TIMEOUT_MS) { requireNotNull(server()).preparePersistence() })
        if (snapshot.schedulable) {
            withTimeout(STORAGE_TIMEOUT_MS) {
                store.enable()
                store.recovered()
            }
            scheduleKeyRefresh()
        }
        update(snapshot)
        if (!snapshot.schedulable) mutable.value = mutable.value.copy(error = true)
    }
    suspend fun disableExpiry() = operation {
        val before = PersistenceWire.fromBundle(io.call(STATUS_TIMEOUT_MS) { requireNotNull(server()).persistence })
        update(before)
        if (before.expiry == 0L) return@operation
        val snapshot = PersistenceWire.fromBundle(io.call(EXPIRY_TIMEOUT_MS) { requireNotNull(server()).disableKeyExpiry() })
        update(snapshot)
        if (snapshot.expiry != 0L) error("Expiry change unverified; refresh before retry")
    }
    suspend fun disable() = operation {
        activation.disable()
        cancelKeyRefresh()
        inspect()
    }
    suspend fun renewAuthorization() = operation {
        var prompted = false
        val outcome = try {
            renewKey { prompted = true; mutable.value = mutable.value.copy(renewing = true) }
            KeyRefreshOutcome.CURRENT
        } catch (expired: TimeoutCancellationException) {
            Log.e("Tsuyu", "Authorization renewal timed out", expired)
            if (prompted) KeyRefreshOutcome.AUTHORIZATION_REQUIRED else KeyRefreshOutcome.FAILED
        } catch (failure: StartException) {
            Log.e("Tsuyu", "Authorization renewal failed", failure)
            if (failure.failure == Failure.AUTHENTICATION || failure.failure == Failure.TIMEOUT) KeyRefreshOutcome.AUTHORIZATION_REQUIRED
            else KeyRefreshOutcome.FAILED
        } finally { mutable.value = mutable.value.copy(renewing = false) }
        withTimeout(STORAGE_TIMEOUT_MS) { store.keyRefreshed(outcome) }
        inspect()
    }
    private suspend fun inspect() {
        inspected = null
        coordinator.refresh()
        val saved = checkNotNull(activation.refresh()) { "Persistence policy unreadable" }
        mutable.value = mutable.value.copy(
            enabled = saved.enabled, enabledKnown = true, outcome = outcome(saved), keyRefresh = saved.keyRefresh,
            setup = coordinator.state.value.debugging != Debugging.ENABLED,
        )
        val binder = server()
        if (binder == null) {
            mutable.value = mutable.value.copy(uid = Preparation.UNKNOWN, pkg = Preparation.UNKNOWN, expiry = null, loading = false, error = false, settingsError = false)
        } else {
            update(PersistenceWire.fromBundle(io.call(STATUS_TIMEOUT_MS) { binder.persistence }))
        }
        inspected = saved.takeIf { coordinator.state.value.phase != Phase.ERROR }
    }
    private suspend fun update(snapshot: PersistenceWire) {
        val saved = withTimeout(STORAGE_TIMEOUT_MS) { store.read() }
        mutable.value = PersistenceUi(
            enabled = saved.enabled,
            uid = snapshot.uid,
            pkg = snapshot.pkg,
            expiry = snapshot.expiry,
            outcome = outcome(saved),
            keyRefresh = saved.keyRefresh,
            loading = false,
            enabledKnown = true,
        )
    }
    private suspend fun outcome(saved: StoredPersistence): RestartOutcome =
        if (saved.record.event == PersistenceStore.MANUAL || io.call(5000) { currentEvent(saved.record.event) }) saved.record.outcome
        else RestartOutcome.NONE
    private suspend fun operation(showProgress: Boolean = true, block: suspend () -> Unit) = mutex.withLock {
        if (showProgress) mutable.value = mutable.value.copy(loading = true, error = false)
        try { block() }
        catch (timeout: TimeoutCancellationException) { failed("Persistence operation timed out", timeout) }
        catch (cancelled: CancellationException) {
            mutable.value = mutable.value.copy(loading = false, renewing = false)
            throw cancelled
        }
        catch (failure: Exception) { failed("Persistence operation failed", failure) }
    }
    private fun failed(message: String, failure: Exception) {
        Log.e("Tsuyu", message, failure)
        mutable.value = mutable.value.copy(
            loading = false, error = true, uid = Preparation.UNKNOWN, pkg = Preparation.UNKNOWN, expiry = null,
        )
    }
    companion object {
        private const val STORAGE_TIMEOUT_MS = 5_000L
        private const val STATUS_TIMEOUT_MS = 16_000L
        private const val PREPARE_TIMEOUT_MS = 45_000L
        private const val EXPIRY_TIMEOUT_MS = 25_000L
    }
}
