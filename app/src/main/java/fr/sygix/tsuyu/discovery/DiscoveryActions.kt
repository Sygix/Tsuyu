/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

internal interface DiscoveryActions {
    fun refresh(repository: CatalogRepository)
    fun listFocused(id: String)
    fun openSources()
    fun openSource(repository: CatalogRepository)
    fun remove(repository: CatalogRepository)
    fun openAdd()
    fun setInput(input: String)
    fun confirm()
    fun openDetails(entry: CatalogEntry)
    fun openQr(entry: CatalogEntry)
    fun identityVisible(entry: CatalogEntry)
    fun identityDisposed()
}
