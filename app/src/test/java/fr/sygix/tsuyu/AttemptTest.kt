/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AttemptTest {
    @Test fun aSuspendingBlockReturnsItsValue() = runTest {
        assertEquals(Result.success("ready"), attempt { delay(1); "ready" })
    }

    @Test fun anExceptionIsReturnedAsFailure() {
        val failure = IOException("broken")
        assertSame(failure, attempt { throw failure }.exceptionOrNull())
    }

    @Test fun aTimeoutIsReturnedAsFailure() = runTest {
        val result = attempt { withTimeout(50) { awaitCancellation() } }
        assertTrue(result.exceptionOrNull() is TimeoutCancellationException)
    }

    @Test fun anOuterCancellationIsRethrown() = runTest {
        var result: Result<Unit>? = null
        val work = launch { result = attempt { awaitCancellation() } }
        runCurrent()
        work.cancel()
        work.join()
        assertNull(result)
    }

    @Test fun theCancellationOfAnotherJobIsRethrown() = runTest {
        val child = CompletableDeferred<Unit>().apply { cancel() }
        var result: Result<Unit>? = null
        launch { result = attempt { child.await() } }.join()
        assertNull(result)
    }

    @Test fun anErrorIsThrown() {
        val failure = AssertionError("fatal")
        assertSame(failure, assertThrows(AssertionError::class.java) { attempt { throw failure } })
    }
}
