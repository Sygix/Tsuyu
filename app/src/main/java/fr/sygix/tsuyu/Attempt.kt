/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException

internal inline fun <T> attempt(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (failure: Exception) {
    if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
    Result.failure(failure)
}
