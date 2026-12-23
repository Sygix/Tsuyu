/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.tsuyu.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

internal class AddSourceViewModel(private val catalogs: Catalogs) : ViewModel() {
    private val mutable = MutableStateFlow(AddSourceUi())
    val ui = mutable.asStateFlow()

    init { catalogs.read() }

    fun input(text: String) = mutable.update { if (it.checking) it else it.copy(input = text.take(MAX_INPUT), error = null) }

    fun confirm() {
        val current = mutable.value
        if (current.checking || current.added) return
        val sources = when (val state = catalogs.state.value) {
            CatalogsState.Reading -> return
            CatalogsState.Unavailable -> {
                catalogs.read()
                return reject(R.string.discovery_storage, AddSourceControl.CONFIRM)
            }
            is CatalogsState.Ready -> state.sources
        }
        val repository = CatalogRepository.parse(current.input)
        when {
            repository == null -> reject(R.string.discovery_invalid, AddSourceControl.INPUT)
            sources.any { it.repository == repository } -> reject(R.string.discovery_duplicate, AddSourceControl.INPUT)
            sources.size > maxCommunitySources -> reject(R.string.discovery_limit, AddSourceControl.INPUT)
            else -> check(repository)
        }
    }

    private fun check(repository: CatalogRepository) {
        mutable.update { it.copy(checking = true, error = null) }
        viewModelScope.launch {
            try {
                when (catalogs.add(repository)) {
                    AddCatalogResult.ADDED -> mutable.update { it.copy(checking = false, added = true) }
                    AddCatalogResult.DUPLICATE -> reject(R.string.discovery_duplicate, AddSourceControl.INPUT)
                    AddCatalogResult.LIMIT -> reject(R.string.discovery_limit, AddSourceControl.INPUT)
                }
            } catch (failure: CatalogException) {
                reject(failure.problem.message, AddSourceControl.CONFIRM)
            } catch (_: IOException) {
                reject(R.string.discovery_storage, AddSourceControl.CONFIRM)
            }
        }
    }

    private fun reject(error: Int, focus: AddSourceControl) =
        mutable.update { it.copy(checking = false, error = error, focus = focus, refusals = it.refusals + 1) }

    private companion object {
        const val MAX_INPUT = 161
    }
}
