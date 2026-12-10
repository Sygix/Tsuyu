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

internal enum class ProcessLiveness { ALIVE, EXITED, UNVERIFIED }

internal interface ClientProcess : AutoCloseable {
    fun liveness(): ProcessLiveness
}

internal class ProcClientProcess private constructor(private val stat: RandomAccessFile) : ClientProcess {
    private val buffer = ByteArray(4096)
    private var closed = false
    private var terminal: ProcessLiveness? = null

    @Synchronized override fun liveness(): ProcessLiveness {
        if (closed) return ProcessLiveness.EXITED
        terminal?.let { return it }
        val result = try {
            stat.seek(0)
            val count = stat.read(buffer)
            val state = if (count > 0) String(buffer, 0, count, Charsets.UTF_8)
                .substringAfterLast(") ", "").firstOrNull() else null
            when (state) {
                'Z', 'X', 'x' -> ProcessLiveness.EXITED
                'R', 'S', 'D', 'T', 't', 'I', 'W', 'P' -> ProcessLiveness.ALIVE
                else -> ProcessLiveness.UNVERIFIED
            }
        } catch (failure: IOException) {
            when ((failure.cause as? ErrnoException)?.errno) {
                OsConstants.ESRCH, OsConstants.ENOENT -> ProcessLiveness.EXITED
                else -> {
                    Log.w("TsuyuServer", "Client process liveness could not be verified", failure)
                    ProcessLiveness.UNVERIFIED
                }
            }
        }
        if (result != ProcessLiveness.ALIVE) terminal = result
        return result
    }

    @Synchronized override fun close() {
        if (closed) return
        closed = true
        try { stat.close() } finally { capacity.release() }
    }

    companion object {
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
                if (owner != uid || process.liveness() != ProcessLiveness.ALIVE) return null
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
