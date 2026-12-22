/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import android.graphics.Bitmap
import com.google.zxing.WriterException
import fr.sygix.tsuyu.ui.FocusPolicy
import fr.sygix.tsuyu.ui.QrCode
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64

internal data class CatalogSource(
    val repository: CatalogRepository,
    val snapshot: CatalogSnapshot? = null,
    val loading: Boolean = false,
    val problem: CatalogProblem? = null,
) {
    val official: Boolean get() = repository == CatalogRepository.official
    val refreshId: String get() = "discovery-refresh-${repository.id}"
    val sourceId: String get() = "discovery-source-${repository.id}"
    val entries: List<CatalogEntry> = snapshot?.apps.orEmpty().map { CatalogEntry(repository, it) }
}

internal data class CatalogEntry(val repository: CatalogRepository, val app: CatalogApp) {
    val id: String get() = "discovery-entry-${repository.id}/${app.packageName}"
}

internal sealed interface DiscoveryPage {
    data object List : DiscoveryPage
    data object Sources : DiscoveryPage
    data object Add : DiscoveryPage
    data class Source(val repository: CatalogRepository) : DiscoveryPage
    data class Details(val entry: CatalogEntry) : DiscoveryPage
    data class Qr(val entry: CatalogEntry) : DiscoveryPage
}

internal enum class DiscoveryIssue { INVALID, DUPLICATE, SOURCE_LIMIT, OPEN, QR }
internal data class DiscoveryReturn(val entry: String, val fallbacks: List<String>)

internal data class DiscoveryUi(
    val sources: List<CatalogSource> = listOf(CatalogSource(CatalogRepository.official)),
    val page: DiscoveryPage = DiscoveryPage.List,
    val focus: String = "discovery-refresh-sygix/tsuyu-compatible-apps",
    val focusRevision: Int = 0,
    val input: String = "",
    val reading: Boolean = true,
    val adding: Boolean = false,
    val storageUnavailable: Boolean = false,
    val problem: CatalogProblem? = null,
    val issue: DiscoveryIssue? = null,
    val identitySeen: Boolean = false,
    val qr: Bitmap? = null,
) {
    val mainAction: String get() = sources.firstNotNullOfOrNull { it.entries.firstOrNull()?.id }
        ?: sources.first().refreshId
}

