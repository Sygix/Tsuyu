/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.Hints
import fr.sygix.tsuyu.ui.scaffold.ScreenFocus
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.TsuyuScaffold
import fr.sygix.tsuyu.ui.scaffold.focusKey
import fr.sygix.tsuyu.ui.scaffold.rememberScreenFocus
import fr.sygix.tsuyu.ui.theme.ActionButton
import fr.sygix.tsuyu.ui.theme.ActionVariant
import fr.sygix.tsuyu.ui.theme.AppRow
import fr.sygix.tsuyu.ui.theme.FilterChip
import fr.sygix.tsuyu.ui.theme.LoadingVisual
import fr.sygix.tsuyu.ui.theme.PanelRow
import fr.sygix.tsuyu.ui.theme.ScreenMessage
import fr.sygix.tsuyu.ui.theme.Tone
import fr.sygix.tsuyu.ui.theme.TsuyuSpacing
import fr.sygix.tsuyu.ui.theme.appTone
import java.text.DateFormat
import java.util.Date

internal val DiscoverFocus.key
    get() = when (this) {
        is DiscoverFocus.Entry -> FocusKey("discover-entry-$id")
        is DiscoverFocus.Chip -> FocusKey("discover-chip-${category?.name ?: "ALL"}")
        DiscoverFocus.Retry -> FocusKey("discover-retry")
        DiscoverFocus.Sources -> FocusKey("discover-sources")
    }

private val DiscoverUi.sourcesKey
    get() = when {
        focus == DiscoverFocus.Sources || this is DiscoverUi.Content -> DiscoverFocus.Sources.key
        this is DiscoverUi.Loading -> FocusKey("discover-sources-loading")
        else -> FocusKey("discover-sources-empty")
    }

private val DiscoverUi.main
    get() = focus?.key ?: if (this is DiscoverUi.Loading) sourcesKey else DiscoverFocus.Retry.key

@Composable
internal fun DiscoverScreen(
    ui: DiscoverUi,
    frame: ScreenFrame,
    model: DiscoverViewModel,
    openEntry: (String) -> Unit,
    openSources: () -> Unit,
) {
    val focus = rememberScreenFocus(frame, ui.main)
    val content = ui as? DiscoverUi.Content
    TsuyuScaffold(
        frame, focus, stringResource(R.string.discovery_title), Hints(stringResource(R.string.hint_choose), horizontal = ui.focus is DiscoverFocus.Chip),
        subtitle = content?.let { pluralStringResource(R.plurals.discovery_count, it.total, it.total) } ?: stringResource(R.string.discovery_subtitle),
    ) {
        fun Modifier.tracked(control: DiscoverFocus) = onFocusChanged { if (it.hasFocus) model.focused(control) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(TsuyuSpacing.m), Alignment.CenterVertically) {
            val selected = DiscoverFocus.Chip(content?.category).key
            FlowRow(
                Modifier.weight(1f).focusProperties {
                    onEnter = { if (requestedFocusDirection == FocusDirection.Up || requestedFocusDirection == FocusDirection.Down) focus.enter(selected) }
                }.focusGroup(),
                Arrangement.spacedBy(TsuyuSpacing.m), Arrangement.spacedBy(TsuyuSpacing.s),
            ) {
                content?.chips?.forEach { chip ->
                    val control = DiscoverFocus.Chip(chip.category)
                    FilterChip(
                        stringResource(chip.label), chip.category == content.category, { model.select(chip.category) },
                        Modifier.focusKey(focus, control.key).tracked(control), chip.count,
                    )
                }
            }
            ActionButton(
                stringResource(R.string.discovery_sources),
                {
                    model.openingSources()
                    openSources()
                },
                Modifier.focusKey(focus, ui.sourcesKey).tracked(DiscoverFocus.Sources), ActionVariant.Text, R.drawable.ic_tune,
            )
        }
        val retry: @Composable () -> Unit = {
            ActionButton(
                stringResource(R.string.discovery_retry), model::retry,
                Modifier.focusKey(focus, DiscoverFocus.Retry.key).tracked(DiscoverFocus.Retry), icon = R.drawable.ic_refresh,
            )
        }
        when (ui) {
            is DiscoverUi.Loading -> ScreenMessage(
                stringResource(R.string.discovery_loading), Modifier.padding(top = TsuyuSpacing.xxl), visual = { LoadingVisual() },
            )
            is DiscoverUi.Empty -> ScreenMessage(stringResource(ui.problem?.message ?: R.string.discovery_empty), action = retry)
            is DiscoverUi.Content -> {
                ui.failure?.let { FailureBanner(it, retry) }
                if (ui.entries.isEmpty()) ScreenMessage(stringResource(R.string.discovery_category_empty))
                Entries(ui.entries, focus, model, openEntry)
            }
        }
    }
}

@Composable
private fun FailureBanner(failure: SourceFailure, retry: @Composable () -> Unit) {
    val title: String
    val note: String
    if (failure.savedAt == null) {
        title = stringResource(R.string.discovery_source_unavailable, sourceName(failure.repository))
        note = stringResource(failure.problem.message)
    } else {
        title = stringResource(R.string.discovery_saved_shown)
        note = stringResource(R.string.discovery_last_refresh, dateTime(failure.savedAt))
    }
    PanelRow(title, if (failure.retrying) stringResource(R.string.discovery_refreshing) else note, R.drawable.ic_cloud_off, Tone.Sun) { retry() }
}

@Composable
private fun Entries(entries: List<CatalogEntry>, focus: ScreenFocus, model: DiscoverViewModel, openEntry: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.m)) {
        entries.forEach { entry ->
            key(entry.id) {
                val control = DiscoverFocus.Entry(entry.id)
                AppRow(
                    entry.app.name, entry.supporting(), { openEntry(entry.id) }, appTone(entry.app.packageName),
                    Modifier.focusKey(focus, control.key).onFocusChanged { if (it.hasFocus) model.focused(control) },
                )
            }
        }
    }
}

@Composable
private fun CatalogEntry.supporting(): String {
    val category = stringResource(app.category.label)
    val source = if (repository == CatalogRepository.official) category else stringResource(R.string.discovery_community, category)
    return "$source · ${app.summary}"
}

@Composable
internal fun sourceName(repository: CatalogRepository) =
    if (repository == CatalogRepository.official) stringResource(R.string.discovery_official_name) else repository.id

@Composable
private fun dateTime(time: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale, time) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(time)) }
}
