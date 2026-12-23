/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import fr.sygix.tsuyu.ui.FocusPolicy

internal object DiscoverPresenter {
    private val categories = listOf(null, CatalogCategory.PERSONALIZATION, CatalogCategory.TOOLS)

    fun list(catalogs: CatalogsState, previous: DiscoverUi? = null): DiscoverUi = when (catalogs) {
        CatalogsState.Reading -> DiscoverUi.Loading(leaving(previous))
        CatalogsState.Unavailable -> DiscoverUi.Empty(CatalogProblem.STORAGE, leaving(previous))
        is CatalogsState.Ready -> when {
            catalogs.entries.isNotEmpty() -> content(catalogs, previous)
            catalogs.sources.any { it.pending } -> DiscoverUi.Loading(leaving(previous))
            else -> DiscoverUi.Empty(catalogs.sources.firstNotNullOfOrNull { it.problem }, leaving(previous))
        }
    }

    fun select(content: DiscoverUi.Content, catalogs: CatalogsState, category: CatalogCategory?) =
        list(catalogs, content.copy(category = category, focus = DiscoverFocus.Chip(category)))

    private fun leaving(previous: DiscoverUi?) = previous?.focus?.takeIf { it == DiscoverFocus.Sources }

    private fun content(catalogs: CatalogsState.Ready, previous: DiscoverUi?): DiscoverUi.Content {
        val before = previous as? DiscoverUi.Content
        val category = before?.category
        val entries = catalogs.entries.filter { category == null || it.app.category == category }
        val failure = catalogs.sources.firstOrNull { it.problem != null }?.let {
            SourceFailure(it.repository, requireNotNull(it.problem), it.snapshot?.updatedAt, it.loading)
        }
        val shown = entries.map { DiscoverFocus.Entry(it.id) }
        val main = shown.firstOrNull() ?: DiscoverFocus.Chip(category)
        val focus = when (val wanted = previous?.focus) {
            null -> main
            is DiscoverFocus.Entry -> FocusPolicy.neighbour(wanted, before?.entries.orEmpty().map { DiscoverFocus.Entry(it.id) }, shown) {
                DiscoverFocus.Chip(category)
            }
            DiscoverFocus.Retry -> if (failure == null) main else wanted
            else -> wanted
        }
        return DiscoverUi.Content(
            chips = categories.map { chip -> CategoryChip(chip, catalogs.entries.count { chip == null || it.app.category == chip }) },
            category = category,
            entries = entries,
            failure = failure,
            focus = focus,
        )
    }

    fun detail(catalogs: CatalogsState, id: String, identityReachable: Boolean = false, openFailed: Boolean = false): DiscoverDetailUi = when (catalogs) {
        CatalogsState.Reading -> DiscoverDetailUi.Loading
        CatalogsState.Unavailable -> DiscoverDetailUi.Gone
        is CatalogsState.Ready -> catalogs.entries.firstOrNull { it.id == id }
            ?.let { DiscoverDetailUi.Page(it, identityReachable, openFailed) } ?: DiscoverDetailUi.Gone
    }

    fun sources(catalogs: CatalogsState, previous: SourcesUi? = null): SourcesUi = when (catalogs) {
        CatalogsState.Reading -> SourcesUi.Loading
        CatalogsState.Unavailable -> SourcesUi.Unavailable
        is CatalogsState.Ready -> {
            val before = previous as? SourcesUi.Content
            val shown = catalogs.sources.map { it.repository }
            val focus = when (val wanted = before?.focus ?: SourcesFocus.Refresh(shown.first())) {
                is SourcesFocus.Refresh -> SourcesFocus.Refresh(nearest(wanted.repository, before, shown))
                is SourcesFocus.Remove ->
                    if (wanted.repository in shown) wanted else SourcesFocus.Refresh(nearest(wanted.repository, before, shown))
                else -> wanted
            }
            SourcesUi.Content(catalogs.sources, focus)
        }
    }

    private fun nearest(wanted: CatalogRepository, before: SourcesUi.Content?, shown: List<CatalogRepository>) =
        FocusPolicy.neighbour(wanted, before?.sources.orEmpty().map { it.repository }, shown) { shown.first() }
}
