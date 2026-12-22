/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.os.IBinder
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

internal class ManagerLink(
    @Volatile private var generation: String,
    private val deadline: Deadline,
    private val ready: AtomicBoolean,
    private val send: (generation: String, observationFailed: Boolean) -> IBinder,
    private val reconcile: () -> Boolean,
    private val observationFailed: () -> Boolean,
    private val reloadAccess: () -> Unit,
    private val reportFailure: () -> Unit,
    private val changed: () -> Unit,
    private val schedule: (delayMs: Long, task: () -> Unit) -> Unit,
    private val exit: (Int) -> Unit,
) {
    private var manager: IBinder? = null
    private val managerDied = IBinder.DeathRecipient {
        ready.set(false)
        schedule(250) { reconnect(0) }
    }

    @Synchronized fun publish(nextGeneration: String) {
        val failedBefore = observationFailed()
        val client = deadline.call(Deadline.Use.LIFECYCLE) { send(nextGeneration, failedBefore) }
        deadline.call(Deadline.Use.LIFECYCLE, cancelOnTimeout = false, block = reconcile)
        generation = nextGeneration
        reloadAccess()
        manager?.let(::unlink)
        client.linkToDeath(managerDied, 0)
        manager = client
        ready.set(true)
        if (!failedBefore && observationFailed()) reportFailure()
        changed()
    }

    private fun unlink(previous: IBinder) {
        try { previous.unlinkToDeath(managerDied, 0) }
        catch (missing: NoSuchElementException) { Log.w("TsuyuServer", "Manager death link already gone", missing) }
    }

    private fun reconnect(attempt: Int) {
        try {
            deadline.call(Deadline.Use.LIFECYCLE, cancelOnTimeout = false, block = reconcile)
            publish(generation)
        } catch (failure: Throwable) {
            Log.e("TsuyuServer", "Manager lifecycle reconciliation failed", failure)
            if (attempt < 2) schedule(500) { reconnect(attempt + 1) } else exit(1)
        }
    }
}
