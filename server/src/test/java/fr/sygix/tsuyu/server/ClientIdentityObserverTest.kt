/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.content.BroadcastReceiver
import android.content.Intent
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34])
class ClientIdentityObserverTest {
    @Test fun packageChangesInvalidateCachedSignatureIdentityWithoutAnApplicationContext() {
        val deadline = Deadline()
        try {
            var group = AccessGroup(10001, mapOf("client" to "first"))
            val identity = ClientIdentity(deadline) { group }
            var receiver: BroadcastReceiver? = null
            var invalidations = 0
            val observe = identity.packageObservation(7, { invalidations++ }) { actual, filter, user ->
                assertEquals(7, user)
                for (action in listOf(Intent.ACTION_PACKAGE_ADDED, Intent.ACTION_PACKAGE_REMOVED,
                    Intent.ACTION_PACKAGE_CHANGED, Intent.ACTION_PACKAGE_REPLACED)) assertTrue(filter.hasAction(action))
                assertTrue(filter.hasDataScheme("package"))
                receiver = actual
            }
            assertTrue(observe())
            assertEquals(group, identity.resolve(group.uid))
            group = group.copy(members = mapOf("client" to "replacement"))
            assertNotEquals(group, identity.resolve(group.uid))
            requireNotNull(receiver).onReceive(null, Intent(Intent.ACTION_PACKAGE_REPLACED))
            assertEquals(1, invalidations)
            assertEquals(group, identity.resolve(group.uid))
        } finally { deadline.close() }
    }

    @Test fun failedRegistrationIsReportedWithoutStoppingStartupOrEnablingStaleCaching() {
        val deadline = Deadline()
        try {
            var group = AccessGroup(10001, mapOf("client" to "first"))
            val identity = ClientIdentity(deadline) { group }
            val failures = mutableListOf<Exception>()
            val observe = identity.packageObservation(0, {}, { failures += it }) { _, _, _ -> throw SecurityException("Denied") }
            assertFalse(observe())
            assertTrue(failures.single() is SecurityException)
            assertEquals(group, identity.resolve(group.uid))
            group = group.copy(members = mapOf("client" to "replacement"))
            assertEquals(group, identity.resolve(group.uid))
        } finally { deadline.close() }
    }

    @Test fun resolutionStartedWithoutAWatchIsNotCachedWhenObservationStarts() = Deadline().use { deadline ->
        val prior = AccessGroup(10001, mapOf("client" to "first"))
        var current = prior
        val started = CountDownLatch(1)
        val complete = CountDownLatch(1)
        val identity = ClientIdentity(deadline) {
            val result = current
            started.countDown()
            check(complete.await(3, TimeUnit.SECONDS))
            result
        }
        val observe = identity.packageObservation(0, {}) { _, _, _ -> }
        val reader = Executors.newSingleThreadExecutor()
        try {
            val old = reader.submit<AccessGroup> { identity.resolve(prior.uid) }
            assertTrue(started.await(3, TimeUnit.SECONDS))
            current = prior.copy(members = mapOf("client" to "replacement"))
            assertTrue(observe())
            complete.countDown()
            assertEquals(prior, old.get(3, TimeUnit.SECONDS))
            assertEquals(current, identity.resolve(prior.uid))
        } finally {
            complete.countDown()
            reader.shutdownNow()
        }
    }

    @Test fun observationIsRegisteredOnceEvenWhenSeveralCallersQueuedBeforeItSucceeded() {
        val submitted = CountDownLatch(10)
        val deadline = Deadline { submitted.countDown(); 30_000 }
        val registrations = AtomicInteger()
        val failures = CopyOnWriteArrayList<Exception>()
        val observe = ClientIdentity(deadline).packageObservation(0, {}, { failures += it }) { _, _, _ ->
            registrations.incrementAndGet()
        }
        val occupied = CountDownLatch(4)
        val releaseOne = CountDownLatch(1)
        val releaseAll = CountDownLatch(1)
        val blockers = Executors.newFixedThreadPool(4)
        val results = CopyOnWriteArrayList<Boolean>()
        val callers = List(6) { Thread { results += observe() } }
        try {
            repeat(4) { index ->
                blockers.submit {
                    deadline.call(Deadline.Use.IDENTITY) {
                        occupied.countDown()
                        (if (index == 0) releaseOne else releaseAll).await()
                    }
                }
            }
            assertTrue(occupied.await(5, TimeUnit.SECONDS))
            callers.forEach(Thread::start)
            assertTrue(submitted.await(5, TimeUnit.SECONDS))
            assertEquals(0, registrations.get())
            releaseOne.countDown()
            callers.forEach { it.join(5_000) }
            assertEquals(List(6) { true }, results)
            assertTrue(observe())
            assertEquals(1, registrations.get())
            assertTrue(failures.isEmpty())
        } finally {
            releaseOne.countDown()
            releaseAll.countDown()
            blockers.shutdownNow()
            deadline.close()
        }
    }

