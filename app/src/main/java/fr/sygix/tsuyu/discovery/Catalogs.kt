/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

internal data class CatalogSource(
    val repository: CatalogRepository,
    val snapshot: CatalogSnapshot? = null,
    val loading: Boolean = false,
    val problem: CatalogProblem? = null,
    val failedAt: Long = 0,
) {
    val official: Boolean get() = repository == CatalogRepository.official
    val pending: Boolean get() = loading || snapshot == null && problem == null
    val entries: List<CatalogEntry> = snapshot?.apps.orEmpty().map { CatalogEntry(repository, it) }
}

internal data class CatalogEntry(val repository: CatalogRepository, val app: CatalogApp) {
    val id: String get() = "${repository.id}/${app.packageName}"
}

internal sealed interface CatalogsState {
    data object Reading : CatalogsState
    data object Unavailable : CatalogsState
    data class Ready(val sources: List<CatalogSource>) : CatalogsState {
        val entries get() = sources.flatMap { it.entries }
    }
}

internal class Catalogs(
    private val storage: CatalogStorage,
    private val reader: CatalogReader,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutable = MutableStateFlow<CatalogsState>(CatalogsState.Reading)
    private val refreshes = mutableMapOf<CatalogRepository, Job>()
    private var reading: Job? = null
    val state = mutable.asStateFlow()

    fun open() {
        read()
        loadMissing()
    }

    fun read() {
        if (reading?.isActive == true) return
        mutable.value = CatalogsState.Reading
        reading = scope.launch {
            try {
                storage.catalogs.collect { saved ->
                    val first = mutable.value !is CatalogsState.Ready
                    val known = sources().associateBy { it.repository }
                    mutable.value = CatalogsState.Ready(saved.map {
                        known[it.repository]?.copy(snapshot = it.snapshot) ?: CatalogSource(it.repository, it.snapshot)
                    })
                    if (first) loadMissing()
                }
            } catch (_: IOException) {
                mutable.value = CatalogsState.Unavailable
            } catch (_: CatalogException) {
                mutable.value = CatalogsState.Unavailable
            }
        }
    }

    fun retry() {
        if (state.value == CatalogsState.Unavailable) return read()
        val failed = sources().filter { it.problem != null }
        failed.ifEmpty { sources() }.forEach { refresh(it.repository) }
    }

    fun refresh(repository: CatalogRepository) {
        val source = sources().firstOrNull { it.repository == repository } ?: return
        if (source.loading) return
        update(repository) { it.copy(loading = true) }
        refreshes[repository] = scope.launch { fetch(repository) }
    }

    suspend fun add(repository: CatalogRepository): AddCatalogResult {
        val document = reader.fetch(repository)
        currentCoroutineContext().ensureActive()
        return withContext(NonCancellable) { storage.add(repository, document.text, clock()) }
    }

    fun remove(repository: CatalogRepository) {
        if (repository == CatalogRepository.official) return
        scope.launch {
            refreshes.remove(repository)?.cancel()
            val problem = try {
                storage.remove(repository)
                null
            } catch (_: IOException) {
                CatalogProblem.STORAGE
            }
            update(repository) { it.copy(loading = false, problem = problem) }
        }
    }

    private suspend fun fetch(repository: CatalogRepository) {
        val problem = try {
            val token = storage.beginRefresh(repository)
            if (token != null) {
                val document = reader.fetch(repository)
                currentCoroutineContext().ensureActive()
                storage.replace(repository, token, document.text, clock())
            }
            null
        } catch (failure: CatalogException) {
            failure.problem
        } catch (_: IOException) {
            CatalogProblem.STORAGE
        }
        currentCoroutineContext().ensureActive()
        update(repository) { it.copy(loading = false, problem = problem, failedAt = clock()) }
    }

    private fun loadMissing() = sources().filter { it.snapshot == null && !it.limited() }.forEach { refresh(it.repository) }

    private fun CatalogSource.limited() = problem == CatalogProblem.RATE_LIMIT && clock() - failedAt in 0 until LIMIT_WINDOW

    private fun sources() = (state.value as? CatalogsState.Ready)?.sources.orEmpty()

    private fun update(repository: CatalogRepository, change: (CatalogSource) -> CatalogSource) = mutable.update { current ->
        if (current !is CatalogsState.Ready) current
        else CatalogsState.Ready(current.sources.map { if (it.repository == repository) change(it) else it })
    }

    private companion object {
        const val LIMIT_WINDOW = 60 * 60 * 1_000L
    }
}
