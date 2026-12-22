/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class DataStoresTest {
    @get:Rule val temporary = TemporaryFolder()
    private val count = intPreferencesKey("count")

    private fun TestScope.open() = PreferenceDataStoreFactory.create(
        scope = backgroundScope, produceFile = { temporary.newFile("values.preferences_pb") },
    )

    @Test fun transactWritesAndReturnsTheValueOfItsBlock() = runTest {
        val data = open()
        assertEquals("stored", data.transact { value -> value[count] = 1; "stored" })
        assertEquals(preferencesOf(count to 1), data.data.first())
        assertNull(data.transact { value -> value[count] = 2; null })
        assertEquals(preferencesOf(count to 2), data.data.first())
    }

    @Test fun transactWritesNothingWhenItsBlockThrows() = runTest {
        val data = open()
        val outcome = runCatching { data.transact { value -> value[count] = 1; throw IOException("refused") } }
        assertTrue(outcome.exceptionOrNull() is IOException)
        assertEquals(emptyPreferences(), data.data.first())
    }
}
