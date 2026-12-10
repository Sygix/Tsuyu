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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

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
}
