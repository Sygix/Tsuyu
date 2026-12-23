/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
internal class DiscoverViewModelTest {
    @Test fun movingInTheListPublishesNothingAndTheNextListKeepsTheApp() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            val answer = CompletableDeferred<CatalogDocument>()
            val catalogs = Catalogs(MemoryCatalog(official to document("one", "two", "three")), { answer.await() }, backgroundScope)
            val model = DiscoverViewModel(catalogs).also { store.put("discover", it) }
            runCurrent()
            val shown = model.ui.value
            listOf("one", "two", "three", "two").forEach { model.focused(DiscoverFocus.Entry(official.entry(it))) }
            assertSame(shown, model.ui.value)
            catalogs.refresh(official)
            answer.complete(document("four", "two"))
            runCurrent()
            assertEquals(DiscoverFocus.Entry(official.entry("two")), model.ui.value.focus)
        } finally {
            store.clear()
            Dispatchers.resetMain()
        }
    }
}
