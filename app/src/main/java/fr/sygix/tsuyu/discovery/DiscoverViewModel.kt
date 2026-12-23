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

internal class DiscoverViewModel(private val catalogs: Catalogs) : ViewModel() {
    private val mutable = MutableStateFlow(DiscoverPresenter.list(catalogs.state.value))
    val ui = mutable.asStateFlow()

    init {
        catalogs.open()
        viewModelScope.launch { catalogs.state.collect { state -> mutable.update { DiscoverPresenter.list(state, it) } } }
    }

    fun retry() {
        mutable.update { if (it is DiscoverUi.Empty) it.copy(focus = null) else it }
        catalogs.retry()
    }

    fun select(category: CatalogCategory?) =
        mutable.update { if (it is DiscoverUi.Content) DiscoverPresenter.select(it, catalogs.state.value, category) else it }

    fun focused(focus: DiscoverFocus) = mutable.update { if (it is DiscoverUi.Content) it.copy(focus = focus) else it }

    fun openingSources() = mutable.update {
        when (it) {
            is DiscoverUi.Loading -> it.copy(focus = DiscoverFocus.Sources)
            is DiscoverUi.Empty -> it.copy(focus = DiscoverFocus.Sources)
            is DiscoverUi.Content -> it.copy(focus = DiscoverFocus.Sources)
        }
    }
}
