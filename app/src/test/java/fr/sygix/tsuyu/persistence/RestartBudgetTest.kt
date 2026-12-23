/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.persistence

import org.junit.Assert.*
import org.junit.Test

class RestartBudgetTest {
    @Test fun reschedulingAndProcessDeathDoNotResetAttemptsOrDeadline() {
        val first = requireNotNull(RestartBudget.reserve(RestartRecord(), "boot:1", 20000))
        assertEquals(1, first.attempts)
        val second = requireNotNull(RestartBudget.reserve(first.copy(outcome = RestartOutcome.ENDPOINT), "boot:1", 60000))
        assertEquals(20000L, second.started)
        assertEquals(2, second.attempts)
        assertEquals(260000L, RestartBudget.remaining(second, 60000))
        val third = requireNotNull(RestartBudget.reserve(second.copy(outcome = RestartOutcome.ENDPOINT), "boot:1", 90000))
        assertNull(RestartBudget.reserve(third.copy(outcome = RestartOutcome.ENDPOINT), "boot:1", 100000))
        assertNull(RestartBudget.reserve(first.copy(outcome = RestartOutcome.ENDPOINT), "boot:1", 320000))
        val next = requireNotNull(RestartBudget.reserve(third, "boot:2", 10000))
        assertEquals(1, next.attempts)
        assertEquals(10000L, next.started)
    }
    @Test fun successAndPermanentSetupFailuresStopAutomaticRetry() {
        for (outcome in listOf(RestartOutcome.RUNNING, RestartOutcome.SETUP, RestartOutcome.AUTHENTICATION, RestartOutcome.KEY, RestartOutcome.UNSUPPORTED, RestartOutcome.UNKNOWN)) {
            val record = RestartRecord("boot:1", 1000, 1, outcome)
            assertNull(RestartBudget.reserve(record, "boot:1", 2000))
        }
    }
}
