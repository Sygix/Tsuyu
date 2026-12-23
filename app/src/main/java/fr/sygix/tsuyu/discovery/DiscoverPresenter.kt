/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.FocusPolicy
import fr.sygix.tsuyu.ui.theme.AppState
import fr.sygix.tsuyu.ui.theme.severityOf

internal object DiscoverPresenter {
    val categories = listOf(null, CatalogCategory.PERSONALIZATION, CatalogCategory.TOOLS)

    fun list(catalogs: CatalogsState, previous: DiscoverUi? = null, focus: DiscoverFocus? = previous?.focus): DiscoverUi = when (catalogs) {
        CatalogsState.Reading -> waiting(previous, focus)
        CatalogsState.Unavailable -> DiscoverUi.Empty(CatalogProblem.STORAGE, focus = leaving(focus))
        is CatalogsState.Ready -> when {
            catalogs.entries.isNotEmpty() -> content(catalogs, previous as? DiscoverUi.Content, focus)
            catalogs.sources.any { it.pending } -> waiting(previous, focus)
            else -> DiscoverUi.Empty(catalogs.sources.firstNotNullOfOrNull { it.problem }, focus = leaving(focus))
        }
    }

    fun select(content: DiscoverUi.Content, catalogs: CatalogsState, category: CatalogCategory?) =
        list(catalogs, content.copy(category = category, focus = DiscoverFocus.Chip(category)))

    private fun waiting(previous: DiscoverUi?, focus: DiscoverFocus?) =
        if (previous is DiscoverUi.Empty) previous.copy(retrying = true, focus = leaving(focus)) else DiscoverUi.Loading(leaving(focus))

    private fun leaving(focus: DiscoverFocus?) = focus.takeIf { it == DiscoverFocus.Sources }

    private fun content(catalogs: CatalogsState.Ready, before: DiscoverUi.Content?, previous: DiscoverFocus?): DiscoverUi.Content {
        val category = before?.category
        val entries = catalogs.entries.filter { category == null || it.app.category == category }
        val banner = banner(catalogs.sources)
        val shown = entries.map { DiscoverFocus.Entry(it.id) }
        val main = shown.firstOrNull() ?: DiscoverFocus.Chip(category)
        val focus = when (val wanted = previous) {
            null -> main
            is DiscoverFocus.Entry -> FocusPolicy.neighbour(wanted, before?.entries.orEmpty().map { DiscoverFocus.Entry(it.id) }, shown) { known ->
                if (known) DiscoverFocus.Chip(category) else main
            }
            DiscoverFocus.Retry -> if (banner == null) main else wanted
            else -> wanted
        }
        return DiscoverUi.Content(
            chips = categories.map { chip -> CategoryChip(chip, catalogs.entries.count { chip == null || it.app.category == chip }) },
            category = category,
            entries = entries,
            banner = banner,
            focus = focus,
        )
    }

    fun banner(sources: List<CatalogSource>): Banner? {
        val failed = sources.filter { it.problem != null }
        val missing = failed.filter { it.snapshot == null }
        val (title, note) = when {
            failed.isEmpty() -> return null
            missing.isEmpty() -> Phrase.Text(R.string.discovery_saved_shown) to lastRefresh(failed.minOf { requireNotNull(it.snapshot).updatedAt })
            else -> Phrase.Text(R.string.discovery_source_unavailable, Phrase.Joined(missing.map { name(it.repository) }, ", ")) to
                Phrase.Text(requireNotNull(missing.first().problem).message)
        }
        return Banner(title, if (failed.any { it.loading }) Phrase.Text(R.string.discovery_refreshing) else note)
    }

    fun status(source: CatalogSource): SourceStatus {
        val state = when {
            source.loading -> Phrase.Text(R.string.discovery_refreshing)
            source.problem != null -> Phrase.Text(source.problem.message)
            source.snapshot?.apps?.isEmpty() == true -> Phrase.Text(R.string.discovery_empty)
            source.official -> Phrase.Text(R.string.discovery_official_note)
            else -> Phrase.Text(R.string.discovery_community, Phrase.Name("github.com"))
        }
        return SourceStatus(
            if (source.snapshot == null) state else Phrase.Joined(listOf(state, lastRefresh(source.snapshot.updatedAt)), "\n"),
            severityOf(if (source.problem == null || source.loading) AppState.Working else AppState.SavedListOnly),
        )
    }

    fun name(repository: CatalogRepository): Phrase =
        if (repository == CatalogRepository.official) Phrase.Text(R.string.discovery_official_name) else Phrase.Name(repository.id)

    fun supporting(entry: CatalogEntry): Phrase {
        val category = Phrase.Text(entry.app.category.label)
        val source = if (entry.repository == CatalogRepository.official) category else Phrase.Text(R.string.discovery_community, category)
        return Phrase.Joined(listOf(source, Phrase.Name(entry.app.summary)), " · ")
    }

    private fun lastRefresh(time: Long) = Phrase.Text(R.string.discovery_last_refresh, Phrase.Moment(time))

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
