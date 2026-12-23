/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.start

import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.ipc.ManagerContract.SHELL_UID
import fr.sygix.tsuyu.persistence.ActivationPolicy
import fr.sygix.tsuyu.persistence.ManualPause
import android.os.DeadObjectException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

enum class ManualServiceStatus { IDLE, STOPPING, SAVE_FAILED, SHUTDOWN_UNVERIFIED, RESUME_FAILED }

class ManualService(
    private val coordinator: StartCoordinator,
    private val policy: ActivationPolicy,
    val server: StateFlow<ITsuyuServer?>,
    private val shutdown: ServerShutdown,
    private val scope: CoroutineScope,
    private val io: BoundedIo,
    private val onPause: () -> Unit,
    private val onResume: suspend () -> Unit,
    private val report: (Exception) -> Unit,
    private val settleUpdateBeforePause: suspend (ITsuyuServer) -> Unit = {},
) {
    private val actions = Mutex()
    private val mutable = MutableStateFlow(ManualServiceStatus.IDLE)
    val status = mutable.asStateFlow()
    val pause = policy.state

    fun stop(target: ITsuyuServer) {
        if (!actions.tryLock()) return
        mutable.value = ManualServiceStatus.STOPPING
        scope.launch {
            var saved = false
            var ready = false
            try {
                val binder = target.asBinder()
                if (server.value?.asBinder() != binder || !binder.isBinderAlive) {
                    coordinator.refresh()
                    mutable.value = ManualServiceStatus.IDLE
                    return@launch
                }
                ready = io.call(5_000) { target.uid == SHELL_UID && target.isReady }
                if (!ready) error("Server readiness unavailable")
                if (server.value?.asBinder() != binder || !binder.isBinderAlive) {
                    coordinator.refresh()
                    mutable.value = ManualServiceStatus.IDLE
                    return@launch
                }
                policy.pause(beforeSave = { settleUpdateBeforePause(target) }) { saved = true }
                try { onPause() } catch (failure: Exception) { report(failure) }
                withTimeout(5_000) { coordinator.cancelAndJoin() }
                shutdown.stop(target)
                coordinator.refresh(clearStartFailure = true)
                check(!binder.isBinderAlive && server.value?.asBinder()?.isBinderAlive != true &&
                    coordinator.state.value.phase in listOf(Phase.STOPPED, Phase.SETUP))
                mutable.value = ManualServiceStatus.IDLE
            } catch (gone: DeadObjectException) {
                report(gone)
                reconcile()
                mutable.value = if (saved) ManualServiceStatus.SHUTDOWN_UNVERIFIED else ManualServiceStatus.IDLE
            } catch (failure: Exception) {
                if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
                report(failure)
                val status = if (saved || !ready) ManualServiceStatus.SHUTDOWN_UNVERIFIED else ManualServiceStatus.SAVE_FAILED
                reconcile(clearStartFailure = status == ManualServiceStatus.SHUTDOWN_UNVERIFIED)
                mutable.value = status
            } finally { actions.unlock() }
        }
    }

    suspend fun start(): Boolean {
        if (!actions.tryLock()) return false
        return try { startLocked() } finally { actions.unlock() }
    }

    suspend fun restart(): Boolean {
        coordinator.cancelAndJoin()
        return actions.withLock { startLocked() }
    }

    private suspend fun startLocked(): Boolean {
        mutable.value = ManualServiceStatus.IDLE
        val saved = policy.refresh()
        coordinator.start()
        if (coordinator.state.value.phase != Phase.RUNNING) return false
        try {
            if (saved?.paused != false) {
                val target = server.value
                val binder = target?.asBinder()
                if (target == null || !io.call(5_000) { target.uid == SHELL_UID && target.isReady } ||
                    policy.resume { binder?.isBinderAlive == true && server.value?.asBinder() == binder } == null) {
                    coordinator.refresh(clearStartFailure = true)
                    return false
                }
            }
            onResume()
        } catch (gone: DeadObjectException) {
            report(gone)
            coordinator.refresh(clearStartFailure = true)
            return false
        } catch (failure: Exception) {
            if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
            report(failure)
            mutable.value = ManualServiceStatus.RESUME_FAILED
            policy.refresh()
            return false
        }
        return true
    }

    suspend fun refresh() {
        reconcile()
        when (mutable.value) {
            ManualServiceStatus.SHUTDOWN_UNVERIFIED -> if (server.value?.asBinder()?.isBinderAlive != true &&
                coordinator.state.value.phase in listOf(Phase.STOPPED, Phase.SETUP)) mutable.compareAndSet(ManualServiceStatus.SHUTDOWN_UNVERIFIED, ManualServiceStatus.IDLE)
            ManualServiceStatus.SAVE_FAILED -> if (pause.value != ManualPause.UNKNOWN) mutable.compareAndSet(ManualServiceStatus.SAVE_FAILED, ManualServiceStatus.IDLE)
            else -> Unit
        }
    }

    private suspend fun reconcile(clearStartFailure: Boolean = mutable.value == ManualServiceStatus.SHUTDOWN_UNVERIFIED) {
        policy.refresh()
        coordinator.refresh(clearStartFailure = clearStartFailure)
    }
}