    @Test fun callerDuringRegistrationReturnsTheCurrentStateWithoutWaitingOrFailing() = Deadline().use { deadline ->
        val registrations = AtomicInteger()
        val failures = CopyOnWriteArrayList<Exception>()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val observe = ClientIdentity(deadline).packageObservation(0, {}, { failures += it }) { _, _, _ ->
            registrations.incrementAndGet()
            entered.countDown()
            release.await()
        }
        val caller = Executors.newSingleThreadExecutor()
        try {
            val first = caller.submit<Boolean> { observe() }
            assertTrue(entered.await(3, TimeUnit.SECONDS))
            assertFalse(observe())
            assertFalse(first.isDone)
            release.countDown()
            assertTrue(first.get(3, TimeUnit.SECONDS))
            assertTrue(observe())
            assertEquals(1, registrations.get())
            assertTrue(failures.isEmpty())
        } finally {
            release.countDown()
            caller.shutdownNow()
        }
    }

    @Test fun failedRegistrationIsReportedThenRetriedByTheNextCall() = Deadline().use { deadline ->
        val denied = SecurityException("Denied")
        val failures = mutableListOf<Exception>()
        var registrations = 0
        val observe = ClientIdentity(deadline).packageObservation(0, {}, { failures += it }) { _, _, _ ->
            if (++registrations == 1) throw denied
        }
        assertFalse(observe())
        assertEquals(listOf<Exception>(denied), failures)
        assertTrue(observe())
        assertTrue(observe())
        assertEquals(2, registrations)
        assertEquals(1, failures.size)
    }

    @Test fun registrationOutlivingItsDeadlineIsNeverDoubledAndCountsOnceItCompletes() {
        val registering = CountDownLatch(1)
        val deadline = Deadline(expiringOnce(registering))
        val registrations = AtomicInteger()
        val failures = CopyOnWriteArrayList<Exception>()
        val release = CountDownLatch(1)
        val observe = ClientIdentity(deadline).packageObservation(0, {}, { failures += it }) { _, _, _ ->
            registrations.incrementAndGet()
            registering.countDown()
            while (release.count > 0) try { release.await() } catch (ignored: InterruptedException) { continue }
        }
        try {
            assertFalse(observe())
            assertTrue(failures.single().cause is TimeoutException)
            assertFalse(observe())
            assertEquals(1, registrations.get())
            release.countDown()
            await { observe() }
            assertEquals(1, registrations.get())
        } finally { release.countDown(); deadline.close() }
    }

    @Test fun attemptThatNeverLeftTheQueueDoesNotBlockTheNextOne() {
        val timeout = AtomicLong(0)
        val deadline = Deadline(timeout::get)
        val registrations = AtomicInteger()
        val failures = CopyOnWriteArrayList<Exception>()
        val observe = ClientIdentity(deadline).packageObservation(0, {}, { failures += it }) { _, _, _ ->
            registrations.incrementAndGet()
        }
        val occupied = CountDownLatch(4)
        val release = CountDownLatch(1)
        val blockers = Executors.newFixedThreadPool(4)
        try {
            repeat(4) {
                blockers.submit {
                    deadline.call(Deadline.Use.IDENTITY, cancelOnTimeout = false) { occupied.countDown(); release.await() }
                }
            }
            assertTrue(occupied.await(3, TimeUnit.SECONDS))
            assertFalse(observe())
            assertTrue(failures.single().cause is TimeoutException)
            assertEquals(0, registrations.get())
            timeout.set(5_000)
            release.countDown()
            assertTrue(observe())
            assertEquals(1, registrations.get())
        } finally {
            release.countDown()
            blockers.shutdownNow()
            deadline.close()
        }
    }

    @Test fun interruptPropagatesWithoutBeingReportedAndTheNextCallRetries() = Deadline().use { deadline ->
        val registrations = AtomicInteger()
        val failures = CopyOnWriteArrayList<Exception>()
        val entered = CountDownLatch(1)
        val abandoned = CountDownLatch(1)
        val observe = ClientIdentity(deadline).packageObservation(0, {}, { failures += it }) { _, _, _ ->
            if (registrations.incrementAndGet() == 1) {
                entered.countDown()
                try { CountDownLatch(1).await() } finally { abandoned.countDown() }
            }
        }
        val caller = Executors.newSingleThreadExecutor()
        try {
            val interrupted = caller.submit<Throwable?> { runCatching { observe() }.exceptionOrNull() }
            assertTrue(entered.await(3, TimeUnit.SECONDS))
            caller.shutdownNow()
            assertTrue(interrupted.get(3, TimeUnit.SECONDS) is InterruptedException)
            assertTrue(abandoned.await(3, TimeUnit.SECONDS))
            await { observe() }
            assertEquals(2, registrations.get())
            assertTrue(failures.isEmpty())
        } finally { caller.shutdownNow() }
    }

    private fun await(condition: () -> Boolean) {
        val limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!condition()) {
            check(System.nanoTime() < limit) { "Expected state not reached" }
            Thread.yield()
        }
    }
}
