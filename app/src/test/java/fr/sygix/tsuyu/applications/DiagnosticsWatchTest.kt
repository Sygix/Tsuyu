/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsObserver
import fr.sygix.tsuyu.start.TestServerStub
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DiagnosticsWatchTest {
    @Test fun aRegistrationThatFinishesAfterUnregisterDoesNotKeepAClosedScreenWatching() {
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val registered = AtomicBoolean()
        val service = object : TestServerStub() {
            override fun watchClientDiagnostics(observer: ITsuyuDiagnosticsObserver, watch: Boolean) {
                if (watch) {
                    started.countDown()
                    check(finish.await(3, TimeUnit.SECONDS))
                }
                registered.set(watch)
            }
        }
        val observer = object : ITsuyuDiagnosticsObserver.Stub() { override fun changed() = Unit }
        val watch = DiagnosticsWatch(service, observer)
        val executor = Executors.newSingleThreadExecutor()
        try {
            val registration = executor.submit(watch::register)
            assertTrue(started.await(3, TimeUnit.SECONDS))
            watch.close()
            watch.unregister()
            finish.countDown()
            registration.get(3, TimeUnit.SECONDS)
            assertFalse(registered.get())
        } finally {
            finish.countDown()
            executor.shutdownNow()
        }
    }
}
