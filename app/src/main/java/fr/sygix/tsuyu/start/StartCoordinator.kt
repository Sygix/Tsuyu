/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.start

import fr.sygix.tsuyu.attempt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.sync.withLock

class StartCoordinator(private val settings: SystemSettings, private val server: ServerAccess, private val launcher: ServerLauncher, private val io: BoundedIo, private val report: (Exception) -> Unit = {}) {
    private val mutex = Mutex()
    private val starting = MutableStateFlow(false)
    private val mutable = MutableStateFlow(StartState())
    val state = mutable.asStateFlow()
    @Volatile private var startJob: Job? = null
    fun cancel() { startJob?.cancel() }
    suspend fun cancelAndJoin() {
        startJob?.cancelAndJoin()
        mutex.withLock { }
    }
    suspend fun refresh(clearStartFailure: Boolean = false) {
        mutex.withLock {
            attempt { inspect(clearStartFailure) }.onFailure { failure ->
                report(failure as Exception)
                val cause = if (failure is TimeoutCancellationException) Failure.TIMEOUT else (failure as? StartException)?.failure ?: Failure.SETTINGS
                mutable.value = mutable.value.copy(phase = Phase.ERROR, failure = cause)
            }
        }
    }
    private suspend fun inspect(clearStartFailure: Boolean = false): Boolean {
        val result = io.call(5000) { settings.read() }
        val alive = withTimeout(5000) { server.alive() }
        val previous = mutable.value
        if (!clearStartFailure && !alive && previous.phase == Phase.ERROR && previous.failure != Failure.SETTINGS && previous.developer == result.first && previous.debugging == result.second) return false
        mutable.value = StartState(if (alive) Phase.RUNNING else if (result.second != Debugging.ENABLED) Phase.SETUP else Phase.STOPPED, result.first, result.second)
        return alive
    }
    suspend fun start() {
        tryStart()
    }
    suspend fun startOrJoin() {
        if (!tryStart()) starting.first { !it }
    }
    private suspend fun tryStart(): Boolean {
        if (!starting.compareAndSet(false, true)) return false
        try {
            mutex.withLock {
                supervisorScope {
                    val work = async(start = CoroutineStart.LAZY) { performStart() }
                    startJob = work
                    try { work.await() }
                    catch (cancelled: CancellationException) { currentCoroutineContext().ensureActive() }
                    finally { startJob = null }
                }
            }
            return true
        } finally { starting.value = false }
    }
    private suspend fun performStart() {
        val active = AtomicBoolean(true)
        val owner = currentCoroutineContext().job
        try {
            if (inspect() || mutable.value.debugging != Debugging.ENABLED) return
            mutable.value = mutable.value.copy(phase = Phase.CONNECTING, failure = null)
            launcher.launch { phase -> if (active.get() && owner.isActive) mutable.value = mutable.value.copy(phase = phase, failure = null) }
            check(withTimeout(5000) { server.alive() }) { "Server handshake missing" }
            mutable.value = mutable.value.copy(phase = Phase.RUNNING)
        } catch (timeout: TimeoutCancellationException) {
            active.set(false)
            report(timeout)
            mutable.value = mutable.value.copy(phase = Phase.ERROR, failure = if (mutable.value.phase == Phase.LAUNCHING) Failure.LAUNCH else Failure.TIMEOUT)
        } catch (cancelled: CancellationException) {
            active.set(false)
            mutable.value = mutable.value.copy(phase = Phase.STOPPED, failure = null)
            throw cancelled
        } catch (failure: Exception) {
            active.set(false)
            report(failure)
            mutable.value = mutable.value.copy(phase = Phase.ERROR, failure = (failure as? StartException)?.failure ?: Failure.LAUNCH)
        } finally { active.set(false) }
    }
    fun died() { if (mutable.value.phase == Phase.RUNNING) mutable.value = mutable.value.copy(phase = Phase.STOPPED) }
    fun settingsFailed() { mutable.value = mutable.value.copy(phase = Phase.ERROR, failure = Failure.SETTINGS) }
}
