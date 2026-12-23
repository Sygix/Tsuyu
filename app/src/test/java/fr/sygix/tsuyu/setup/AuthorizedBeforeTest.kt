/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.setup

import fr.sygix.tsuyu.persistence.KeyRefreshOutcome
import fr.sygix.tsuyu.persistence.RestartOutcome
import fr.sygix.tsuyu.persistence.RestartRecord
import fr.sygix.tsuyu.persistence.StoredPersistence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthorizedBeforeTest {
    @Test fun onlyRecordsWrittenAfterASuccessProveAnEarlierAuthorization() {
        assertTrue(StoredPersistence(enabled = true).authorizedBefore)
        assertEquals(
            setOf(KeyRefreshOutcome.CURRENT),
            KeyRefreshOutcome.entries.filter { StoredPersistence(keyRefresh = it).authorizedBefore }.toSet(),
        )
        assertEquals(
            setOf(RestartOutcome.RUNNING, RestartOutcome.RECOVERED),
            RestartOutcome.entries.filter { StoredPersistence(record = RestartRecord(outcome = it)).authorizedBefore }.toSet(),
        )
    }
}
