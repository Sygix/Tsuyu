/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.persistence

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

enum class ManualPause { UNKNOWN, INACTIVE, ACTIVE }

class ActivationPolicy(
    private val store: PersistenceStorage,
    private val report: (Exception) -> Unit = {},
) {
    private val gate = Mutex()
    private val active = mutableSetOf<Job>()
    private val mutable = MutableStateFlow(ManualPause.UNKNOWN)
    val state = mutable.asStateFlow()

    suspend fun refresh(): StoredPersistence? = try {
        withTimeout(5_000) { gate.withLock { read() } }
    } catch (timeout: TimeoutCancellationException) {
        report(timeout)
        null
    }

    suspend fun pause(beforeSave: suspend () -> Unit = {}, onSaved: () -> Unit = {}) {
        val interrupted = withTimeout(35_000) {
            gate.withLock {
                try {
                    beforeSave()
                    withTimeout(5_000) { store.pause() }
                    mutable.value = ManualPause.ACTIVE
                    onSaved()
                } catch (failure: Exception) {
                    mutable.value = ManualPause.UNKNOWN
                    throw failure
                }
                synchronized(active) { active.toList() }.also { jobs -> jobs.forEach { it.cancel() } }
            }
        }
        withTimeout(5_000) { interrupted.forEach { it.join() } }
    }

    suspend fun resume(ready: () -> Boolean): StoredPersistence? = withTimeout(5_000) {
        gate.withLock {
            try {
                if (!store.resume(ready)) return@withLock null
                store.read().also(::publish)
            } catch (failure: Exception) {
                mutable.value = ManualPause.UNKNOWN
                throw failure
            }
        }
    }

    suspend fun <T : Any> activate(generation: Long? = null, block: suspend () -> T): T? = supervisorScope {
        val work = async(start = CoroutineStart.LAZY) { block() }
        work.invokeOnCompletion { synchronized(active) { active -= work } }
        val admitted = try {
            withTimeout(5_000) {
                gate.withLock {
                    val saved = read() ?: return@withLock false
                    if (saved.paused || generation != null && (!saved.enabled || saved.generation != generation)) return@withLock false
                    synchronized(active) { active += work }
                    true
                }
            }
        } catch (timeout: TimeoutCancellationException) {
            report(timeout)
            false
        }
        if (!admitted) {
            work.cancel()
            return@supervisorScope null
        }
        try {
            work.await()
        } catch (cancelled: CancellationException) {
            if (!work.isCancelled || cancelled is TimeoutCancellationException) throw cancelled
            currentCoroutineContext().ensureActive()
            null
        }
    }

    suspend fun commitIfEnabled(commit: suspend () -> Boolean): Boolean = gate.withLock {
        val saved = read() ?: return@withLock false
        saved.enabled && !saved.paused && commit()
    }

    suspend fun scheduleIfEnabled(schedule: (Long) -> Unit) = withTimeout(5_000) {
        gate.withLock {
            val saved = read() ?: return@withLock
            if (saved.enabled && !saved.paused) schedule(saved.generation)
        }
    }

    suspend fun disable() = withTimeout(5_000) { gate.withLock { store.disable() } }

    private suspend fun read(): StoredPersistence? = try {
        withTimeout(5_000) { store.read() }.also(::publish)
    } catch (timeout: TimeoutCancellationException) {
        unreadable(timeout)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        unreadable(failure)
    }

    private fun publish(saved: StoredPersistence) {
        mutable.value = if (saved.paused) ManualPause.ACTIVE else ManualPause.INACTIVE
    }

    private fun unreadable(failure: Exception): StoredPersistence? {
        mutable.value = ManualPause.UNKNOWN
        report(failure)
        return null
    }
}
