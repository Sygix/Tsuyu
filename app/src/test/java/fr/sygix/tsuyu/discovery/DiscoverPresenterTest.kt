/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.discovery.CatalogCategory.PERSONALIZATION
import fr.sygix.tsuyu.discovery.CatalogCategory.TOOLS
import fr.sygix.tsuyu.ui.theme.Severity
import org.junit.Assert.*
import org.junit.Test

internal class DiscoverPresenterTest {
    private val all = source(official, "one", "two", "three")
    private val none = CatalogSource(official, CatalogSnapshot(emptyList(), 100))
    private val failed = CatalogSource(official, problem = CatalogProblem.TIMEOUT)

    @Test fun aListWithoutAppsSaysWhichCaseApplies() = listOf(
        CatalogsState.Reading to DiscoverUi.Loading(),
        ready(CatalogSource(official)) to DiscoverUi.Loading(),
        ready(failed.copy(loading = true)) to DiscoverUi.Loading(),
        ready(none, CatalogSource(community, loading = true)) to DiscoverUi.Loading(),
        ready(none) to DiscoverUi.Empty(null),
        ready(failed) to DiscoverUi.Empty(CatalogProblem.TIMEOUT),
        ready(none, failed.copy(repository = community)) to DiscoverUi.Empty(CatalogProblem.TIMEOUT),
        CatalogsState.Unavailable to DiscoverUi.Empty(CatalogProblem.STORAGE),
    ).forEach { (state, ui) -> assertEquals("$state", ui, DiscoverPresenter.list(state)) }

    @Test fun chipsFilterLoadedAppsAndKeepTheirCounts() {
        val state = ready(all, source(community, "four"))
        val chips = listOf(CategoryChip(null, 4), CategoryChip(PERSONALIZATION, 1), CategoryChip(TOOLS, 3))
        val opened = content(state)
        assertEquals(null, opened.category)
        listOf(
            null to listOf("one", "two", "three", "four"),
            TOOLS to listOf("one", "three", "four"),
            PERSONALIZATION to listOf("two"),
        ).forEach { (category, names) ->
            val selected = select(opened, state, category)
            assertEquals(category, selected.category)
            assertEquals(chips, selected.chips)
            assertEquals(names.map { "App $it" }, selected.entries.map { it.app.name })
            assertEquals(DiscoverFocus.Chip(category), selected.focus)
        }
    }

    @Test fun aCategoryWithoutAppsKeepsItsChipSelectedAndFocused() {
        val state = ready(source(official, "one"))
        val selected = select(content(state), state, PERSONALIZATION)
        assertTrue(selected.entries.isEmpty())
        assertEquals(CategoryChip(PERSONALIZATION, 0), selected.chips[1])
        assertEquals(selected, DiscoverPresenter.list(state, selected))
    }

    @Test fun aFailedRefreshKeepsTheListTheFilterAndTheFocus() {
        val state = ready(all)
        val selected = select(content(state), state, TOOLS)
        val problem = ready(all.copy(problem = CatalogProblem.NETWORK))
        val after = DiscoverPresenter.list(problem, selected) as DiscoverUi.Content
        assertEquals(selected.copy(banner = Banner(Phrase.Text(R.string.discovery_saved_shown), saved(100))), after)
    }

    @Test fun theBannerNamesEverySourceWithoutAListBeforeAnOlderOne() {
        val third = CatalogRepository.parse("sample/other")!!
        val old = all.copy(problem = CatalogProblem.NETWORK)
        val older = source(community, "four").copy(problem = CatalogProblem.TIMEOUT, snapshot = CatalogSnapshot(document("four").apps, 50))
        val missing = CatalogSource(community, problem = CatalogProblem.NOT_PUBLIC)
        val alsoMissing = CatalogSource(third, problem = CatalogProblem.TIMEOUT)
        val savedShown = Phrase.Text(R.string.discovery_saved_shown)
        fun unavailable(vararg names: Phrase) = Phrase.Text(R.string.discovery_source_unavailable, Phrase.Joined(names.toList(), ", "))
        listOf(
            listOf(all) to null,
            listOf(all.copy(loading = true)) to null,
            listOf(old) to Banner(savedShown, saved(100)),
            listOf(old, older) to Banner(savedShown, saved(50)),
            listOf(old, missing) to Banner(unavailable(Phrase.Name(community.id)), Phrase.Text(R.string.discovery_not_public)),
            listOf(failed, missing, alsoMissing) to Banner(
                unavailable(Phrase.Text(R.string.discovery_official_name), Phrase.Name(community.id), Phrase.Name(third.id)),
                Phrase.Text(R.string.discovery_timeout),
            ),
            listOf(old, missing.copy(loading = true)) to Banner(unavailable(Phrase.Name(community.id)), Phrase.Text(R.string.discovery_refreshing)),
        ).forEach { (sources, banner) -> assertEquals("$sources", banner, DiscoverPresenter.banner(sources)) }
    }

