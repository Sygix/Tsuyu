/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import android.util.Log
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsObserver
import fr.sygix.tsuyu.ipc.ITsuyuServer
import java.util.concurrent.atomic.AtomicBoolean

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
