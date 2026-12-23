/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.lifecycle.ViewModelStore
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.URI

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
internal class DiscoveryDestinationTest {
    private val store = ViewModelStore()
    private val apps = listOf("one", "two").map {
        CatalogApp("org.example.$it", "App $it", "An app.", URI("https://example.org/$it"), CatalogCategory.TOOLS)
    }

    private fun details(verify: suspend TestScope.(DiscoveryViewModel, CatalogEntry) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val model = DiscoveryViewModel(object : CatalogStorage {
                override val catalogs = MutableStateFlow(listOf(SavedCatalog(CatalogRepository.official, CatalogSnapshot(apps, 100))))
                override suspend fun beginRefresh(repository: CatalogRepository) = error("Unexpected refresh")
                override suspend fun replace(repository: CatalogRepository, token: Long, text: String, updatedAt: Long) =
                    error("Unexpected write")
                override suspend fun add(repository: CatalogRepository, text: String, updatedAt: Long) = error("Unexpected write")
                override suspend fun remove(repository: CatalogRepository) = error("Unexpected write")
            }, { error("Unexpected fetch") })
            store.put("discovery", model)
            runCurrent()
            val entry = model.ui.value.sources.single().entries.last()
            model.openDetails(entry)
            verify(model, entry)
        } finally {
            store.clear()
            Dispatchers.resetMain()
        }
    }

    @Test fun theQrCodeHoldsThePageOfTheOpenEntry() = details { model, entry ->
        model.openQr(entry)
        val bitmap = requireNotNull(model.ui.first { it.qr != null || it.issue != null }.qr)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
        assertEquals("https://example.org/two", QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text)
    }

    @Test fun anEntryOpensItsPageOutsideTsuyu() {
        val launches = mutableListOf<Intent>()
        assertTrue(openCatalogPage(apps.last()) { launches += it })
        val intent = launches.single()
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://example.org/two", intent.dataString)
        assertEquals(setOf(Intent.CATEGORY_BROWSABLE), intent.categories)
    }

    @Test fun aPageThatCannotOpenKeepsTheDetailsAndLeadsToTheQrCode() = details { model, entry ->
        for (failure in listOf(ActivityNotFoundException(), SecurityException())) {
            assertFalse("$failure", openCatalogPage(entry.app) { throw failure })
        }
        model.openFailed()
        val ui = model.ui.value
        assertEquals(DiscoveryPage.Details(entry), ui.page)
        assertEquals(DiscoveryIssue.OPEN, ui.issue)
        assertEquals("discovery-show-qr", ui.focus)
    }
}
