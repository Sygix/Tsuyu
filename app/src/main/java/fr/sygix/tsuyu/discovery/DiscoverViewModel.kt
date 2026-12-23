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

internal class DiscoverViewModel(private val catalogs: Catalogs, restored: DiscoverFocus? = null) : ViewModel() {
    private val mutable = MutableStateFlow(DiscoverPresenter.list(catalogs.state.value, focus = restored))
    private var focused = restored
    val ui = mutable.asStateFlow()

    init {
        catalogs.open()
        viewModelScope.launch { catalogs.state.collect { state -> mutable.update { DiscoverPresenter.list(state, it, focused) } } }
    }

    fun retry() = catalogs.retry()

    fun select(category: CatalogCategory?) {
        val content = mutable.value as? DiscoverUi.Content ?: return
        focused = DiscoverFocus.Chip(category)
        mutable.value = DiscoverPresenter.select(content, catalogs.state.value, category)
    }

    fun focused(focus: DiscoverFocus) {
        if (mutable.value !is DiscoverUi.Loading) focused = focus
    }

    fun openingSources() {
        focused = DiscoverFocus.Sources
        mutable.update { DiscoverPresenter.list(catalogs.state.value, it, focused) }
    }
}
