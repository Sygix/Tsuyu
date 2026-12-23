/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import androidx.lifecycle.ViewModelStore
import fr.sygix.tsuyu.R
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
internal class AddSourceViewModelTest {
    private val saved = MemoryCatalog(official to document("one"), community to document("two"))
    private val requested = mutableListOf<CatalogRepository>()
    private var answer: suspend () -> CatalogDocument = { document("three") }
    private val store = ViewModelStore()

    @Test fun aRefusedSourceIsExplainedWithoutAskingGitHub() = model { model ->
        listOf(
            "https://github.com/account" to R.string.discovery_invalid,
            "sample/list/tree/main" to R.string.discovery_invalid,
            "" to R.string.discovery_invalid,
            community.id to R.string.discovery_duplicate,
        ).forEachIndexed { index, (input, error) ->
            model.input(input)
            model.confirm()
            runCurrent()
            assertEquals(input, AddSourceUi(input, error = error, refusals = index + 1), model.ui.value)
        }
        assertTrue(requested.isEmpty())
        assertEquals(2, saved.catalogs.value.size)
    }

    @Test fun aNinthCommunitySourceIsRefused() {
        repeat(maxCommunitySources - 1) { saved.put(CatalogRepository.parse("sample/list$it")!!, document()) }
        model { model ->
            model.input("sample/other")
            model.confirm()
            assertEquals(R.string.discovery_limit, model.ui.value.error)
            assertTrue(requested.isEmpty())
        }
    }

    @Test fun aFailureKeepsTheInputAndFocusesTheCheckSoItCanBeRepeated() = model { model ->
        answer = { throw CatalogException(CatalogProblem.NETWORK) }
        model.input("sample/other")
        model.confirm()
        runCurrent()
        assertEquals(AddSourceUi("sample/other", error = R.string.discovery_network, focus = AddSourceControl.CONFIRM, refusals = 1), model.ui.value)
        answer = { document("three") }
        model.confirm()
        runCurrent()
        assertTrue(model.ui.value.added)
        assertEquals("sample/other", saved.catalogs.value.last().repository.id)
    }

    @Test fun unreadableStorageIsReadAgainThenTheSourceIsAdded() {
        var reads = 0
        val failing = object : CatalogStorage by saved {
            override val catalogs = flow {
                if (++reads == 1) throw IOException()
                emitAll(saved.catalogs)
            }
        }
        model(failing) { model ->
            model.input("sample/other")
            model.confirm()
            assertEquals(AddSourceUi("sample/other", error = R.string.discovery_storage, focus = AddSourceControl.CONFIRM, refusals = 1), model.ui.value)
            assertTrue(requested.isEmpty())
            runCurrent()
            model.confirm()
            runCurrent()
            assertTrue(model.ui.value.added)
            assertEquals("sample/other", saved.catalogs.value.last().repository.id)
        }
    }

    @Test fun leavingDuringTheCheckAddsNothing() = model { model ->
        val pending = CompletableDeferred<CatalogDocument>()
        answer = { pending.await() }
        model.input("sample/other")
        model.confirm()
        runCurrent()
        model.input("sample/changed")
        assertEquals("sample/other", model.ui.value.input)
        store.clear()
        pending.complete(document("three"))
        runCurrent()
        assertEquals(2, saved.catalogs.value.size)
    }

    private fun model(storage: CatalogStorage = saved, verify: TestScope.(AddSourceViewModel) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val model = AddSourceViewModel(Catalogs(storage, { requested += it; answer() }, backgroundScope))
            store.put("add", model)
            runCurrent()
            verify(model)
        } finally {
            store.clear()
            Dispatchers.resetMain()
        }
    }
}
