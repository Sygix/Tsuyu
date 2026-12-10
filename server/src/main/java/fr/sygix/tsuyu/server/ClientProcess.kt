/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.system.ErrnoException
import android.system.OsConstants
import android.util.Log
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.Semaphore

internal interface ClientProcess : AutoCloseable {
    fun isAlive(): Boolean
}

internal class ProcClientProcess private constructor(private val stat: RandomAccessFile) : ClientProcess {
    private val buffer = ByteArray(4096)

    override fun isAlive(): Boolean = try {
        stat.seek(0)
        val count = stat.read(buffer)
        val state = if (count > 0) String(buffer, 0, count, Charsets.UTF_8)
            .substringAfterLast(") ", "").firstOrNull() else null
        state != null && state !in DEAD_STATES
    } catch (gone: IOException) {
        val errno = (gone.cause as? ErrnoException)?.errno
        if (errno != OsConstants.ESRCH && errno != OsConstants.ENOENT) {
            Log.w("TsuyuServer", "Client process liveness could not be verified", gone)
        }
        false
    }

    override fun close() {
        try { stat.close() } finally { capacity.release() }
    }

    companion object {
        private val DEAD_STATES = setOf('Z', 'X', 'x')
        private val capacity = Semaphore(256)

        fun open(uid: Int, pid: Int): ClientProcess? {
            if (pid <= 0 || !capacity.tryAcquire()) return null
            var file: RandomAccessFile? = null
            var retained = false
            try {
                file = RandomAccessFile("/proc/$pid/stat", "r")
                val process = ProcClientProcess(file)
                val owner = File("/proc/$pid/status").useLines { lines ->
                    lines.firstOrNull { it.startsWith("Uid:") }?.substringAfter(':')
                        ?.trimStart()?.takeWhile(Char::isDigit)?.toIntOrNull()
                }
                if (owner != uid || !process.isAlive()) return null
                retained = true
                return process
            } catch (missing: FileNotFoundException) {
                Log.d("TsuyuServer", "Client process cannot be observed", missing)
                return null
            } catch (failure: IOException) {
                Log.w("TsuyuServer", "Client process observation failed", failure)
                return null
            } finally {
                if (!retained) {
                    try { file?.close() } finally { capacity.release() }
                }
            }
        }
    }
}
