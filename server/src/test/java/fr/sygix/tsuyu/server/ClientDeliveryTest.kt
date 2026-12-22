/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.os.Binder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClientDeliveryTest {
    private val delays = CopyOnWriteArrayList<Long>()

    private fun ClientDelivery.retryWithoutWaiting() {
        val events = ClientDelivery::class.java.getDeclaredField("events").apply { isAccessible = true }
        (events.get(this) as ExecutorService).shutdown()
        events.set(this, object : ScheduledThreadPoolExecutor(2) {
            override fun schedule(command: Runnable, delay: Long, unit: TimeUnit): ScheduledFuture<*> {
                if (delay > 0) delays += unit.toMillis(delay)
                return super.schedule(command, 0, unit)
            }
        })
    }

    @Test fun successfulStartupDeliveryDoesNotHideFailedObserverRegistration() {
        val failures = AtomicInteger()
        val healthy = AtomicInteger()
        val completed = CountDownLatch(1)
        Deadline().use { deadline ->
            ClientDelivery(Binder(), 0, deadline, { failures.incrementAndGet() }, { healthy.incrementAndGet() },
                send = { _, _ -> }, reportClient = { _, delivered -> if (delivered) completed.countDown() },
            ).use { delivery ->
                delivery.start(
                    registerUid = { error("Unavailable") },
                    registerProcess = { error("Unavailable") },
                    installed = { listOf(ClientInstallation("client", 10001, 1, 1, 1)) },
                )
                assertTrue(completed.await(3, TimeUnit.SECONDS))
                assertTrue(delivery.processObservationFailed)
            }
        }
        assertEquals(2, failures.get())
        assertEquals(0, healthy.get())
    }

    @Test fun transientEnumerationAndExhaustedDeliveryCanRecoverForTheSameLivePid() {
        val failed = CountDownLatch(1)
        val exhausted = CountDownLatch(3)
        val success = CountDownLatch(1)
        var time = 0L
        var enumerateFails = true
        var sendFails = true
        Deadline().use { deadline ->
            ClientDelivery(Binder(), 0, deadline, {
                if (enumerateFails) failed.countDown() else exhausted.countDown()
            }, { success.countDown() }, enumerate = {
                check(!enumerateFails)
                listOf("client")
            }, send = { _, _ -> check(!sendFails) }, clock = { time }).use { delivery ->
                delivery.retryWithoutWaiting()
                delivery.processStarted(123, 10001)
                assertTrue(failed.await(3, TimeUnit.SECONDS))
                enumerateFails = false
                time = 6000
                delivery.processStarted(123, 10001)
                assertTrue(exhausted.await(4, TimeUnit.SECONDS))
                assertEquals(listOf(1_000L, 1_000L), delays.toList())
                sendFails = false
                time = 12000
                delivery.processStarted(123, 10001)
                assertTrue(success.await(3, TimeUnit.SECONDS))
            }
        }
    }
    @Test fun slowProviderThatFinallyAcceptsIsReportedAsDelivered() {
        val release = CountDownLatch(1)
        val refused = CountDownLatch(1)
        val accepted = CountDownLatch(1)
        val sending = CountDownLatch(1)
        val reports = CopyOnWriteArrayList<Boolean>()
        Deadline(expiringOnce(sending)).use { deadline ->
            ClientDelivery(Binder(), 0, deadline, {}, {}, enumerate = { listOf("slow") }, send = { _, _ ->
                sending.countDown()
                while (release.count > 0) try { release.await() } catch (ignored: InterruptedException) { Thread.interrupted() }
            }, reportClient = { _, ok -> reports.add(ok); if (ok) accepted.countDown() else refused.countDown() }).use { delivery ->
                delivery.retryWithoutWaiting()
                try {
                    delivery.processStarted(1, 10001)
                    assertTrue(refused.await(10, TimeUnit.SECONDS))
                } finally { release.countDown() }
                assertTrue(accepted.await(3, TimeUnit.SECONDS))
                assertEquals(listOf(false, true), reports.toList())
            }
        }
    }
    @Test fun hungProviderHoldsAtMostOneDeliveryWorkerAndOthersStillReceiveTheBinder() {
        val release = CountDownLatch(1)
        val hostileCalls = AtomicInteger()
        val hung = CountDownLatch(1)
        val refusals = Semaphore(0)
        val delivered = CountDownLatch(1)
        var time = 0L
        Deadline(expiringOnce(hung)).use { deadline ->
            ClientDelivery(Binder(), 0, deadline, {}, {}, enumerate = { uid ->
                listOf(if (uid == 10001) "hostile" else "good")
            }, send = { name, _ ->
                if (name == "hostile") {
                    hostileCalls.incrementAndGet()
                    hung.countDown()
                    while (release.count > 0) try { release.await() } catch (ignored: InterruptedException) { Thread.interrupted() }
                } else delivered.countDown()
            }, clock = { time }, reportClient = { name, ok -> if (name == "hostile" && !ok) refusals.release() }).use { delivery ->
                delivery.retryWithoutWaiting()
                try {
                    delivery.processStarted(1, 10001)
                    assertTrue(refusals.tryAcquire(10, TimeUnit.SECONDS))
                    time = 10_000
                    delivery.processStarted(2, 10001)
                    assertTrue(refusals.tryAcquire(10, TimeUnit.SECONDS))
                    delivery.processStarted(3, 10002)
                    assertTrue(delivered.await(3, TimeUnit.SECONDS))
                    assertEquals(1, hostileCalls.get())
                } finally { release.countDown() }
            }
        }
    }
    @Test fun stateChangesDeliverOncePerPidAndDeathAllowsRedelivery() {
        val scans = AtomicInteger()
        val first = CountDownLatch(1)
        val second = CountDownLatch(1)
        val sends = AtomicInteger()
        Deadline().use { deadline ->
            ClientDelivery(Binder(), 0, deadline, { fail("Unexpected failure") }, {
                if (sends.get() == 1) first.countDown() else second.countDown()
            }, enumerate = {
                scans.incrementAndGet(); listOf("client")
            }, send = { _, _ -> sends.incrementAndGet(); Unit }).use { delivery ->
                repeat(100) { delivery.processStarted(123, 10001) }
                assertTrue(first.await(3, TimeUnit.SECONDS))
                delivery.processDied(123)
                delivery.processStarted(123, 10001)
                assertTrue(second.await(3, TimeUnit.SECONDS))
                assertEquals(2, scans.get())
                assertEquals(2, sends.get())
            }
        }
    }
    @Test fun missingClientProviderDoesNotMarkTheServiceAsBroken() {
        val failures = AtomicInteger()
        val healthy = CountDownLatch(1)
        val missing = CountDownLatch(1)
        val reported = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
        Deadline().use { deadline ->
            ClientDelivery(Binder(), 0, deadline, { failures.incrementAndGet() }, { healthy.countDown() },
                enumerate = { listOf("missing", "healthy") },
                send = { name, _ -> if (name == "missing") throw ProviderUnavailable(name) },
                reportClient = { name, delivered -> reported[name] = delivered; if (name == "missing") missing.countDown() },
            ).use { delivery ->
                delivery.processStarted(123, 10001)
                assertTrue(healthy.await(3, TimeUnit.SECONDS))
                assertTrue(missing.await(3, TimeUnit.SECONDS))
            }
            assertEquals(0, failures.get())
            assertEquals(false, reported["missing"])
            assertEquals(true, reported["healthy"])
        }
    }
}
