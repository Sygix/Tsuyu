/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class UpdateInstallerTest {
    private open class FakeProcess(output: String, private val finishes: Boolean = true) : Process() {
        val written = ByteArrayOutputStream()
        private val input = ByteArrayInputStream(output.toByteArray())
        override fun getOutputStream() = written
        override fun getInputStream(): java.io.InputStream = input
        override fun getErrorStream() = ByteArrayInputStream(ByteArray(0))
        override fun waitFor() = 0
        override fun waitFor(timeout: Long, unit: java.util.concurrent.TimeUnit) = finishes
        override fun exitValue() = 0
        override fun destroy() = Unit
    }

    private val apk = ByteArray(1000) { it.toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
    private val commands = mutableListOf<List<String>>()
    private val processes = mutableListOf<FakeProcess>()
    private val submissions = mutableListOf<Int>()
    private fun submit(session: UpdateInstaller.Prepared): Boolean {
        session.submit { submissions.add(session.id) }
        return true
    }

    private fun installer(vararg outputs: Pair<String, Boolean>) = UpdateInstaller(0, { command ->
        commands += command
        val (output, finishes) = outputs.getOrElse(commands.size - 1) { "Success" to true }
        FakeProcess(output, finishes).also { processes += it }
    }, 1_000)

    @Test fun streamsTheVerifiedFileIntoATsuyuOnlySessionThenCommits() {
        val outcome = installer("Success: created install session [42]" to true, "Success: streamed 1000 bytes" to true)
            .install(ByteArrayInputStream(apk), apk.size.toLong(), sha, submit = ::submit)
        assertEquals(InstallStatus.SUBMITTED, outcome.status)
        assertEquals(listOf("/system/bin/pm", "install-create", "-r", "--user", "0", "--pkg", "fr.sygix.tsuyu", "-S", "1000"), commands[0])
        assertEquals(listOf("/system/bin/pm", "install-write", "-S", "1000", "42", "base.apk", "-"), commands[1])
        assertEquals(listOf(42), submissions)
        assertEquals(2, commands.size)
        assertArrayEquals(apk, processes[1].written.toByteArray())
    }

    @Test fun digestMismatchAbandonsTheSessionWithoutCommitting() {
        val outcome = installer("Success: created install session [7]" to true, "Success" to true)
            .install(ByteArrayInputStream(apk), apk.size.toLong(), "0".repeat(64), submit = ::submit)
        assertEquals(InstallStatus.DIGEST, outcome.status)
        assertEquals(listOf("/system/bin/pm", "install-abandon", "7"), commands.last())
        assertTrue(submissions.isEmpty())
    }

    @Test fun writeRefusalReportsItsStatus() {
        val outcome = installer("Success: created install session [9]" to true, "Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE: storage]" to true)
            .install(ByteArrayInputStream(apk), apk.size.toLong(), sha, submit = ::submit)
        assertEquals(InstallOutcome(InstallStatus.INSTALLER, "INSTALL_FAILED_INSUFFICIENT_STORAGE"), outcome)
        assertEquals(listOf("/system/bin/pm", "install-abandon", "9"), commands.last())
    }

    @Test fun stalledWriteTimesOutAndAbandons() {
        val outcome = installer("Success: created install session [5]" to true, "" to false)
            .install(ByteArrayInputStream(apk), apk.size.toLong(), sha, submit = ::submit)
        assertEquals(InstallStatus.TIMEOUT, outcome.status)
        assertEquals(listOf("/system/bin/pm", "install-abandon", "5"), commands.last())
    }

    @Test fun refusalAtCommitAbandonsTheStillOpenSession() {
        val outcome = installer("Success: created install session [11]" to true, "Success" to true)
            .install(ByteArrayInputStream(apk), apk.size.toLong(), sha) { false }
        assertEquals(InstallStatus.BLOCKED, outcome.status)
        assertEquals(listOf("/system/bin/pm", "install-abandon", "11"), commands.last())
    }

    @Test fun shutdownAbandonsPreparedSessionsButLetsSubmittedSessionsContinue() {
        val stopping = installer("Success: created install session [7]" to true, "Success" to true)
        val blocked = stopping.install(ByteArrayInputStream(apk), apk.size.toLong(), sha) { prepared ->
            stopping.shutdown()
            assertThrows(IllegalStateException::class.java) { prepared.submit { error("Abandoned session submitted") } }
            false
        }
        assertEquals(InstallStatus.BLOCKED, blocked.status)
        assertEquals(listOf("/system/bin/pm", "install-abandon", "7"), commands.last())

        commands.clear()
        val committed = installer("Success: created install session [8]" to true, "Success" to true)
        val result = committed.install(ByteArrayInputStream(apk), apk.size.toLong(), sha) { prepared ->
            submit(prepared)
            committed.shutdown()
            true
        }
        assertEquals(InstallStatus.SUBMITTED, result.status)
        assertEquals(listOf(8), submissions)
        assertEquals(2, commands.size)
    }

    @Test fun preparedSessionIsRecordedBeforeBytesAreStaged() {
        val refused = installer("Success: created install session [7]" to true)
        val result = refused.install(ByteArrayInputStream(apk), apk.size.toLong(), sha, stage = { id ->
            assertEquals(7, id)
            assertEquals(1, commands.size)
            false
        }) { error("Untracked session was submitted") }
        assertEquals(InstallStatus.BLOCKED, result.status)
        assertEquals(listOf("/system/bin/pm", "install-abandon", "7"), commands.last())
        assertEquals(2, commands.size)
    }

    @Test fun anUncertainCommitRemainsForReconciliationInsteadOfBeingAbandoned() {
        val installer = installer("Success: created install session [7]" to true, "Success" to true)
        val result = installer.install(ByteArrayInputStream(apk), apk.size.toLong(), sha) { prepared ->
            prepared.submit { throw IllegalStateException("Platform did not return the commit result") }
            error("Unexpected reply")
        }
        assertEquals(InstallStatus.INSTALLER, result.status)
        assertEquals(2, commands.size)
    }

    @Test fun revocationWhileOpenSessionIsStalledPreventsTheAlreadyEnteredSubmitFromCommitting() {
        val installer = installer("Success: created install session [7]" to true, "Success" to true)
        val opening = CountDownLatch(1)
        val returnFromOpen = CountDownLatch(1)
        val closed = AtomicBoolean()
        val committed = AtomicBoolean()
        val binderCall = FutureTask {
            installer.install(ByteArrayInputStream(apk), apk.size.toLong(), sha) { prepared ->
                submitUpdate(prepared, openSession = { id ->
                    assertEquals(7, id)
                    opening.countDown()
                    check(returnFromOpen.await(5, TimeUnit.SECONDS))
                    AutoCloseable { closed.set(true) }
                }) { committed.set(true) }
                true
            }
        }
        Thread(binderCall).start()
        try {
            assertTrue(opening.await(5, TimeUnit.SECONDS))
            assertTrue(installer.revokePendingCommit(7))
            assertFalse(binderCall.isDone)
        } finally {
            returnFromOpen.countDown()
        }
        assertEquals(InstallStatus.INSTALLER, binderCall.get(5, TimeUnit.SECONDS).status)
        assertFalse(committed.get())
        assertTrue(closed.get())
        assertEquals(listOf("/system/bin/pm", "install-abandon", "7"), commands.last())
    }

    @Test fun anEnteredPlatformCommitCannotBeRevokedEvenBeforeItsReply() {
        val installer = installer("Success: created install session [7]" to true, "Success" to true)
        val outcome = installer.install(ByteArrayInputStream(apk), apk.size.toLong(), sha) { prepared ->
            submitUpdate(prepared, { AutoCloseable {} }) { assertFalse(installer.revokePendingCommit(7)) }
            true
        }
        assertEquals(InstallStatus.SUBMITTED, outcome.status)
        assertEquals(2, commands.size)
    }

    @Test fun failedAbandonmentCanBeRetried() {
        var attempts = 0
        val session = UpdateInstaller.Prepared(7) {
            if (++attempts == 1) throw IllegalStateException("Package installer unavailable")
        }
        assertThrows(IllegalStateException::class.java) { session.abandonIfPrepared() }
        session.abandonIfPrepared()
        session.abandonIfPrepared()
        assertEquals(2, attempts)
    }

    @Test fun outputReadFailureIsReportedWithoutEscapingTheReaderThread() {
        val uncaught = java.util.concurrent.atomic.AtomicReference<Throwable>()
        val installer = UpdateInstaller(0, { command ->
            commands += command
            if ("install-write" !in command) FakeProcess("Success: created install session [12]")
            else object : FakeProcess("") {
                override fun getInputStream() = object : java.io.InputStream() {
                    override fun read(): Int {
                        Thread.currentThread().uncaughtExceptionHandler = Thread.UncaughtExceptionHandler { _, error -> uncaught.set(error) }
                        throw java.io.InterruptedIOException("read interrupted")
                    }
                }
            }
        }, 1_000)
        val outcome = installer.install(ByteArrayInputStream(apk), apk.size.toLong(), sha, submit = ::submit)
        assertEquals(InstallOutcome(InstallStatus.INSTALLER, "InterruptedIOException"), outcome)
        assertNull(uncaught.get())
        assertEquals(listOf("/system/bin/pm", "install-abandon", "12"), commands.last())
        assertTrue(submissions.isEmpty())
    }

    @Test fun sessionCreationReadFailureIsAnInstallerOutcomeWithNothingToAbandon() {
        val installer = UpdateInstaller(0, { command ->
            commands += command
            object : FakeProcess("") {
                override fun getInputStream() = object : java.io.InputStream() {
                    override fun read(): Int = throw java.io.InterruptedIOException("read interrupted")
                }
            }
        }, 1_000)
        val outcome = installer.install(ByteArrayInputStream(apk), apk.size.toLong(), sha, submit = ::submit)
        assertEquals(InstallOutcome(InstallStatus.INSTALLER, "InterruptedIOException"), outcome)
        assertEquals(1, commands.size)
    }

    @Test fun timeoutInducedReadFailureDoesNotKillTheServerAndStillAbandons() {
        val reading = java.util.concurrent.CountDownLatch(1)
        val destroyed = java.util.concurrent.CountDownLatch(1)
        val reader = java.util.concurrent.atomic.AtomicReference<Thread>()
        val uncaught = java.util.concurrent.atomic.AtomicReference<Throwable>()
        val installer = UpdateInstaller(0, { command ->
            commands += command
            if ("install-write" !in command) FakeProcess("Success: created install session [13]")
            else object : FakeProcess("") {
                override fun getInputStream() = object : java.io.InputStream() {
                    override fun read(): Int {
                        reader.set(Thread.currentThread())
                        Thread.currentThread().uncaughtExceptionHandler = Thread.UncaughtExceptionHandler { _, error -> uncaught.set(error) }
                        reading.countDown()
                        check(destroyed.await(5, java.util.concurrent.TimeUnit.SECONDS))
                        throw java.io.InterruptedIOException("read interrupted")
                    }
                }
                override fun waitFor(timeout: Long, unit: java.util.concurrent.TimeUnit): Boolean {
                    check(reading.await(5, java.util.concurrent.TimeUnit.SECONDS))
                    return false
                }
                override fun destroy() { destroyed.countDown() }
            }
        }, 1_000)
        assertEquals(InstallStatus.TIMEOUT, installer.install(ByteArrayInputStream(apk), apk.size.toLong(), sha, submit = ::submit).status)
        reader.get().join(5_000)
        assertFalse(reader.get().isAlive)
        assertNull(uncaught.get())
        assertEquals(listOf("/system/bin/pm", "install-abandon", "13"), commands.last())
        assertTrue(submissions.isEmpty())
    }

    @Test fun shortFileNeverCommitsAndInputIsBounded() {
        val outcome = installer("Success: created install session [3]" to true, "Success" to true)
            .install(ByteArrayInputStream(apk.copyOf(10)), apk.size.toLong(), sha, submit = ::submit)
        assertNotEquals(InstallStatus.SUBMITTED, outcome.status)
        assertTrue(submissions.isEmpty())
        assertThrows(IllegalArgumentException::class.java) { installer().install(ByteArrayInputStream(apk), 0, sha, submit = ::submit) }
        assertThrows(IllegalArgumentException::class.java) { installer().install(ByteArrayInputStream(apk), 1, "x", submit = ::submit) }
    }
}
