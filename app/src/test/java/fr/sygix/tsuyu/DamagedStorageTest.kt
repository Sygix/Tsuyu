/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.access.ConsentStorage
import fr.sygix.tsuyu.discovery.CatalogRepository
import fr.sygix.tsuyu.discovery.CatalogStore
import fr.sygix.tsuyu.persistence.PersistenceStore
import fr.sygix.tsuyu.persistence.StoredPersistence
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

internal const val SEPARATE_SANDBOX = "separate.sandbox.for.process.wide.stores"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], instrumentedPackages = [SEPARATE_SANDBOX])
class DamagedStorageTest {
    @get:Rule val folder = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun aDamagedFileRestartsFromEmptyAndRecordsTheLoss() = runTest {
        val consent = ConsentStorage(context)
        val persistence = PersistenceStore(context)
        val catalogs = CatalogStore(context)
        context.assertRestartsFromEmpty("persistence", StoredPersistence(lostBefore = true)) { persistence.read() }
        context.assertRestartsFromEmpty("discovery", listOf(CatalogRepository.official)) { catalogs.catalogs.first().map { it.repository } }
        context.assertRestartsFromEmpty("consent", "[]") { consent.read() }
        for ((setting, marker) in mapOf("persistence" to persistence.loss, "discovery" to catalogs.loss, "consent" to consent.loss)) {
            assertTrue(setting, marker.lost.first())
            assertEquals("$setting on disk", preferencesOf(lostKey to true), onDisk(setting))
            marker.clear()
            assertFalse(setting, marker.lost.first())
            assertEquals("$setting cleared on disk", preferencesOf(lostKey to false), onDisk(setting))
        }
        assertEquals(StoredPersistence(lostBefore = true), persistence.read())
    }

    private suspend fun TestScope.onDisk(setting: String): Preferences {
        val copy = context.preferencesDataStoreFile(setting).copyTo(folder.newFolder().resolve("copy.preferences_pb"))
        return PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { copy }).data.first()
    }
}

internal suspend fun Context.assertRestartsFromEmpty(setting: String, empty: Any, read: suspend () -> Any) {
    val damage = byteArrayOf(1, 2, 3, 4, 5)
    val file = preferencesDataStoreFile(setting)
    checkNotNull(file.parentFile).mkdirs()
    file.writeBytes(damage)
    assertEquals(setting, Result.success(empty), runCatching { read() })
    assertFalse("$setting file was not replaced", file.readBytes().contentEquals(damage))
}
