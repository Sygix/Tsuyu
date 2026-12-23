/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class SourcesViewModel(private val catalogs: Catalogs) : ViewModel() {
    private val mutable = MutableStateFlow(DiscoverPresenter.sources(catalogs.state.value))
    val ui = mutable.asStateFlow()

    init {
        catalogs.read()
        viewModelScope.launch { catalogs.state.collect { state -> mutable.update { DiscoverPresenter.sources(state, it) } } }
    }

    fun focused(focus: SourcesFocus) = mutable.update { if (it is SourcesUi.Content) it.copy(focus = focus) else it }

    fun retry() = catalogs.retry()
    fun refresh(repository: CatalogRepository) = catalogs.refresh(repository)
    fun remove(repository: CatalogRepository) = catalogs.remove(repository)
}
