/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
internal class CatalogsTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun cachedSourcesStayUsableOfflineAndAValidEmptyFeedReplacesOnlyItsOwnSnapshot() = runTest {
        val data = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { temporary.root.resolve("catalog.preferences_pb") })
        val store = CatalogStore(data)
        val first = document("one")
        val other = document("two")
        store.replace(official, requireNotNull(store.beginRefresh(official)), first.text, 100)
        store.add(community, other.text, 200)
        val answers = ArrayDeque<() -> CatalogDocument>(listOf(
            { throw CatalogException(CatalogProblem.NETWORK) },
            { first.text.replace("\"tools\"", "\"games\"").let { CatalogDocument(it, CatalogFeed.parse(it)) } },
            { document() },
        ))
        val requested = mutableListOf<CatalogRepository>()
        val catalogs = Catalogs(store, { requested += it; answers.removeFirst()() }, backgroundScope) { 300 }
        catalogs.open()
        catalogs.await { true }
        assertTrue(requested.isEmpty())

        for (problem in listOf(CatalogProblem.NETWORK, CatalogProblem.FEED)) {
            catalogs.refresh(official)
            catalogs.await { it.first().problem == problem && !it.first().loading }
            assertEquals(CatalogSnapshot(first.apps, 100), catalogs.sources().first().snapshot)
            assertEquals(CatalogSnapshot(first.apps, 100), store.catalogs.first().first().snapshot)
        }

        catalogs.refresh(official)
        catalogs.await { it.first().snapshot?.updatedAt == 300L && it.first().problem == null }
        assertEquals(listOf(CatalogSnapshot(emptyList(), 300), CatalogSnapshot(other.apps, 200)), store.catalogs.first().map { it.snapshot })
        assertEquals(listOf(official, official, official), requested)
    }

    @Test fun aRemovedSourceDiscardsItsLateAnswer() = runTest {
        val store = MemoryCatalog(official to document("one"), community to document("two"))
        val answer = CompletableDeferred<CatalogDocument>()
        val catalogs = Catalogs(store, { withContext(NonCancellable) { answer.await() } }, backgroundScope)
        catalogs.open()
        runCurrent()
        catalogs.refresh(community)
        runCurrent()
        assertTrue(catalogs.sources().last().loading)
        catalogs.remove(community)
        runCurrent()
        answer.complete(document("three"))
        runCurrent()
        assertEquals(listOf(official), catalogs.sources().map { it.repository })
        assertEquals(listOf(official), store.catalogs.value.map { it.repository })
    }

    @Test fun aSourceAddedAgainKeepsItsNewListAndCanBeRefreshed() = runTest {
        val data = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { temporary.root.resolve("again.preferences_pb") })
        val store = CatalogStore(data)
        store.replace(official, requireNotNull(store.beginRefresh(official)), document().text, 100)
        store.add(community, document("one").text, 110)
        val late = CompletableDeferred<CatalogDocument>()
        val requested = CompletableDeferred<Unit>()
        var answer: suspend () -> CatalogDocument = {
            requested.complete(Unit)
            withContext(NonCancellable) { late.await() }
        }
        val catalogs = Catalogs(store, { answer() }, backgroundScope) { 500 }
        catalogs.open()
        catalogs.await { true }
        catalogs.refresh(community)
        requested.await()
        catalogs.remove(community)
        catalogs.await { it.size == 1 }
        answer = { document("two") }
        assertEquals(AddCatalogResult.ADDED, catalogs.add(community))
        late.complete(document("three"))
        catalogs.await { it.size == 2 && !it.last().loading }
        assertEquals(CatalogSnapshot(document("two").apps, 500), store.catalogs.first().last().snapshot)
    }

    @Test fun aSourceIsAskedOnlyOnceAtATime() = runTest {
        var requests = 0
        val catalogs = Catalogs(MemoryCatalog(official to null), { requests++; awaitCancellation() }, backgroundScope)
        catalogs.open()
        runCurrent()
        catalogs.open()
        catalogs.refresh(official)
        catalogs.retry()
        runCurrent()
        assertEquals(1, requests)
    }

    @Test fun reopeningAsksAgainForAMissingListExceptRightAfterAGitHubLimit() = runTest {
        val minute = 60_000L
        listOf(
            Triple(CatalogProblem.NETWORK, 0L, 2),
            Triple(CatalogProblem.TIMEOUT, 0L, 2),
            Triple(CatalogProblem.RATE_LIMIT, 0L, 1),
            Triple(CatalogProblem.RATE_LIMIT, 59 * minute, 1),
            Triple(CatalogProblem.RATE_LIMIT, 60 * minute, 2),
            Triple(CatalogProblem.RATE_LIMIT, -minute, 2),
        ).forEach { (problem, later, expected) ->
            var now = 1_000 * minute
            var requests = 0
            val catalogs = Catalogs(MemoryCatalog(official to null), { requests++; throw CatalogException(problem) }, backgroundScope) { now }
            catalogs.open()
            runCurrent()
            now += later
            catalogs.open()
            runCurrent()
            assertEquals("$problem after $later", expected, requests)
            catalogs.retry()
            runCurrent()
            assertEquals("$problem after $later, retried", expected + 1, requests)
        }
    }

    @Test fun retryAsksOnlyForWhatFailedOrForEverySourceWhenNothingFailed() = runTest {
        val requested = mutableListOf<CatalogRepository>()
        var problem: CatalogProblem? = CatalogProblem.NETWORK
        val store = MemoryCatalog(official to document("one"), community to null)
        val catalogs = Catalogs(store, { requested += it; problem?.let { throw CatalogException(it) } ?: document() }, backgroundScope)
        catalogs.open()
        runCurrent()
        requested.clear()
        problem = null
        catalogs.retry()
        runCurrent()
        assertEquals(listOf(community), requested)
        requested.clear()
        catalogs.retry()
        runCurrent()
        assertEquals(listOf(official, community), requested)
    }

    @Test fun unreadableStorageIsReadAgainOnRetry() = runTest {
        val saved = MemoryCatalog(official to document("one"))
        var reads = 0
        val catalogs = Catalogs(object : CatalogStorage by saved {
            override val catalogs = flow {
                if (++reads == 1) throw IOException()
                emitAll(saved.catalogs)
            }
        }, { error("Unexpected fetch") }, backgroundScope)
        catalogs.open()
        runCurrent()
        assertEquals(CatalogsState.Unavailable, catalogs.state.value)
        catalogs.retry()
        runCurrent()
        assertEquals(document("one").apps, catalogs.sources().single().snapshot?.apps)
    }

    private fun Catalogs.sources() = (state.value as CatalogsState.Ready).sources
    private suspend fun Catalogs.await(reached: (List<CatalogSource>) -> Boolean) =
        state.first { it is CatalogsState.Ready && reached(it.sources) }
}
