/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.start

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch

class BoundedIoAttemptTest {
    private val io = BoundedIo()
    private val release = CountDownLatch(1)

    @After fun free() = release.countDown()

    @Test fun aValueIsReturnedAsSuccess() = runBlocking {
        assertEquals(Result.success("ready"), io.attempt(5_000) { "ready" })
    }

    @Test fun anExceptionIsReturnedAsFailure() = runBlocking {
        val failure = IllegalStateException("broken")
        val result = io.attempt(5_000) { throw failure }
        assertEquals(failure.message, result.exceptionOrNull()?.message)
        assertTrue(result.exceptionOrNull() is IllegalStateException)
    }

    @Test fun aTimeoutIsReturnedAsFailureAndRunsTheCancelAction() = runBlocking {
        var cancelled = 0
        val result = io.attempt(50, { cancelled++ }) { release.await() }
        assertTrue(result.exceptionOrNull() is TimeoutCancellationException)
        assertEquals(1, cancelled)
    }

    @Test fun anOuterCancellationIsRethrown() = runBlocking {
        val outer = CancellationException("closed")
        var result: Result<Unit>? = null
        var thrown: Throwable? = null
        val attempt = async(start = CoroutineStart.UNDISPATCHED) {
            try { result = io.attempt(30_000) { release.await() } }
            catch (cancelled: CancellationException) { thrown = cancelled; throw cancelled }
        }
        attempt.cancel(outer)
        attempt.join()
        assertNull(result)
        assertEquals(outer.message, thrown?.message)
    }

    @Test fun anOuterTimeoutIsRethrown() = runBlocking {
        var result: Result<Unit>? = null
        assertNull(withTimeoutOrNull(50) { result = io.attempt(30_000) { release.await() } })
        assertNull(result)
    }
}
