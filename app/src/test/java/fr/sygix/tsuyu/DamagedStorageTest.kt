/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import android.content.Context
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.access.ConsentStorage
import fr.sygix.tsuyu.discovery.CatalogRepository
import fr.sygix.tsuyu.discovery.CatalogStore
import fr.sygix.tsuyu.persistence.PersistenceStore
import fr.sygix.tsuyu.persistence.StoredPersistence
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

internal const val SEPARATE_SANDBOX = "separate.sandbox.for.process.wide.stores"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], instrumentedPackages = [SEPARATE_SANDBOX])
class DamagedStorageTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun aDamagedFileRestartsFromEmpty() = runBlocking {
        context.assertRestartsFromEmpty("persistence", StoredPersistence()) { PersistenceStore(context).read() }
        context.assertRestartsFromEmpty("discovery", listOf(CatalogRepository.official)) { CatalogStore(context).catalogs.first().map { it.repository } }
        context.assertRestartsFromEmpty("consent", "[]") { ConsentStorage(context).read() }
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
