/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.Hints
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.ScreenRows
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
        is DiscoverFocus.Entry -> FocusKey("$ENTRY_KEY$id")
        is DiscoverFocus.Chip -> FocusKey("discover-chip-${category?.name ?: "ALL"}")
        DiscoverFocus.Retry -> FocusKey("discover-retry")
        DiscoverFocus.Sources -> FocusKey("discover-sources")
    }

internal fun restoredEntry(key: FocusKey?) =
    key?.id?.takeIf { it.startsWith(ENTRY_KEY) }?.let { DiscoverFocus.Entry(it.removePrefix(ENTRY_KEY)) }

private const val ENTRY_KEY = "discover-entry-"

private val DiscoverUi.sourcesKey
    get() = if (this is DiscoverUi.Loading && focus == null) FocusKey("discover-sources-loading") else DiscoverFocus.Sources.key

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
    val chips = remember { DiscoverPresenter.categories.map { DiscoverFocus.Chip(it).key } }
    val onChips by remember { derivedStateOf { focus.current in chips } }
    @Composable fun Modifier.tracked(control: DiscoverFocus) = focusKey(focus, control.key).onFocusChanged { if (it.hasFocus) model.focused(control) }
    TsuyuScaffold(
        frame, focus, stringResource(R.string.discovery_title), Hints(stringResource(R.string.hint_choose), horizontal = onChips),
        subtitle = content?.let { pluralStringResource(R.plurals.discovery_count, it.total, it.total) } ?: stringResource(R.string.discovery_subtitle),
        compact = true,
        rows = ScreenRows(rememberRows(content)) {
            items(content?.entries.orEmpty(), { it.id }, { "app" }) { entry ->
                AppRow(
                    entry.app.name, DiscoverPresenter.supporting(entry).text(), { openEntry(entry.id) }, appTone(entry.app.packageName),
                    Modifier.tracked(DiscoverFocus.Entry(entry.id)),
                )
            }
        },
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(TsuyuSpacing.m), Alignment.CenterVertically) {
            val selected = remember { FocusRequester() }
            FlowRow(
                Modifier.weight(1f).focusProperties {
                    onEnter = { if (requestedFocusDirection == FocusDirection.Up || requestedFocusDirection == FocusDirection.Down) selected.requestFocus() }
                }.focusGroup(),
                Arrangement.spacedBy(TsuyuSpacing.m), Arrangement.spacedBy(TsuyuSpacing.s),
            ) {
                content?.chips?.forEach { chip ->
                    FilterChip(
                        stringResource(chip.label), chip.category == content.category, { model.select(chip.category) },
                        Modifier.tracked(DiscoverFocus.Chip(chip.category)).then(if (chip.category == content.category) Modifier.focusRequester(selected) else Modifier), chip.count,
                    )
                }
            }
            ActionButton(
                stringResource(R.string.discovery_sources),
                {
                    model.openingSources()
                    openSources()
                },
                Modifier.focusKey(focus, ui.sourcesKey).onFocusChanged { if (it.hasFocus) model.focused(DiscoverFocus.Sources) },
                ActionVariant.Text, R.drawable.ic_tune,
            )
        }
        val retry: @Composable () -> Unit = {
            ActionButton(stringResource(R.string.discovery_retry), model::retry, Modifier.tracked(DiscoverFocus.Retry), icon = R.drawable.ic_refresh)
        }
        when (ui) {
            is DiscoverUi.Loading -> ScreenMessage(
                stringResource(R.string.discovery_loading), Modifier.padding(top = TsuyuSpacing.xxl), visual = { LoadingVisual() },
            )
            is DiscoverUi.Empty -> ScreenMessage(
                stringResource(if (ui.retrying) R.string.discovery_loading else ui.problem?.message ?: R.string.discovery_empty), action = retry,
            )
            is DiscoverUi.Content -> {
                ui.banner?.let { banner -> PanelRow(banner.title.text(), banner.note.text(), R.drawable.ic_cloud_off, Tone.Sun) { retry() } }
                if (ui.entries.isEmpty()) ScreenMessage(stringResource(R.string.discovery_category_empty))
            }
        }
    }
}

@Composable
private fun rememberRows(content: DiscoverUi.Content?): LazyListState {
    val rows = rememberLazyListState()
    val late = remember { content == null }
    if (late && content != null) {
        val start = remember { content.entries.indexOfFirst { DiscoverFocus.Entry(it.id) == content.focus } }
        DisposableEffect(Unit) {
            if (start > 0) rows.requestScrollToItem(start + 1)
            onDispose {}
        }
    }
    return rows
}

@Composable
internal fun Phrase.text(): String = when (this) {
    is Phrase.Text -> if (value == null) stringResource(id) else stringResource(id, value.text())
    is Phrase.Name -> value
    is Phrase.Moment -> {
        val locale = LocalConfiguration.current.locales[0]
        remember(locale, time) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(time)) }
    }
    is Phrase.Joined -> parts.map { it.text() }.joinToString(separator)
}
