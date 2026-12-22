/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.start

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

open class BoundedIo(threads: Int = 2, queue: Int = 2) {
    private val workers = ThreadPoolExecutor(threads, threads, 30, TimeUnit.SECONDS, ArrayBlockingQueue(queue)).apply { allowCoreThreadTimeOut(true) }
    open suspend fun <T> call(timeout: Long, cancel: () -> Unit = {}, block: () -> T): T = withTimeout(timeout) {
        suspendCancellableCoroutine { continuation ->
            val task = try { workers.submit {
                continuation.resumeWith(runCatching(block))
            } } catch (error: Exception) {
                continuation.resumeWith(Result.failure(StartException(Failure.BUSY, error)))
                null
            }
            continuation.invokeOnCancellation {
                try { cancel() }
                finally {
                    task?.cancel(true)
                    if (task is Runnable) workers.remove(task)
                }
            }
        }
    }
}

internal suspend fun <T> BoundedIo.tryCall(timeout: Long, cancel: () -> Unit = {}, block: () -> T): Result<T> = try {
    Result.success(call(timeout, cancel, block))
} catch (expired: TimeoutCancellationException) {
    currentCoroutineContext().ensureActive()
    Result.failure(expired)
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    Result.failure(failure)
}
