/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.os.Binder
import android.os.IBinder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ManagerLinkTest {
    private class Manager(private val steps: MutableList<String>) : Binder() {
        var recipient: IBinder.DeathRecipient? = null
        override fun linkToDeath(recipient: IBinder.DeathRecipient, flags: Int) { steps += "link"; this.recipient = recipient }
        override fun unlinkToDeath(recipient: IBinder.DeathRecipient, flags: Int): Boolean {
            steps += "unlink"
            if (this.recipient == null) throw NoSuchElementException()
            this.recipient = null
            return true
        }
        fun die() { requireNotNull(recipient).also { recipient = null }.binderDied() }
    }

    private val steps = mutableListOf<String>()
    private val scheduled = ArrayDeque<Pair<Long, () -> Unit>>()
    private val exits = mutableListOf<Int>()
    private val ready = AtomicBoolean()
    private var timeout: () -> Long = { 5_000 }
    private val deadline = Deadline { timeout() }
    private var manager = Manager(steps)
    private var send: () -> IBinder = { manager }
    private var reconcile: () -> Boolean = { true }
    private var observationFailed = false
    private var reload: () -> Unit = {}

    @After fun close() { deadline.close() }

    private fun link() = ManagerLink(
        "first", deadline, ready,
        send = { generation, failed -> steps += "send $generation $failed"; send() },
        reconcile = { steps += "reconcile"; reconcile() },
        observationFailed = { observationFailed },
        reloadAccess = { steps += "reload ${ready.get()}"; reload() },
        reportFailure = { steps += "failure" },
        changed = { steps += "changed ${ready.get()}" },
        schedule = { delay, task -> scheduled += delay to task },
        exit = { exits += it },
    )

    private fun runScheduled(delay: Long) {
        val (actual, task) = scheduled.removeFirst()
        assertEquals(delay, actual)
        task()
    }

    @Test fun publishChecksThePackageAndReloadsAccessBeforeBecomingReady() {
        link().publish("first")
        assertEquals(listOf("send first false", "reconcile", "reload false", "link", "changed true"), steps)
        assertTrue(ready.get())
    }

    @Test fun handoffMovesTheDeathLinkToTheNewManager() {
        val link = link()
        link.publish("first")
        val previous = manager
        manager = Manager(steps)
        steps.clear()
        link.publish("second")
        assertEquals(listOf("send second false", "reconcile", "reload true", "unlink", "link", "changed true"), steps)
        assertNull(previous.recipient)
        assertNotNull(manager.recipient)
    }

    @Test fun observationFailureDuringPublicationIsReportedOnce() {
        val link = link()
        reload = { observationFailed = true }
        link.publish("first")
        assertEquals(1, steps.count { it == "failure" })
        link.publish("second")
        assertTrue("send second true" in steps)
        assertEquals(1, steps.count { it == "failure" })
    }

    @Test fun failedPublicationKeepsThePreviousGenerationAndManager() {
        val link = link()
        link.publish("first")
        send = { error("Manager rejected handshake") }
        assertThrows(IllegalStateException::class.java) { link.publish("second") }
        assertNotNull(manager.recipient)
        send = { manager }
        manager.die()
        steps.clear()
        runScheduled(250)
        assertTrue("send first false" in steps)
    }

    @Test fun managerDeathReconnectsWithTheLastPublishedGeneration() {
        val link = link()
        link.publish("first")
        link.publish("second")
        steps.clear()
        manager.die()
        assertFalse(ready.get())
        assertEquals(emptyList<String>(), steps)
        runScheduled(250)
        assertEquals(listOf("reconcile", "send second false", "reconcile", "reload false", "unlink", "link", "changed true"), steps)
        assertTrue(ready.get())
        assertTrue(scheduled.isEmpty())
        assertEquals(emptyList<Int>(), exits)
    }

    @Test fun twoFailedReconnectsThenASuccessKeepTheServerAlive() {
        link().publish("first")
        send = { error("Provider unavailable") }
        manager.die()
        runScheduled(250)
        runScheduled(500)
        assertFalse(ready.get())
        send = { manager }
        runScheduled(500)
        assertTrue(ready.get())
        assertTrue(scheduled.isEmpty())
        assertEquals(emptyList<Int>(), exits)
    }

    @Test fun threeFailedReconnectsExit() {
        link().publish("first")
        send = { throw NoSuchMethodError("sendServer") }
        manager.die()
        runScheduled(250)
        runScheduled(500)
        assertEquals(emptyList<Int>(), exits)
        runScheduled(500)
        assertEquals(listOf(1), exits)
        assertTrue(scheduled.isEmpty())
        assertFalse(ready.get())
    }

    @Test fun blockedSystemCallsDoNotPreventReconnection() {
        link().publish("first")
        val entered = CountDownLatch(4)
        val release = CountDownLatch(1)
        val callers = List(4) {
            Thread {
                try { deadline.call { entered.countDown(); awaitUninterruptibly(release) } }
                catch (expected: IllegalStateException) { }
            }
        }
        try {
            callers.forEach(Thread::start)
            assertTrue(entered.await(3, TimeUnit.SECONDS))
            manager.die()
            runScheduled(250)
            assertTrue(ready.get())
        } finally { release.countDown(); callers.forEach(Thread::join) }
    }

    @Test fun packageCheckAfterPublicationIsNotInterruptedOnTimeout() {
        val checking = CountDownLatch(1)
        timeout = expiringOnce(checking, call = 2)
        val release = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val interrupted = AtomicBoolean()
        reconcile = {
            checking.countDown()
            try { release.await() } catch (cancelled: InterruptedException) { interrupted.set(true) }
            finished.countDown()
            true
        }
        val failure = assertThrows(IllegalStateException::class.java) { link().publish("first") }
        assertTrue(failure.cause is TimeoutException)
        release.countDown()
        assertTrue(finished.await(3, TimeUnit.SECONDS))
        assertFalse(interrupted.get())
        assertFalse(ready.get())
    }

    @Test fun packageCheckBeforeReconnectionIsNotInterruptedOnTimeout() {
        link().publish("first")
        val checking = CountDownLatch(1)
        timeout = expiringOnce(checking)
        val release = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val interrupted = AtomicBoolean()
        reconcile = {
            checking.countDown()
            try { release.await() } catch (cancelled: InterruptedException) { interrupted.set(true) }
            finished.countDown()
            true
        }
        steps.clear()
        manager.die()
        runScheduled(250)
        assertEquals(listOf("reconcile"), steps)
        assertFalse(ready.get())
        release.countDown()
        assertTrue(finished.await(3, TimeUnit.SECONDS))
        assertFalse(interrupted.get())
        runScheduled(500)
        assertTrue(ready.get())
        assertEquals(emptyList<Int>(), exits)
    }

    private fun awaitUninterruptibly(latch: CountDownLatch) {
        while (true) try { latch.await(); return } catch (retry: InterruptedException) { }
    }
}
