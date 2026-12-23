/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.Hints
import fr.sygix.tsuyu.ui.scaffold.ScreenFocus
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.TsuyuScaffold
import fr.sygix.tsuyu.ui.scaffold.focusKey
import fr.sygix.tsuyu.ui.scaffold.rememberScreenFocus
import fr.sygix.tsuyu.ui.theme.AppRow
import fr.sygix.tsuyu.ui.theme.FilterChip
import fr.sygix.tsuyu.ui.theme.TsuyuColors
import fr.sygix.tsuyu.ui.theme.TsuyuSpacing
import fr.sygix.tsuyu.ui.theme.TsuyuType
import fr.sygix.tsuyu.ui.theme.appTone

private val ApplicationsFocus.key
    get() = when (this) {
        is ApplicationsFocus.Row -> FocusKey("application-$uid")
        is ApplicationsFocus.Chip -> FocusKey("applications-${filter.name}")
    }

@Composable
internal fun ApplicationsScreen(
    ui: ApplicationsUi,
    frame: ScreenFrame,
    onOpen: (Int) -> Unit,
    onSelect: (ApplicationsFilter) -> Unit,
    onFocus: (ApplicationsFocus) -> Unit,
    onRetry: () -> Unit,
    onStart: () -> Unit,
) {
    val main = when (ui) {
        is ApplicationsUi.Content -> ui.focus.key
        is ApplicationsUi.Message -> ui.message.focus
    }
    val focus = rememberScreenFocus(frame, main)
    TsuyuScaffold(
        frame, focus, stringResource(R.string.applications_title), Hints(stringResource(R.string.hint_choose), browse = ui is ApplicationsUi.Content),
        subtitle = stringResource(R.string.applications_subtitle), compact = true,
    ) {
        when (ui) {
            is ApplicationsUi.Message -> ApplicationsMessageBlock(ui.message, focus, onRetry, onStart)
            is ApplicationsUi.Content -> {
                Chips(ui, focus, onSelect, onFocus)
                Rows(ui, focus, onOpen, onFocus)
            }
        }
    }
}

@Composable
private fun Chips(ui: ApplicationsUi.Content, focus: ScreenFocus, onSelect: (ApplicationsFilter) -> Unit, onFocus: (ApplicationsFocus) -> Unit) {
    val selected = remember { FocusRequester() }
    Row(
        Modifier.focusProperties { onEnter = { if (requestedFocusDirection == FocusDirection.Up) selected.requestFocus() } }.focusGroup(),
        Arrangement.spacedBy(TsuyuSpacing.m),
    ) {
        ApplicationsFilter.entries.forEach { filter ->
            FilterChip(
                stringResource(filter.label), filter == ui.filter, { onSelect(filter) },
                (if (filter == ui.filter) Modifier.focusRequester(selected) else Modifier).target(ApplicationsFocus.Chip(filter), focus, onFocus),
                ui.groups.getValue(filter).size,
            )
        }
    }
}

@Composable
private fun Rows(ui: ApplicationsUi.Content, focus: ScreenFocus, onOpen: (Int) -> Unit, onFocus: (ApplicationsFocus) -> Unit) {
    if (ui.rows.isEmpty()) Text(stringResource(ui.filter.empty), color = TsuyuColors.muted, style = TsuyuType.bodyL)
    Column(verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.m)) {
        ui.rows.forEach { row ->
            key(row.uid) {
                AppRow(
                    row.names.joinToString(), stringResource(row.status.text), { onOpen(row.uid) }, appTone(row.packageName),
                    Modifier.target(ApplicationsFocus.Row(row.uid), focus, onFocus), row.status.severity,
                )
            }
        }
    }
}

@Composable
private fun Modifier.target(target: ApplicationsFocus, focus: ScreenFocus, onFocus: (ApplicationsFocus) -> Unit) =
    onFocusChanged { if (it.isFocused) onFocus(target) }.focusKey(focus, target.key)