    @Test fun eachSourceShowsItsStateAndItsLastSavedDate() {
        val theirs = source(community, "four")
        val new = CatalogSource(community)
        listOf(
            all to SourceStatus(dated(Phrase.Text(R.string.discovery_official_note)), Severity.None),
            theirs to SourceStatus(dated(Phrase.Text(R.string.discovery_community, Phrase.Name("github.com"))), Severity.None),
            none to SourceStatus(dated(Phrase.Text(R.string.discovery_empty)), Severity.None),
            all.copy(loading = true) to SourceStatus(dated(Phrase.Text(R.string.discovery_refreshing)), Severity.None),
            theirs.copy(problem = CatalogProblem.FEED) to SourceStatus(dated(Phrase.Text(R.string.discovery_feed)), Severity.Attention),
            theirs.copy(problem = CatalogProblem.FEED, loading = true) to
                SourceStatus(dated(Phrase.Text(R.string.discovery_refreshing)), Severity.None),
            failed to SourceStatus(Phrase.Text(R.string.discovery_timeout), Severity.Attention),
            new.copy(loading = true) to SourceStatus(Phrase.Text(R.string.discovery_refreshing), Severity.None),
        ).forEach { (source, status) -> assertEquals("$source", status, DiscoverPresenter.status(source)) }
    }

    @Test fun aRowSaysWhenItsAppComesFromTheCommunity() {
        val tools = Phrase.Text(R.string.discovery_category_tools)
        val summary = Phrase.Name("An app for Android TV.")
        listOf(official to tools, community to Phrase.Text(R.string.discovery_community, tools)).forEach { (repository, source) ->
            val entry = source(repository, "one").entries.single()
            assertEquals(Phrase.Joined(listOf(source, summary), " · "), DiscoverPresenter.supporting(entry))
        }
    }

    @Test fun retryingAnEmptyListKeepsItsMessageUntilTheAnswer() {
        val empty = DiscoverPresenter.list(ready(failed))
        val waiting = DiscoverUi.Empty(CatalogProblem.TIMEOUT, retrying = true)
        listOf(
            ready(failed.copy(loading = true)) to waiting,
            CatalogsState.Reading to waiting,
            ready(CatalogSource(official)) to waiting,
            ready(failed.copy(problem = CatalogProblem.NETWORK)) to DiscoverUi.Empty(CatalogProblem.NETWORK),
        ).forEach { (state, ui) -> assertEquals("$state", ui, DiscoverPresenter.list(state, empty)) }
        assertEquals(entry("one"), DiscoverPresenter.list(ready(all), waiting, DiscoverFocus.Retry).focus)
    }

    @Test fun aRestoredAppKeepsFocusWhileItIsStillListed() = listOf(
        entry("two") to entry("two"), entry("gone") to entry("one"),
    ).forEach { (restored, focus) ->
        val loading = DiscoverPresenter.list(CatalogsState.Reading, focus = restored)
        assertEquals(DiscoverUi.Loading(), loading)
        assertEquals(focus, DiscoverPresenter.list(ready(all), loading, restored).focus)
    }

    @Test fun focusStartsOnTheFirstAppWhateverWasShownBefore() = listOf(
        null,
        DiscoverPresenter.list(CatalogsState.Reading),
        DiscoverPresenter.list(ready(CatalogSource(official))),
        DiscoverPresenter.list(ready(failed)),
    ).forEach { previous ->
        assertEquals("$previous", entry("one"), DiscoverPresenter.list(ready(all), previous).focus)
    }

    @Test fun focusFollowsTheAppThenTheNextOneThePreviousOneAndTheChip() {
        val onTwo = content(ready(all)).copy(focus = entry("two"))
        listOf(
            arrayOf("three", "two", "one") to entry("two"),
            arrayOf("one", "three") to entry("three"),
            arrayOf("one") to entry("one"),
            arrayOf("four") to DiscoverFocus.Chip(null),
        ).forEach { (names, focus) ->
            assertEquals(focus, DiscoverPresenter.list(ready(source(official, *names)), onTwo).focus)
        }
    }

