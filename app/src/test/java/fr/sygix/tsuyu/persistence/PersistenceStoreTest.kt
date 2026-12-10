/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.persistence

import androidx.datastore.preferences.core.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PersistenceStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    @Test fun refreshWarningSurvivesReloadAndOnlyAnExplicitAuthenticationClearsIt() = runTest {
        val data = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { temporary.newFile("key.preferences_pb") })
        val store = PersistenceStore(data)
        store.enable()
        store.keyRefreshed(KeyRefreshOutcome.AUTHORIZATION_REQUIRED)
        assertEquals(KeyRefreshOutcome.AUTHORIZATION_REQUIRED, PersistenceStore(data).read().keyRefresh)
        val boot = requireNotNull(store.reserve("boot:1", 1000))
        store.complete(boot, RestartOutcome.RUNNING)
        store.recovered()
        assertEquals(KeyRefreshOutcome.AUTHORIZATION_REQUIRED, store.read().keyRefresh)
        store.keyRefreshed(KeyRefreshOutcome.CURRENT)
        assertEquals(KeyRefreshOutcome.CURRENT, store.read().keyRefresh)
    }
    @Test fun disablingStopsFutureRestartsAndClearsTheKeyWarningAcrossReload() = runTest {
        val data = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { temporary.newFile("disable.preferences_pb") })
        val store = PersistenceStore(data)
        store.enable()
        store.keyRefreshed(KeyRefreshOutcome.FAILED)
        store.disable()
        val reloaded = PersistenceStore(data)
        assertFalse(reloaded.read().enabled)
        assertEquals(KeyRefreshOutcome.NONE, reloaded.read().keyRefresh)
        assertNull(reloaded.reserve("boot:3", 1000))
    }

    @Test fun realStorageAndFakePreserveIndependentBudgetsAcrossManualRecovery() = runTest {
        val data = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { temporary.newFile("state.preferences_pb") })
        for (store in listOf(PersistenceStore(data), FakePersistenceStorage())) {
            store.enable()
            val boot = requireNotNull(store.reserve("boot:2", 1000))
            store.complete(boot, RestartOutcome.ENDPOINT)
            val update = requireNotNull(store.reserve("update:2:99", 2000))
            store.complete(update, RestartOutcome.RUNNING)
            store.recovered()
            assertEquals(RestartOutcome.RECOVERED, store.read().record.outcome)
            assertEquals(RestartOutcome.ENDPOINT, store.readEvent("boot:2").record.outcome)
            assertEquals(RestartOutcome.RUNNING, store.readEvent("update:2:99").record.outcome)
            val retry = requireNotNull(store.reserve("boot:2", 3000))
            assertEquals(2, retry.attempts)
            store.complete(boot, RestartOutcome.RUNNING)
            assertEquals(RestartOutcome.ATTEMPT, store.readEvent("boot:2").record.outcome)
            store.complete(retry, RestartOutcome.EXHAUSTED)
            assertNull(store.reserve("boot:2", 4000))
            assertEquals(1, store.reserve("boot:3", 100)?.attempts)
        }
    }

    @Test fun legacyDuplicatedRecordsMigrateWithoutLosingRecoveryOrBudgets() = runTest {
        val data = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { temporary.newFile("legacy.preferences_pb") })
        data.edit { value ->
            value[booleanPreferencesKey("enabled")] = true
            value[stringPreferencesKey("event")] = "boot:2"
            value[longPreferencesKey("started")] = 1000
            value[intPreferencesKey("attempts")] = 3
            value[stringPreferencesKey("outcome")] = "RECOVERED"
            value[stringPreferencesKey("ledger")] = """{"boot:2":{"started":1000,"attempts":3,"outcome":"EXHAUSTED"}}"""
        }
        val store = PersistenceStore(data)
        assertFalse(store.read().paused)
        assertEquals(0L, store.read().generation)
        assertEquals(RestartOutcome.RECOVERED, store.read().record.outcome)
        assertEquals(RestartOutcome.EXHAUSTED, store.readEvent("boot:2").record.outcome)
        store.enable()
        assertEquals(setOf("enabled", "event", "ledger"), data.data.first().asMap().keys.map { it.name }.toSet())
        assertEquals(RestartOutcome.RECOVERED, store.read().record.outcome)
        assertNull(store.reserve("boot:2", 2000))
    }

    @Test fun pauseIsDurableAndIndependentFromPreferencesAndBackgroundRecords() = runTest {
        val data = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { temporary.newFile("manual-stop.preferences_pb") })
        val store = PersistenceStore(data)
        store.enable()
        store.keyRefreshed(KeyRefreshOutcome.CURRENT)
        store.pause()
        store.pause()
        val replacement = PersistenceStore(data)
        assertEquals(1L, replacement.read().generation)
        assertTrue(replacement.read().enabled)
        assertTrue(replacement.read().paused)
        assertEquals(KeyRefreshOutcome.CURRENT, replacement.read().keyRefresh)
        assertNull(replacement.reserve("update:2:99", 100))
        replacement.disable()
        replacement.enable()
        assertTrue(replacement.read().paused)
        assertFalse(replacement.resume { false })
        assertTrue(replacement.read().paused)
        assertTrue(replacement.resume { true })
        assertFalse(store.read().paused)
        assertEquals(1L, store.read().generation)
    }
}
