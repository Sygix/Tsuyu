/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

internal class DiscoverDetailViewModel(private val id: String, private val catalogs: Catalogs) : ViewModel() {
    private data class Local(val identityReachable: Boolean = false, val openFailed: Boolean = false)

    private val local = MutableStateFlow(Local())
    private var sight = IdentitySight()

    init { catalogs.read() }

    val ui = combine(catalogs.state, local, ::present)
        .stateIn(viewModelScope, SharingStarted.Eagerly, present(catalogs.state.value, local.value))

    private fun present(state: CatalogsState, local: Local) =
        DiscoverPresenter.detail(state, id, local.identityReachable, local.openFailed)

    fun identityVisible(shown: Identity, height: Int, part: IntRange) {
        sight = sight.saw(shown, height, part)
    }

    fun open(launch: (CatalogApp) -> Boolean): DetailAction? {
        val page = DiscoverPresenter.detail(catalogs.state.value, id) as? DiscoverDetailUi.Page ?: return null
        if (!sight.covers(page.entry.identity)) {
            local.value = Local(identityReachable = true)
            return DetailAction.IDENTITY
        }
        val opened = launch(page.entry.app)
        local.update { it.copy(openFailed = !opened) }
        return DetailAction.QR.takeUnless { opened }
    }
}
