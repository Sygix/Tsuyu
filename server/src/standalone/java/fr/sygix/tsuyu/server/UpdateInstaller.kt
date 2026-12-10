/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicReference


class UpdateInstaller(
    private val userId: Int,
    private val launch: (List<String>) -> Process = { ProcessBuilder(it).redirectErrorStream(true).start() },
    private val stepTimeoutMs: Long = 60_000,
    private val abandonSession: ((Int) -> Unit)? = null,
) {
    init { require(userId in 0..21474) }

    class Prepared internal constructor(val id: Int, private val abandon: (Int) -> Unit) {
        private enum class Commit { AVAILABLE, REVOKED, SUBMITTING }
        private val commitState = AtomicReference(Commit.AVAILABLE)
        private var abandoned = false

        fun revokeCommit(): Boolean = commitState.compareAndSet(Commit.AVAILABLE, Commit.REVOKED) ||
            commitState.get() == Commit.REVOKED

        @Synchronized fun submit(commit: () -> Unit) {
            check(!abandoned && commitState.compareAndSet(Commit.AVAILABLE, Commit.SUBMITTING)) { "Update session is no longer available" }
            commit()
        }

        @Synchronized fun abandonIfPrepared() {
            if (commitState.get() != Commit.SUBMITTING && !abandoned) abandon()
        }

        @Synchronized fun abandon() {
            if (!abandoned) {
                abandon(id)
                abandoned = true
            }
        }

        @Synchronized fun reconcile(close: (Int) -> Boolean): Boolean {
            if (!abandoned) abandoned = close(id)
            return abandoned
        }
    }

    private val lifecycle = Any()
    private val pending = mutableSetOf<Prepared>()
    private var stopping = false

    fun shutdown() {
        val remaining = synchronized(lifecycle) { stopping = true; pending.toList() }
        Cleanup.run(remaining.map { it::abandonIfPrepared })
    }

    fun reconcile(id: Int, close: (Int) -> Boolean): Boolean {
        val session = synchronized(lifecycle) { pending.firstOrNull { it.id == id } }
        if (session == null) return close(id)
        if (!session.reconcile(close)) return false
        synchronized(lifecycle) { pending -= session }
        return true
    }

    fun revokePendingCommit(id: Int): Boolean =
        synchronized(lifecycle) { pending.firstOrNull { it.id == id } }?.revokeCommit() == true

    fun install(apk: InputStream, size: Long, sha256: String, stage: (Int) -> Boolean = { true }, submit: (Prepared) -> Boolean): InstallOutcome {
        require(size in 1..MAX_SIZE && sha256.matches(Regex("[a-f0-9]{64}")))
        val session = synchronized(lifecycle) {
            if (stopping) return InstallOutcome(InstallStatus.BLOCKED)
            val created = try { step(listOf(PM, "install-create", "-r", "--user", userId.toString(), "--pkg", PACKAGE, "-S", size.toString())) }
                catch (failure: Exception) { return InstallOutcome(InstallStatus.INSTALLER, failure.javaClass.simpleName) }
                ?: return InstallOutcome(InstallStatus.TIMEOUT)
            val id = Regex("""\[(\d+)]""").find(created)?.groupValues?.get(1)?.toIntOrNull()
                ?: return InstallOutcome(InstallStatus.INSTALLER, failure(created))
            Prepared(id, ::abandon).also { pending += it }
        }
        try {
            if (!stage(session.id)) return InstallOutcome(InstallStatus.BLOCKED)
            val digest = MessageDigest.getInstance("SHA-256")
            val written = step(listOf(PM, "install-write", "-S", size.toString(), session.id.toString(), "base.apk", "-")) { output ->
                copy(apk, size) { buffer, count -> digest.update(buffer, 0, count); output.write(buffer, 0, count) }
            } ?: return InstallOutcome(InstallStatus.TIMEOUT)
            if (!success(written)) return InstallOutcome(InstallStatus.INSTALLER, failure(written))
            if (digest.digest().joinToString("") { "%02x".format(it) } != sha256) return InstallOutcome(InstallStatus.DIGEST)
            return InstallOutcome(if (submit(session)) InstallStatus.SUBMITTED else InstallStatus.BLOCKED)
        } catch (failure: Exception) {
            return InstallOutcome(InstallStatus.INSTALLER, failure.javaClass.simpleName)
        } finally {
            try {
                session.abandonIfPrepared()
                synchronized(lifecycle) { pending -= session }
            }
            catch (cleanup: Exception) { android.util.Log.e("TsuyuServer", "Update session abandon failed", cleanup) }
        }
    }

    private fun abandon(id: Int) {
        if (abandonSession != null) abandonSession.invoke(id)
        else check(step(listOf(PM, "install-abandon", id.toString())) != null) { "Update session abandon timed out" }
    }

    private fun step(command: List<String>, input: ((java.io.OutputStream) -> Unit)? = null): String? {
        val process = launch(command)
        try {
            val writer = input?.let { feed ->
                Thread { try { process.outputStream.use(feed) } catch (failure: Exception) { process.destroyForcibly() } }.apply { start() }
            } ?: run { process.outputStream.close(); null }
            val output = FutureTask { process.inputStream.bufferedReader().readText() }
            Thread(output).start()
            if (!process.waitFor(stepTimeoutMs, TimeUnit.MILLISECONDS)) return null
            writer?.join(5_000)
            return try { output.get(5_000, TimeUnit.MILLISECONDS).trim() }
            catch (timeout: TimeoutException) { null }
            catch (failure: ExecutionException) { throw failure.cause ?: failure }
        } finally {
            process.destroyForcibly()
            Cleanup.run(listOf({ process.inputStream.close() }, { process.outputStream.close() }))
        }
    }

    private fun success(output: String) = output.lineSequence().any { it.trim().startsWith("Success") }
    private fun failure(output: String) = Regex("""\[?([A-Z][A-Z_]{3,})""").find(output)?.groupValues?.get(1) ?: "UNKNOWN"

    private fun copy(input: InputStream, size: Long, sink: (ByteArray, Int) -> Unit) {
        val buffer = ByteArray(64 * 1024)
        var remaining = size
        while (remaining > 0) {
            val count = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            check(count > 0) { "Update file shorter than announced" }
            sink(buffer, count)
            remaining -= count
        }
    }

    companion object {
        const val PACKAGE = "fr.sygix.tsuyu"
        const val MAX_SIZE = 200L * 1024 * 1024
        private const val PM = "/system/bin/pm"
    }
}
