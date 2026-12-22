/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import android.content.Context
import android.os.Bundle
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.access.AccessViewModel
import fr.sygix.tsuyu.diagnostics.DiagnosticsPresentation
import fr.sygix.tsuyu.diagnostics.DiagnosticsUi
import fr.sygix.tsuyu.diagnostics.DiagnosticsViewModel
import fr.sygix.tsuyu.discovery.AddCatalogResult
import fr.sygix.tsuyu.discovery.CatalogFeed
import fr.sygix.tsuyu.discovery.CatalogRepository
import fr.sygix.tsuyu.discovery.CatalogSnapshot
import fr.sygix.tsuyu.discovery.CatalogStorage
import fr.sygix.tsuyu.discovery.DiscoveryPage
import fr.sygix.tsuyu.discovery.DiscoveryViewModel
import fr.sygix.tsuyu.discovery.SavedCatalog
import fr.sygix.tsuyu.ipc.ClientDiagnostic
import fr.sygix.tsuyu.ipc.DiagnosticAttachment
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.DiagnosticDelivery
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsSnapshot
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.persistence.PersistenceViewModel
import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartState
import fr.sygix.tsuyu.start.TestServerStub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FocusCharacterizationTest {
    private val store = ViewModelStore()
    private val direct = object : BoundedIo() {
        override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T = block()
    }

    @Before fun setMain() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun resetMain() {
        store.clear()
        Dispatchers.resetMain()
    }

    @Test fun homeKeepsAPresentControlAndOtherwiseTakesTheFirstOne() {
        fun focus(wanted: String, phase: Phase = Phase.STOPPED, caller: String? = null, updates: Boolean = true) =
            HomeViewModel.present(StartState(phase), Screen.HOME, wanted, caller, updates).focus
        assertEquals("action-main", focus("action-main"))
        assertEquals("action-discovery", focus("action-discovery"))
        assertEquals("action-language", focus("action-language"))
        assertEquals("action-updates", focus("action-updates"))
        assertEquals("action-main", focus("action-updates", updates = false))
        assertEquals("action-main", focus("action-stop", Phase.RUNNING))
        assertEquals("action-return", focus("action-stop", Phase.RUNNING, caller = "Client"))
        assertEquals("action-cancel", focus("action-main", Phase.AUTHORIZING))
        assertEquals("action-main", focus("unknown"))
    }

    @Test fun persistenceKeepsAPresentControlAndOtherwiseTakesTheFirstOne() {
        fun focus(wanted: String?, enabled: Boolean = true, paused: Boolean = false, phase: Phase = Phase.STOPPED) =
            PersistenceViewModel.present(PersistenceUi(loading = false, enabled = enabled), false, wanted, StartState(phase), paused).focus
        assertEquals("persistence-disable", focus("persistence-disable"))
        assertEquals("persistence-back", focus("persistence-back"))
        assertEquals("persistence-enable", focus("persistence-disable", enabled = false))
        assertEquals("persistence-enable", focus("persistence-renew"))
        assertEquals("persistence-resume-home", focus("persistence-expiry", paused = true))
        assertEquals("persistence-cancel", focus("persistence-back", phase = Phase.AUTHORIZING))
        assertEquals("persistence-enable", focus("unknown"))
        assertEquals("persistence-enable", focus(null))
    }

    @Test fun accessMovesToTheNextThenPreviousRowAndLeavesAnExhaustedListForReturn() {
        assertEquals(2, access(2, listOf(1, 2, 3), listOf(1, 2, 3)))
        assertEquals(2, access(2, listOf(1, 2, 3), listOf(2)))
        assertEquals(3, access(2, listOf(1, 2, 3), listOf(1, 3)))
        assertEquals(4, access(2, listOf(1, 2, 3, 4), listOf(1, 4)))
        assertEquals(2, access(1, listOf(1, 2, 3), listOf(2, 3)))
        assertEquals(2, access(3, listOf(1, 2, 3), listOf(1, 2)))
        assertEquals(1, access(3, listOf(1, 2, 3), listOf(1)))
        assertEquals(1, access(9, listOf(1, 2, 3), listOf(1, 3)))
        assertEquals(2, access(9, listOf(1), listOf(2, 3)))
        assertEquals(3, access(1, listOf(1, 3), listOf(2, 3)))
        assertNull(access(2, listOf(1, 2, 3), emptyList()))
        assertNull(access(2, listOf(1, 2), listOf(3, 4)))
        assertNull(access(9, listOf(1, 2), emptyList()))
        assertEquals(1, access(null, emptyList(), listOf(1, 2)))
        assertNull(access(null, emptyList(), emptyList()))
    }

    private fun access(wanted: Int?, before: List<Int>, after: List<Int>): Int? {
        var result: Int? = null
        runTest {
            var uids = before
            val server = object : TestServerStub() {
                override fun getUid() = 2000
                override fun isReady() = true
                override fun exit() = Unit
                override fun getAccess() = Bundle().apply {
                    putIntArray("uids", uids.toIntArray())
                    uids.forEach { putStringArrayList(it.toString(), arrayListOf("client.$it")) }
                }
            }
            val model = AccessViewModel(ApplicationProvider.getApplicationContext<Context>(), { server }, null, direct)
            store.put("access", model)
            advanceUntilIdle()
            assertEquals(before, model.ui.value.rows.map { it.uid })
            if (wanted != null) model.focused(wanted)
            uids = after
            model.refresh()
            advanceUntilIdle()
            val ui = model.ui.value
            assertEquals(after, ui.rows.map { it.uid })
            assertEquals(wanted != null && ui.focus == null, ui.returnFocused)
            assertEquals(ui.focus?.let { "revoke-$it" } ?: "access-back", ui.presentation.focus)
            result = ui.focus
        }
        return result
    }

    @Test fun diagnosticsMovesToTheNextThenPreviousRowAndKeepsItsActions() {
        assertEquals("b", diagnostics("b", listOf("a", "b", "c"), listOf("a", "b", "c")))
        assertEquals("b", diagnostics("b", listOf("a", "b", "c"), listOf("b")))
        assertEquals("c", diagnostics("b", listOf("a", "b", "c"), listOf("a", "c")))
        assertEquals("d", diagnostics("b", listOf("a", "b", "c", "d"), listOf("a", "d")))
        assertEquals("b", diagnostics("a", listOf("a", "b", "c"), listOf("b", "c")))
        assertEquals("b", diagnostics("c", listOf("a", "b", "c"), listOf("a", "b")))
        assertEquals("a", diagnostics("c", listOf("a", "b", "c"), listOf("a")))
        assertEquals("a", diagnostics("unknown", listOf("a", "b"), listOf("a", "b")))
        assertEquals("c", diagnostics("unknown", listOf("a"), listOf("c", "d")))
        assertEquals(DiagnosticsUi.REFRESH, diagnostics("b", listOf("a", "b", "c"), emptyList()))
        assertEquals(DiagnosticsUi.REFRESH, diagnostics("b", listOf("a", "b"), listOf("c", "d")))
        assertEquals(DiagnosticsUi.REFRESH, diagnostics("unknown", listOf("a"), emptyList()))
        assertEquals("a", diagnostics(null, emptyList(), listOf("a", "b")))
        assertEquals(DiagnosticsUi.REFRESH, diagnostics(null, emptyList(), emptyList()))
        for (action in listOf(DiagnosticsUi.REFRESH, DiagnosticsUi.BACK)) {
            assertEquals(action, diagnostics(action, listOf("a", "b"), listOf("b")))
            assertEquals(action, diagnostics(action, listOf("a"), emptyList()))
            assertEquals(action, diagnostics(action, emptyList(), listOf("a")))
        }
    }

    private fun diagnostics(wanted: String?, before: List<String>, after: List<String>): String? {
        var result: String? = null
        runTest {
            var ids = before
            val server = object : TestServerStub() {
                override fun getUid() = 2000
                override fun isReady() = true
                override fun exit() = Unit
                override fun getClientDiagnostics(): ITsuyuDiagnosticsSnapshot {
                    val rows = ids
                    return object : ITsuyuDiagnosticsSnapshot.Stub() {
                        override fun getPage(offset: Int) = Bundle().apply {
                            putInt("total", rows.size)
                            rows.getOrNull(offset)?.let {
                                putBundle("0", ClientDiagnostic(it, it, DiagnosticDelivery.UNKNOWN, DiagnosticAttachment.UNCONFIRMED, DiagnosticConsent.ALLOWED).toBundle())
                            }
                        }
                    }
                }
            }
            val model = DiagnosticsViewModel(MutableStateFlow<ITsuyuServer?>(server), { it }, direct)
            val shown = launch { model.observe() }
            runCurrent()
            assertEquals(before, model.ui.value.apps.map { it.id })
            if (wanted != null) model.focused(wanted)
            ids = after
            model.refresh()
            runCurrent()
            val ui = model.ui.value
            assertEquals(after, ui.apps.map { it.id })
            val visible = if (ui.focus == DiagnosticsUi.BACK && after.isNotEmpty()) after.first() else ui.focus
            assertEquals(visible, DiagnosticsPresentation.from(ui).initialFocus)
            result = ui.focus
            shown.cancelAndJoin()
        }
        return result
    }

    @Test fun discoveryMovesToTheNextThenPreviousEntryAndOtherwiseToTheMainAction() {
        val refresh = "discovery-refresh-${official.id}"
        assertEquals(entry("b"), discovery("b", listOf("a", "b", "c"), listOf("a", "c", "b")))
        assertEquals(entry("c"), discovery("b", listOf("a", "b", "c"), listOf("a", "c")))
        assertEquals(entry("d"), discovery("b", listOf("a", "b", "c", "d"), listOf("a", "d")))
        assertEquals(entry("b"), discovery("a", listOf("a", "b", "c"), listOf("b", "c")))
        assertEquals(entry("b"), discovery("c", listOf("a", "b", "c"), listOf("a", "b")))
        assertEquals(entry("a"), discovery("c", listOf("a", "b", "c"), listOf("a")))
        assertEquals(refresh, discovery("b", listOf("a", "b", "c"), emptyList()))
        assertEquals(entry("c"), discovery("b", listOf("a", "b"), listOf("c", "d")))
    }

    private fun discovery(wanted: String, before: List<String>, after: List<String>): String {
        val list = discoveryModel(before) { model, storage ->
            model.listFocused(entry(wanted))
            storage.show(after)
        }
        val details = discoveryModel(before) { model, storage ->
            model.openDetails(model.ui.value.sources.first().entries.single { it.id == entry(wanted) })
            storage.show(after)
        }
        if (wanted in after) {
            assertEquals(0, list.focusChanges)
            assertTrue(details.model.ui.value.page is DiscoveryPage.Details)
            return entry(wanted)
        }
        assertEquals(1, list.focusChanges)
        assertEquals(DiscoveryPage.List, details.model.ui.value.page)
        assertEquals(list.model.ui.value.focus, details.model.ui.value.focus)
        return list.model.ui.value.focus
    }

    @Test fun discoveryLeavesFocusAloneUnlessTheFocusedEntryDisappeared() {
        for (id in listOf("discovery-manage", "unknown")) {
            val shown = discoveryModel(listOf("a", "b")) { model, storage ->
                model.listFocused(id)
                storage.show(listOf("b"))
            }
            assertEquals(entry("a"), shown.model.ui.value.focus)
            assertEquals(0, shown.focusChanges)
        }
        val otherPage = discoveryModel(listOf("a", "b")) { model, storage ->
            model.listFocused(entry("a"))
            model.openSources()
            storage.show(listOf("b"))
        }
        assertEquals(DiscoveryPage.Sources, otherPage.model.ui.value.page)
        assertEquals("discovery-add", otherPage.model.ui.value.focus)
    }

    @Test fun discoveryWithoutARememberedEntryFollowsTheMainAction() {
        val changed = discoveryModel(listOf("a", "b")) { _, storage -> storage.show(listOf("b", "c")) }
        assertEquals(entry("b"), changed.model.ui.value.focus)
        assertEquals(1, changed.focusChanges)
        val filled = discoveryModel(emptyList()) { _, storage -> storage.show(listOf("a")) }
        assertEquals(entry("a"), filled.model.ui.value.focus)
        val emptied = discoveryModel(listOf("a")) { _, storage -> storage.show(emptyList()) }
        assertEquals("discovery-refresh-${official.id}", emptied.model.ui.value.focus)
    }

    @Test fun discoveryCrossesIntoTheNeighbouringSource() {
        val next = discoveryModel(listOf("a", "b"), listOf("c")) { model, storage ->
            model.listFocused(entry("b"))
            storage.show(listOf("a"), listOf("c"))
        }
        assertEquals(entry("c", community), next.model.ui.value.focus)
        val previous = discoveryModel(listOf("a", "b"), listOf("c")) { model, storage ->
            model.listFocused(entry("c", community))
            storage.show(listOf("a", "b"))
        }
        assertEquals(entry("b"), previous.model.ui.value.focus)
    }

    private val official = CatalogRepository.official
    private val community = CatalogRepository.parse("sample/list")!!
    private fun entry(name: String, repository: CatalogRepository = official) = "discovery-entry-${repository.id}/org.example.$name"

    private class Shown(val model: DiscoveryViewModel, val focusChanges: Int)

    private fun discoveryModel(vararg before: List<String>, change: (DiscoveryViewModel, Storage) -> Unit): Shown {
        lateinit var shown: Shown
        runTest {
            val storage = Storage(listOf(official, community)).apply { show(*before) }
            val model = DiscoveryViewModel(storage, { error("Unexpected fetch") })
            store.put("discovery", model)
            advanceUntilIdle()
            val catalogs = storage.catalogs.value
            change(model, storage)
            assertNotEquals(catalogs, storage.catalogs.value)
            val revision = model.ui.value.focusRevision
            advanceUntilIdle()
            shown = Shown(model, model.ui.value.focusRevision - revision)
        }
        return shown
    }

    private class Storage(private val repositories: List<CatalogRepository>) : CatalogStorage {
        override val catalogs = MutableStateFlow(emptyList<SavedCatalog>())
        fun show(vararg names: List<String>) {
            catalogs.value = names.mapIndexed { index, apps -> SavedCatalog(repositories[index], CatalogSnapshot(parse(apps), 100)) }
        }
        private fun parse(names: List<String>) = CatalogFeed.parse(
            names.joinToString(",", """{"schemaVersion":1,"apps":[""", "]}") {
                """{"packageName":"org.example.$it","name":"App $it","summary":"An app.","url":"https://example.org/$it","category":"tools"}"""
            },
        )
        override suspend fun beginRefresh(repository: CatalogRepository): Long? = error("Unexpected refresh")
        override suspend fun replace(repository: CatalogRepository, token: Long, text: String, updatedAt: Long): Boolean = error("Unexpected refresh")
        override suspend fun add(repository: CatalogRepository, text: String, updatedAt: Long): AddCatalogResult = error("Unexpected addition")
        override suspend fun remove(repository: CatalogRepository) = error("Unexpected removal")
    }
}
