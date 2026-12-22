/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
internal class DiscoveryViewModelTest {
    @get:Rule val temporary = TemporaryFolder()
    private val official = CatalogRepository.official
    private val community = CatalogRepository.parse("sample/list")!!
    private val first = document("one")
    private val replacement = document("two")
    private val empty = document()

    @Test fun cachedSourcesStayUsableOfflineAndAValidEmptyFeedReplacesOnlyItsOwnSnapshot() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val file = temporary.root.resolve("catalog.preferences_pb")
        val data = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
        val store = CatalogStore(data)
        store.replace(official, requireNotNull(store.beginRefresh(official)), first.text, 100)
        store.add(community, replacement.text, 200)
        var problem: CatalogProblem? = CatalogProblem.NETWORK
        val requested = mutableListOf<CatalogRepository>()
        val model = DiscoveryViewModel(CatalogStore(data), { repo ->
            requested += repo
            when (val failure = problem) {
                CatalogProblem.FEED -> {
                    val invalid = first.text.replace("\"tools\"", "\"games\"")
                    CatalogDocument(invalid, CatalogFeed.parse(invalid))
                }
                null -> empty
                else -> throw CatalogException(failure)
            }
        }, clock = { 300 })
        try {
            val ui = model.ui
            ui.first { !it.reading }
            assertTrue(requested.isEmpty())
            assertEquals(first.apps, ui.value.sources.first().snapshot?.apps)
            assertEquals(CatalogCategory.TOOLS, ui.value.sources.first().snapshot?.apps?.single()?.category)
            assertEquals(CatalogCategory.PERSONALIZATION, ui.value.sources.last().snapshot?.apps?.single()?.category)

            model.refresh(official)
            runCurrent()
            assertEquals(CatalogProblem.NETWORK, ui.value.sources.first().problem)
            assertEquals(CatalogSnapshot(first.apps, 100), ui.value.sources.first().snapshot)
            assertEquals(CatalogSnapshot(first.apps, 100), store.read().first().snapshot)

            problem = CatalogProblem.FEED
            model.refresh(official)
            runCurrent()
            assertEquals(CatalogProblem.FEED, ui.value.sources.first().problem)
            assertEquals(CatalogSnapshot(first.apps, 100), store.read().first().snapshot)

            problem = null
            model.refresh(official)
            ui.first { it.sources.first().snapshot?.updatedAt == 300L }
            assertEquals(CatalogSnapshot(emptyList(), 300), store.read().first().snapshot)
            assertEquals(CatalogSnapshot(replacement.apps, 200), store.read().last().snapshot)
            assertNull(ui.value.sources.first().problem)
            assertEquals(listOf(official, official, official), requested)
        } finally {
            model.close()
            Dispatchers.resetMain()
        }
    }

    @Test fun removingACommunitySourceDiscardsItsLateRefreshAndBackWithoutConfirmDoesNotFetch() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = MemoryCatalog(mutableMapOf(official to first, community to replacement))
        val requested = mutableListOf<CatalogRepository>()
        val result = CompletableDeferred<CatalogDocument>()
        val model = DiscoveryViewModel(store, { repo ->
            requested += repo
            withContext(NonCancellable) { result.await() }
        })
        try {
            runCurrent()
            model.openSources()
            model.openAdd()
            model.setInput("sample/other")
            model.back()
            runCurrent()
            assertTrue(requested.isEmpty())
            model.openSource(community)
            model.refresh(community)
            runCurrent()
            assertEquals(listOf(community), requested)
            assertTrue(model.ui.value.sources.last().loading)
            model.remove(community)
            runCurrent()
            result.complete(first)
            runCurrent()
            assertEquals(listOf(official), model.ui.value.sources.map { it.repository })
            assertEquals(listOf(official), store.read().map { it.repository })
            assertEquals(DiscoveryPage.Sources, model.ui.value.page)
            assertEquals("discovery-add", model.ui.value.focus)
        } finally {
            result.cancel()
            model.close()
            Dispatchers.resetMain()
        }
    }

    @Test fun invalidAddChangesNothingAndDisappearingDetailReturnsToNextEntry() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val previous = document("one", "two", "three")
        val store = MemoryCatalog(mutableMapOf(official to previous))
        val requested = mutableListOf<CatalogRepository>()
        val model = DiscoveryViewModel(store, { repo ->
            requested += repo
            if (repo == official) document("one", "three") else throw CatalogException(CatalogProblem.FEED)
        })
        try {
            runCurrent()
            val source = model.ui.value.sources.first()
            model.openDetails(source.entries[1])
            model.refresh(official)
            runCurrent()
            assertEquals(DiscoveryPage.List, model.ui.value.page)
            assertEquals(source.entries[2].id, model.ui.value.focus)
            model.openSources()
            model.openAdd()
            model.setInput("sample/list/tree/main")
            model.confirm()
            runCurrent()
            assertEquals(DiscoveryIssue.INVALID, model.ui.value.issue)
            assertEquals(listOf(official), requested)
            model.setInput("sample/list")
            model.confirm()
            runCurrent()
            assertEquals(CatalogProblem.FEED, model.ui.value.problem)
            assertEquals(listOf(official), store.read().map { it.repository })
        } finally {
            model.close()
            Dispatchers.resetMain()
        }
    }

    @Test fun aLateRefreshInAnotherTaskCannotRestoreAnOldRegistration() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val file = temporary.root.resolve("shared.preferences_pb")
        val data = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
        val store = CatalogStore(data)
        store.replace(official, requireNotNull(store.beginRefresh(official)), empty.text, 100)
        store.add(community, first.text, 110)
        val pending = CompletableDeferred<CatalogDocument>()
        val requested = CompletableDeferred<Unit>()
        val staleWrite = CompletableDeferred<Boolean>()
        val firstTaskStore = object : CatalogStorage by CatalogStore(data) {
            override suspend fun replace(repository: CatalogRepository, token: Long, text: String, updatedAt: Long) =
                store.replace(repository, token, text, updatedAt).also { staleWrite.complete(it) }
        }
        val original = DiscoveryViewModel(firstTaskStore, {
            requested.complete(Unit)
            pending.await()
        })
        val other = DiscoveryViewModel(CatalogStore(data), { replacement }, clock = { 500 })
        try {
            original.ui.first { !it.reading }
            other.ui.first { !it.reading }
            original.refresh(community)
            requested.await()
            original.openDetails(original.ui.value.sources.last().entries.single())
            other.remove(community)
            other.ui.first { it.sources.size == 1 }
            original.ui.first { it.page == DiscoveryPage.List && it.sources.size == 1 }
            assertEquals(listOf(official), store.read().map { it.repository })
            other.openSources()
            other.openAdd()
            other.setInput(community.id)
            other.confirm()
            other.ui.first { it.sources.size == 2 }
            original.ui.first { it.sources.last().snapshot?.updatedAt == 500L }
            pending.complete(first)
            assertFalse(staleWrite.await())
            runCurrent()
            assertEquals(CatalogSnapshot(replacement.apps, 500), store.read().last().snapshot)
            assertEquals(CatalogSnapshot(replacement.apps, 500), original.ui.value.sources.last().snapshot)
        } finally {
            original.close()
            other.close()
            Dispatchers.resetMain()
        }
    }

    @Test fun freshModelRestoresExternalReturnAndFallsBackToNextExistingEntry() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val previous = document("one", "two", "three", "four")
        val original = DiscoveryViewModel(MemoryCatalog(mutableMapOf(official to previous)), { error("Unexpected fetch") })
        runCurrent()
        original.openDetails(original.ui.value.sources.first().entries[1])
        val saved = requireNotNull(original.rememberExternal(previous.apps[1]))
        original.close()
        val current = DiscoveryViewModel(MemoryCatalog(mutableMapOf(official to previous)), { error("Unexpected fetch") }, saved)
        val removed = DiscoveryViewModel(
            MemoryCatalog(mutableMapOf(official to document("one", "four")), uncached = community),
            { repository ->
                assertEquals(community, repository)
                awaitCancellation()
            },
            saved,
        )
        try {
            runCurrent()
            assertEquals("discovery-open", current.ui.value.focus)
            assertEquals(previous.apps[1], (current.ui.value.page as DiscoveryPage.Details).entry.app)
            assertEquals(DiscoveryPage.List, removed.ui.value.page)
            assertEquals(removed.ui.value.sources.first().entries[1].id, removed.ui.value.focus)
            assertTrue(removed.ui.value.sources.last().loading)
        } finally {
            current.close()
            removed.close()
            Dispatchers.resetMain()
        }
    }

    @Test fun confirmRetriesUnavailableStorageThenAddsTheKeptInput() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val saved = MemoryCatalog(mutableMapOf(official to first))
        var reads = 0
        val requested = mutableListOf<CatalogRepository>()
        val model = DiscoveryViewModel(object : CatalogStorage by saved {
            override val catalogs = flow {
                if (++reads == 1) throw IOException()
                emitAll(saved.catalogs)
            }
        }, { repo -> replacement.also { requested += repo } })
        try {
            runCurrent()
            assertTrue(model.ui.value.storageUnavailable)
            model.openSources()
            model.openAdd()
            model.setInput(community.id)
            model.confirm()
            runCurrent()
            assertEquals(2, reads)
            assertTrue(requested.isEmpty())
            assertFalse(model.ui.value.storageUnavailable)
            assertEquals(DiscoveryPage.Add, model.ui.value.page)
            assertEquals(community.id, model.ui.value.input)
            model.confirm()
            runCurrent()
            assertEquals(2, reads)
            assertEquals(listOf(community), requested)
            assertEquals(DiscoveryPage.Sources, model.ui.value.page)
            assertEquals(listOf(official, community), model.ui.value.sources.map { it.repository })
        } finally {
            model.close()
            Dispatchers.resetMain()
        }
    }

    @Test fun identitySeenBelongsToTheCurrentDetailsAndResetsWithThePageOrEntry() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val changed = first.text.replace("https://example.org/one", "https://other.example/one")
        val store = MemoryCatalog(mutableMapOf(official to document("one", "two")))
        val model = DiscoveryViewModel(store, { error("Unexpected fetch") })
        try {
            runCurrent()
            val (one, two) = model.ui.value.sources.first().entries
            model.identityVisible(one)
            assertFalse(model.ui.value.identitySeen)
            model.openDetails(one)
            assertFalse(model.ui.value.identitySeen)
            model.identityVisible(two)
            assertFalse(model.ui.value.identitySeen)
            model.identityVisible(one)
            assertTrue(model.ui.value.identitySeen)

            model.openFailed()
            model.externalReturned()
            model.openDetails(one)
            store.catalogs.value = store.catalogs.value.map { it.copy(snapshot = it.snapshot?.copy(updatedAt = 200)) }
            runCurrent()
            assertTrue(model.ui.value.identitySeen)

            model.openQr(one)
            assertFalse(model.ui.value.identitySeen)
            model.identityVisible(one)
            assertFalse(model.ui.value.identitySeen)
            model.back()
            assertEquals(DiscoveryPage.Details(one), model.ui.value.page)
            assertFalse(model.ui.value.identitySeen)

            model.identityVisible(one)
            model.back()
            assertFalse(model.ui.value.identitySeen)
            model.openDetails(one)
            assertFalse(model.ui.value.identitySeen)

            model.identityVisible(one)
            store.replace(official, 1, changed, 300)
            runCurrent()
            val replaced = (model.ui.value.page as DiscoveryPage.Details).entry
            assertEquals(one.id, replaced.id)
            assertNotEquals(one, replaced)
            assertFalse(model.ui.value.identitySeen)
            model.identityVisible(one)
            assertFalse(model.ui.value.identitySeen)

            model.identityVisible(replaced)
            assertTrue(model.ui.value.identitySeen)
            model.identityDisposed()
            assertFalse(model.ui.value.identitySeen)
        } finally {
            model.close()
            Dispatchers.resetMain()
        }
    }

    private class MemoryCatalog(
        private val documents: MutableMap<CatalogRepository, CatalogDocument>,
        private val uncached: CatalogRepository? = null,
    ) : CatalogStorage {
        override val catalogs = MutableStateFlow(snapshots())
        override suspend fun beginRefresh(repository: CatalogRepository) = 1L
        override suspend fun replace(repository: CatalogRepository, token: Long, text: String, updatedAt: Long): Boolean {
            documents[repository] = CatalogDocument(text, CatalogFeed.parse(text))
            catalogs.value = snapshots()
            return true
        }
        override suspend fun add(repository: CatalogRepository, text: String, updatedAt: Long): AddCatalogResult {
            documents[repository] = CatalogDocument(text, CatalogFeed.parse(text))
            catalogs.value = snapshots()
            return AddCatalogResult.ADDED
        }
        override suspend fun remove(repository: CatalogRepository) {
            documents.remove(repository)
            catalogs.value = snapshots()
        }
        private fun snapshots() = documents.map { (repo, document) -> SavedCatalog(repo, CatalogSnapshot(document.apps, 100)) } +
            listOfNotNull(uncached?.let { SavedCatalog(it, null) })
    }

    private fun document(vararg ids: String): CatalogDocument {
        val records = ids.joinToString(",") {
            val category = if (it == "two") "personalization" else "tools"
            """{"packageName":"org.example.$it","name":"App $it","summary":"An app for Android TV.","url":"https://example.org/$it","category":"$category"}"""
        }
        val text = """{"schemaVersion":1,"apps":[$records]}"""
        return CatalogDocument(text, CatalogFeed.parse(text))
    }

    private suspend fun DiscoveryViewModel.close() {
        viewModelScope.coroutineContext[Job]?.cancelAndJoin()
    }
}
