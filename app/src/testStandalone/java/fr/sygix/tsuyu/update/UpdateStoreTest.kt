/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateStoreTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun anyStandaloneWriteClearsTheStoreCleanupMarker() = runTest {
        val data = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { folder.newFile("updates.preferences_pb") })
        val marker = booleanPreferencesKey("store_cleanup_done")
        data.edit { it[marker] = true }
        UpdateStore(data).update { it.copy(observed = 300299) }
        assertNull(data.data.first()[marker])
        assertEquals(300299L, UpdateStore(data).read().observed)
    }
}
