/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.tsuyu.clients.ClientFeed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class ApplicationsViewModel(private val feed: ClientFeed) : ViewModel() {
    private val mutable = MutableStateFlow(ApplicationsPresenter.list(feed.state.value))
    val ui = mutable.asStateFlow()
    private var returning = false
    private var chosen: ApplicationsFilter? = null

    init {
        viewModelScope.launch { feed.state.collect { clients -> mutable.update { ApplicationsPresenter.list(clients, it, chosen) } } }
    }

    suspend fun watch() {
        val reload = !returning
        returning = false
        feed.watch(reload)
    }

    fun refresh() = feed.refresh()

    fun opened(uid: Int) {
        focused(ApplicationsFocus.Row(uid))
        returning = true
    }

    fun select(filter: ApplicationsFilter) {
        chosen = filter
        updateContent { it.copy(filter = filter, focus = ApplicationsFocus.Chip(filter)) }
    }

    fun focused(focus: ApplicationsFocus) = updateContent { it.copy(focus = focus) }

    private fun updateContent(change: (ApplicationsUi.Content) -> ApplicationsUi.Content) =
        mutable.update { if (it is ApplicationsUi.Content) change(it) else it }
}