internal class DiscoveryViewModel(
    private val storage: CatalogStorage,
    private val reader: CatalogReader,
    resumedEntry: DiscoveryReturn? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel(), DiscoveryActions {
    private val state = MutableStateFlow(DiscoveryUi())
    val ui = state.asStateFlow()
    private val writes = Mutex()
    private val refreshes = mutableMapOf<CatalogRepository, Job>()
    private var read: Job? = null
    private var add: Job? = null
    private var qr: Job? = null
    private var addRevision = 0
    private var listFocus: String? = null
    private var pendingReturn = resumedEntry

    init { load() }

    private fun load() {
        if (read?.isActive == true) return
        read = viewModelScope.launch {
            state.update { it.copy(reading = true, storageUnavailable = false) }
            try {
                storage.catalogs.collect { saved ->
                    val current = state.value
                    val first = current.reading
                    val sources = saved.map { catalog ->
                        current.sources.firstOrNull {
                            it.repository == catalog.repository && it.snapshot == catalog.snapshot
                        } ?: CatalogSource(catalog.repository, catalog.snapshot)
                    }
                    changeSources(sources)
                    if (first) {
                        pendingReturn?.let { restoreEntry(it, sources) }
                        pendingReturn = null
                        state.update { it.copy(reading = false) }
                        sources.filter { it.snapshot == null }.forEach { refresh(it.repository) }
                    }
                }
            } catch (_: IOException) {
                storageError()
            } catch (_: CatalogException) {
                storageError()
            }
        }
    }

    override fun refresh(repository: CatalogRepository) {
        if (state.value.reading) return
        if (state.value.storageUnavailable) {
            load()
            return
        }
        viewModelScope.launch {
            writes.withLock {
                if (state.value.sources.none { it.repository == repository }) return@withLock
                refreshes.remove(repository)?.cancel()
                updateSource(repository) { it.copy(loading = true, problem = null) }
                refreshes[repository] = viewModelScope.launch { fetch(repository) }
            }
        }
    }

    private suspend fun fetch(repository: CatalogRepository) {
        try {
            val token = storage.beginRefresh(repository)
            if (token == null) {
                updateSource(repository) { it.copy(loading = false) }
                return
            }
            val document = reader.fetch(repository)
            writes.withLock {
                currentCoroutineContext().ensureActive()
                val updatedAt = clock()
                val applied = storage.replace(repository, token, document.text, updatedAt)
                updateSource(repository) {
                    if (!applied || it.snapshot == CatalogSnapshot(document.apps, updatedAt)) it.copy(loading = false) else it
                }
            }
        } catch (failure: CatalogException) {
            currentCoroutineContext().ensureActive()
            updateSource(repository) { if (it.loading) it.copy(loading = false, problem = failure.problem) else it }
        } catch (_: IOException) {
            currentCoroutineContext().ensureActive()
            updateSource(repository) { if (it.loading) it.copy(loading = false, problem = CatalogProblem.STORAGE) else it }
        }
    }

    override fun setInput(input: String) {
        if (!state.value.adding) state.update { it.copy(input = input.take(161), issue = null, problem = null) }
    }

    override fun confirm() {
        val current = state.value
        if (current.storageUnavailable) {
            load()
            return
        }
        if (current.reading || current.adding || current.page != DiscoveryPage.Add) return
        val repository = CatalogRepository.parse(current.input)
        val issue = when {
            repository == null -> DiscoveryIssue.INVALID
            current.sources.any { it.repository == repository } -> DiscoveryIssue.DUPLICATE
            current.sources.size > maxCommunitySources -> DiscoveryIssue.SOURCE_LIMIT
            else -> null
        }
        if (issue != null || repository == null) {
            state.update { it.copy(issue = issue, problem = null) }
            requestFocus("discovery-input")
            return
        }
        state.update { it.copy(adding = true, issue = null, problem = null) }
        val revision = ++addRevision
        add = viewModelScope.launch {
            try {
                val document = reader.fetch(repository)
                writes.withLock {
                    currentCoroutineContext().ensureActive()
                    withContext(NonCancellable) {
                        val result = storage.add(repository, document.text, clock())
                        when (result) {
                            AddCatalogResult.ADDED -> if (revision == addRevision) {
                                navigate(DiscoveryPage.Sources, "discovery-source-${repository.id}")
                            }
                            AddCatalogResult.DUPLICATE, AddCatalogResult.LIMIT -> if (revision == addRevision) {
                                val conflict = if (result == AddCatalogResult.DUPLICATE) DiscoveryIssue.DUPLICATE else DiscoveryIssue.SOURCE_LIMIT
                                state.update { it.copy(adding = false, issue = conflict) }
                            }
                        }
                    }
                }
            } catch (failure: CatalogException) {
                if (revision == addRevision) state.update { it.copy(adding = false, problem = failure.problem) }
            } catch (_: IOException) {
                if (revision == addRevision) state.update { it.copy(adding = false, problem = CatalogProblem.STORAGE) }
            }
        }
    }

    override fun remove(repository: CatalogRepository) {
        if (repository == CatalogRepository.official) return
        viewModelScope.launch {
            writes.withLock {
                if (state.value.sources.none { it.repository == repository }) return@withLock
                refreshes.remove(repository)?.cancel()
                try {
                    storage.remove(repository)
                } catch (_: IOException) {
                    updateSource(repository) { it.copy(loading = false, problem = CatalogProblem.STORAGE) }
                    return@withLock
                }
            }
        }
    }

    override fun openSources() = navigate(DiscoveryPage.Sources, "discovery-add")
    override fun openAdd() = navigate(DiscoveryPage.Add, "discovery-input")
    override fun openSource(repository: CatalogRepository) =
        navigate(DiscoveryPage.Source(repository), "discovery-refresh-${repository.id}")

    override fun openDetails(entry: CatalogEntry) {
        if (state.value.sources.none { entry in it.entries }) return
        listFocus = entry.id
        navigate(DiscoveryPage.Details(entry), "discovery-open")
    }
    override fun openQr(entry: CatalogEntry) {
        if (state.value.page != DiscoveryPage.Details(entry)) return
        navigate(DiscoveryPage.Qr(entry), "discovery-qr-back")
        qr = viewModelScope.launch {
            try {
                val bitmap = withContext(Dispatchers.Default) { QrCode.bitmap(entry.app.page.toASCIIString(), 480, margin = 4) }
                state.update { it.copy(qr = bitmap, focusRevision = it.focusRevision + 1) }
            } catch (_: WriterException) {
                state.update { it.copy(issue = DiscoveryIssue.QR) }
            }
        }
    }

    override fun identityVisible(entry: CatalogEntry) {
        state.update { if (it.page == DiscoveryPage.Details(entry)) it.copy(identitySeen = true) else it }
    }

    override fun identityDisposed() {
        state.update { it.copy(identitySeen = false) }
    }

    fun externalReturned() {
        if (state.value.page is DiscoveryPage.Details) requestFocus("discovery-open")
    }

    fun rememberExternal(app: CatalogApp): DiscoveryReturn? {
        val page = state.value.page as? DiscoveryPage.Details ?: return null
        if (page.entry.app != app) return null
        val entries = state.value.sources.flatMap { it.entries }
        val index = entries.indexOfFirst { it.id == page.entry.id }
        val ordered = entries.drop(index + 1) + entries.take(index.coerceAtLeast(0)).asReversed()
        return DiscoveryReturn(page.entry.id, returnKeys(ordered).keys.toList())
    }

    private fun restoreEntry(saved: DiscoveryReturn, sources: List<CatalogSource>) {
        val entries = sources.flatMap { it.entries }
        val entry = entries.firstOrNull { it.id == saved.entry }
        if (entry != null) {
            openDetails(entry)
        } else {
            val available = returnKeys(entries)
            val fallback = saved.fallbacks.firstNotNullOfOrNull(available::get)
            val focused = fallback ?: state.value.mainAction
            listFocus = focused
            navigate(DiscoveryPage.List, focused)
        }
    }

    private fun returnKeys(entries: List<CatalogEntry>): Map<String, String> {
        val digest = MessageDigest.getInstance("SHA-256")
        val encode = Base64.getUrlEncoder().withoutPadding()
        return entries.associate { entry ->
            encode.encodeToString(digest.digest(entry.id.toByteArray()).copyOf(16)) to entry.id
        }
    }
    fun openFailed() {
        state.update { it.copy(issue = DiscoveryIssue.OPEN) }
        requestFocus("discovery-show-qr")
    }

    fun back(): Boolean {
        when (val page = state.value.page) {
            DiscoveryPage.List -> return false
            DiscoveryPage.Sources -> navigate(DiscoveryPage.List, "discovery-manage")
            DiscoveryPage.Add -> {
                addRevision++
                add?.cancel()
                navigate(DiscoveryPage.Sources, "discovery-add")
            }
            is DiscoveryPage.Source -> navigate(DiscoveryPage.Sources, "discovery-source-${page.repository.id}")
            is DiscoveryPage.Details -> {
                val current = state.value
                val id = listFocus ?: page.entry.id
                val existing = current.sources.any { source -> source.entries.any { it.id == id } }
                navigate(DiscoveryPage.List, if (existing) id else current.mainAction)
            }
            is DiscoveryPage.Qr -> {
                qr?.cancel()
                navigate(DiscoveryPage.Details(page.entry), "discovery-show-qr")
            }
        }
        return true
    }

    override fun listFocused(id: String) { listFocus = id }

    private fun storageError() {
        state.update { it.copy(reading = false, storageUnavailable = true) }
    }

    private fun updateSource(repository: CatalogRepository, update: (CatalogSource) -> CatalogSource) {
        changeSources(state.value.sources.map { if (it.repository == repository) update(it) else it })
    }

    private fun changeSources(sources: List<CatalogSource>) {
        val old = state.value
        val updated = old.copy(sources = sources)
        val before = old.sources.flatMap { it.entries }.map { it.id }
        val entries = sources.flatMap { it.entries }
        val after = entries.map { it.id }
        val wanted = listFocus
        val fallback = if (wanted in before && wanted !in after) {
            FocusPolicy.neighbour(wanted, before, after) { updated.mainAction }
        } else null
        if (fallback != null) listFocus = fallback
        state.value = if (old.page == DiscoveryPage.List && (fallback != null || wanted == null)) {
            updated.copy(focus = fallback ?: updated.mainAction, focusRevision = old.focusRevision + 1)
        } else updated
        when (val page = old.page) {
            is DiscoveryPage.Details -> if (page.entry !in entries) {
                val replacement = entries.firstOrNull { it.id == page.entry.id }
                if (replacement != null) openDetails(replacement)
                else navigate(DiscoveryPage.List, fallback ?: updated.mainAction)
            }
            is DiscoveryPage.Qr -> if (page.entry !in entries) {
                qr?.cancel()
                val replacement = entries.firstOrNull { it.id == page.entry.id }
                if (replacement != null) openDetails(replacement)
                else navigate(DiscoveryPage.List, fallback ?: updated.mainAction)
            }
            is DiscoveryPage.Source -> if (sources.none { it.repository == page.repository }) {
                val oldIndex = old.sources.indexOfFirst { it.repository == page.repository }
                val next = sources.getOrNull(oldIndex) ?: sources.lastOrNull { !it.official }
                navigate(DiscoveryPage.Sources, next?.sourceId ?: "discovery-add")
            }
            else -> Unit
        }
    }

    private fun requestFocus(id: String) {
        state.update { it.copy(focus = id, focusRevision = it.focusRevision + 1) }
    }

    private fun navigate(page: DiscoveryPage, focus: String) {
        state.update {
            it.copy(
                page = page, focus = focus, focusRevision = it.focusRevision + 1, input = "", adding = false,
                problem = null, issue = null, identitySeen = it.identitySeen && it.page == page, qr = null,
            )
        }
    }
}
