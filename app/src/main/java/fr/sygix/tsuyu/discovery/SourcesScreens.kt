/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.Hints
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.TsuyuScaffold
import fr.sygix.tsuyu.ui.scaffold.focusKey
import fr.sygix.tsuyu.ui.scaffold.rememberScreenFocus
import fr.sygix.tsuyu.ui.theme.ActionButton
import fr.sygix.tsuyu.ui.theme.ActionVariant
import fr.sygix.tsuyu.ui.theme.AppState
import fr.sygix.tsuyu.ui.theme.LoadingVisual
import fr.sygix.tsuyu.ui.theme.NoticePanel
import fr.sygix.tsuyu.ui.theme.PanelRow
import fr.sygix.tsuyu.ui.theme.ScreenMessage
import fr.sygix.tsuyu.ui.theme.Severity
import fr.sygix.tsuyu.ui.theme.SplitContent
import fr.sygix.tsuyu.ui.theme.TipPanel
import fr.sygix.tsuyu.ui.theme.Tone
import fr.sygix.tsuyu.ui.theme.TsuyuColors
import fr.sygix.tsuyu.ui.theme.TsuyuSpacing
import fr.sygix.tsuyu.ui.theme.TsuyuType
import fr.sygix.tsuyu.ui.theme.TvTextField
import fr.sygix.tsuyu.ui.theme.severityOf

internal val SourcesFocus.key
    get() = when (this) {
        is SourcesFocus.Refresh -> FocusKey("sources-refresh-${repository.id}")
        is SourcesFocus.Remove -> FocusKey("sources-remove-${repository.id}")
        SourcesFocus.Add -> FocusKey("sources-add")
        SourcesFocus.Retry -> FocusKey("sources-retry")
    }

@Composable
internal fun SourcesScreen(ui: SourcesUi, frame: ScreenFrame, model: SourcesViewModel, openAdd: () -> Unit) {
    val focus = rememberScreenFocus(frame, ((ui as? SourcesUi.Content)?.focus ?: SourcesFocus.Retry).key)
    fun Modifier.tracked(control: SourcesFocus) = onFocusChanged { if (it.hasFocus) model.focused(control) }
    TsuyuScaffold(
        frame, focus, stringResource(R.string.discovery_sources),
        Hints(stringResource(R.string.hint_choose)), subtitle = stringResource(R.string.discovery_sources_body),
    ) {
        when (ui) {
            SourcesUi.Loading -> ScreenMessage(stringResource(R.string.discovery_loading), visual = { LoadingVisual() })
            SourcesUi.Unavailable -> ScreenMessage(stringResource(R.string.discovery_storage)) {
                ActionButton(
                    stringResource(R.string.discovery_retry), model::retry,
                    Modifier.focusKey(focus, SourcesFocus.Retry.key), icon = R.drawable.ic_refresh,
                )
            }
            is SourcesUi.Content -> {
                ui.sources.forEach { source -> key(source.repository) { SourceRow(source, model) { focusKey(focus, it.key).tracked(it) } } }
                ActionButton(
                    stringResource(R.string.discovery_add), openAdd,
                    Modifier.focusKey(focus, SourcesFocus.Add.key).tracked(SourcesFocus.Add), icon = R.drawable.ic_add,
                )
            }
        }
    }
}

@Composable
private fun SourceRow(source: CatalogSource, model: SourcesViewModel, control: @Composable Modifier.(SourcesFocus) -> Modifier) = PanelRow(
    sourceName(source.repository), source.status(),
    if (source.official) R.drawable.ic_verified else R.drawable.ic_group,
    if (source.official) Tone.Primary else Tone.Lilac,
    severity = if (source.problem == null || source.loading) Severity.None else severityOf(AppState.SavedListOnly),
) {
    ActionButton(
        stringResource(R.string.discovery_refresh), { model.refresh(source.repository) },
        Modifier.control(SourcesFocus.Refresh(source.repository)), icon = R.drawable.ic_refresh,
    )
    if (!source.official) ActionButton(
        stringResource(R.string.discovery_remove), { model.remove(source.repository) },
        Modifier.control(SourcesFocus.Remove(source.repository)), ActionVariant.Danger, R.drawable.ic_delete,
    )
}

@Composable
private fun CatalogSource.status() = when {
    loading -> stringResource(R.string.discovery_refreshing)
    problem != null -> stringResource(problem.message)
    snapshot?.apps?.isEmpty() == true -> stringResource(R.string.discovery_empty)
    official -> stringResource(R.string.discovery_official_note)
    else -> stringResource(R.string.discovery_community, "github.com")
}

@Composable
internal fun AddSourceScreen(ui: AddSourceUi, frame: ScreenFrame, input: (String) -> Unit, confirm: () -> Unit, added: () -> Unit) {
    val focus = rememberScreenFocus(frame, AddSourceControl.INPUT.key)
    if (ui.added && frame.onTop()) LaunchedEffect(Unit) { added() }
    if (ui.refusals > 0) LaunchedEffect(ui.refusals) { focus.request(ui.focus.key) }
    TsuyuScaffold(
        frame, focus, stringResource(R.string.discovery_add),
        Hints(stringResource(R.string.hint_choose)), subtitle = stringResource(R.string.discovery_add_body),
    ) {
        SplitContent(
            main = {
                TvTextField(
                    ui.input, input, stringResource(R.string.discovery_add_label), stringResource(R.string.discovery_add_hint),
                    { focus.request(AddSourceControl.CONFIRM.key) }, Modifier.focusKey(focus, AddSourceControl.INPUT.key), !ui.checking,
                )
                if (ui.checking) NoticePanel(stringResource(R.string.discovery_checking), severityOf(AppState.InProgress))
                if (ui.error != null) NoticePanel(stringResource(ui.error), severityOf(AppState.ActionFailed))
                ActionButton(
                    stringResource(R.string.discovery_confirm), confirm,
                    Modifier.focusKey(focus, AddSourceControl.CONFIRM.key), icon = R.drawable.ic_check,
                )
            },
            side = {
                TipPanel(stringResource(R.string.discovery_examples)) {
                    Example(R.string.discovery_example_name, R.string.discovery_example_name_value)
                    Example(R.string.discovery_example_address, R.string.discovery_example_address_value)
                }
            },
        )
    }
}

internal val AddSourceControl.key get() = FocusKey("add-source-$name")

@Composable
private fun Example(label: Int, value: Int) = Column(verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.xs)) {
    Text(stringResource(label), color = TsuyuColors.muted, style = TsuyuType.labelM)
    Text(stringResource(value), color = TsuyuColors.primary, style = TsuyuType.bodyL)
}