    @Test fun otherControlsKeepFocusUntilTheyDisappear() {
        val problem = ready(all.copy(problem = CatalogProblem.NETWORK))
        listOf(
            Triple(DiscoverFocus.Retry, problem, DiscoverFocus.Retry),
            Triple(DiscoverFocus.Retry, ready(all), entry("one")),
            Triple(DiscoverFocus.Sources, ready(all), DiscoverFocus.Sources),
            Triple(DiscoverFocus.Chip(null), ready(all), DiscoverFocus.Chip(null)),
        ).forEach { (focus, state, expected) ->
            assertEquals(expected, DiscoverPresenter.list(state, content(problem).copy(focus = focus)).focus)
        }
        assertEquals(DiscoverFocus.Sources, DiscoverPresenter.list(ready(all), DiscoverUi.Loading(DiscoverFocus.Sources)).focus)
    }

    @Test fun aPageFollowsItsAppAndClosesWithoutIt() {
        val id = official.entry("two")
        val moved = document("two", site = "other.example")
        assertEquals(DiscoverDetailUi.Loading, DiscoverPresenter.detail(CatalogsState.Reading, id))
        assertEquals(DiscoverDetailUi.Gone, DiscoverPresenter.detail(CatalogsState.Unavailable, id))
        assertEquals(DiscoverDetailUi.Gone, DiscoverPresenter.detail(ready(source(official, "one")), id))
        listOf(all to "example.org", CatalogSource(official, CatalogSnapshot(moved.apps, 100)) to "other.example").forEach { (source, site) ->
            val page = DiscoverPresenter.detail(ready(source), id) as DiscoverDetailUi.Page
            assertEquals(site, page.entry.app.domain)
        }
    }

    @Test fun sourcesFocusARefreshAndNeverFallBackOnARemoval() {
        val third = CatalogRepository.parse("sample/other")!!
        val both = ready(all, source(community, "four"), source(third, "five"))
        val opened = DiscoverPresenter.sources(both) as SourcesUi.Content
        assertEquals(SourcesFocus.Refresh(official), opened.focus)
        listOf(
            Triple(SourcesFocus.Remove(community), both, SourcesFocus.Remove(community)),
            Triple(SourcesFocus.Remove(community), ready(all, source(third, "five")), SourcesFocus.Refresh(third)),
            Triple(SourcesFocus.Remove(third), ready(all, source(community, "four")), SourcesFocus.Refresh(community)),
            Triple(SourcesFocus.Refresh(community), ready(all), SourcesFocus.Refresh(official)),
            Triple(SourcesFocus.Add, ready(all), SourcesFocus.Add),
        ).forEach { (focus, state, expected) ->
            assertEquals(expected, (DiscoverPresenter.sources(state, opened.copy(focus = focus)) as SourcesUi.Content).focus)
        }
    }

    @Test fun anIdentityIsSeenOnceEachPartOfItWasShown() {
        val here = Identity(community, "https://example.org/one")
        val there = Identity(community, "https://example.org/two")
        listOf(
            listOf(Sight(here, 100, 0..99)) to true,
            listOf(Sight(here, 100, 0..98)) to false,
            listOf(Sight(here, 100, 1..99)) to false,
            listOf(Sight(here, 100, 0..59), Sight(here, 100, 40..99)) to true,
            listOf(Sight(here, 100, 60..99), Sight(here, 100, 0..59)) to true,
            listOf(Sight(here, 100, 0..39), Sight(here, 100, 60..99)) to false,
            listOf(Sight(here, 100, 0..39), Sight(here, 100, 60..99), Sight(here, 100, 30..70)) to true,
            listOf(Sight(here, 100, 0..59), Sight(here, 120, 60..119)) to false,
            listOf(Sight(here, 100, 0..99), Sight(there, 100, 0..59)) to false,
            listOf(Sight(there, 100, 0..99)) to false,
            listOf(Sight(here, 0, 0..0)) to false,
            emptyList<Sight>() to false,
        ).forEach { (sights, seen) ->
            val total = sights.fold(IdentitySight()) { known, sight -> known.saw(sight.shown, sight.height, sight.part) }
            assertEquals("$sights", seen, total.covers(here))
        }
    }

    private data class Sight(val shown: Identity, val height: Int, val part: IntRange)

    private fun ready(vararg sources: CatalogSource) = CatalogsState.Ready(sources.toList())
    private fun source(repository: CatalogRepository, vararg names: String) =
        CatalogSource(repository, CatalogSnapshot(document(*names).apps, 100))
    private fun content(state: CatalogsState) = DiscoverPresenter.list(state) as DiscoverUi.Content
    private fun select(content: DiscoverUi.Content, state: CatalogsState, category: CatalogCategory?) =
        DiscoverPresenter.select(content, state, category) as DiscoverUi.Content
    private fun saved(time: Long) = Phrase.Text(R.string.discovery_last_refresh, Phrase.Moment(time))
    private fun dated(state: Phrase) = Phrase.Joined(listOf(state, saved(100)), "\n")
    private fun entry(name: String) = DiscoverFocus.Entry(official.entry(name))
}
