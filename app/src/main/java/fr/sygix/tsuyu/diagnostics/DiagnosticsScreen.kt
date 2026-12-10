/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.diagnostics

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.theme.*
import kotlinx.coroutines.flow.first

@Composable
internal fun DiagnosticsScreen(
    ui: DiagnosticsUi,
    onControl: (DiagnosticControl) -> Unit,
    onBack: () -> Unit,
    focused: (String) -> Unit,
) {
    val page = DiagnosticsPresentation.from(ui)
    BackHandler(onBack = onBack)
    TsuyuTheme {
        Row(
            Modifier.fillMaxSize().background(TsuyuColors.background)
                .padding(horizontal = TsuyuSpacing.horizontal, vertical = TsuyuSpacing.vertical)
                .testTag("diagnostics-screen"),
        ) {
            Column(
                Modifier.weight(0.55f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.gap),
            ) {
                BrandHeader(home = false)
                Text(ui.selected?.label ?: stringResource(R.string.diagnostics_title),
                    color = TsuyuColors.text, fontSize = TsuyuType.title, lineHeight = TsuyuType.titleLine,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("diagnostics-title"))
                ui.selected?.let { app ->
                    if (app.label != app.evidence.packageName) {
                        Text(app.evidence.packageName, color = TsuyuColors.secondary, fontSize = TsuyuType.supporting,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                page.body?.let {
                    Text(stringResource(it), color = TsuyuColors.secondary, fontSize = TsuyuType.body,
                        modifier = Modifier.testTag("diagnostics-body"))
                }
                page.statusText?.let { StatusSurface(stringResource(it), page.statusKind) }
                if (ui.status == DiagnosticsStatus.LOADING || ui.refreshing) OperationProgress()
                if (page.facts.isNotEmpty()) SupportingPanel {
                    page.facts.forEach { fact ->
                        Column(Modifier.testTag(fact.tag)) {
                            Text(stringResource(fact.label), color = TsuyuColors.secondary, fontSize = TsuyuType.supporting)
                            Text(stringResource(fact.value), color = if (fact.attention) TsuyuColors.error else TsuyuColors.text,
                                fontSize = TsuyuType.body, modifier = Modifier.testTag("${fact.tag}-value"))
                        }
                    }
                }
            }
            Spacer(Modifier.width(TsuyuSpacing.gutter))
            DiagnosticControls(page, onControl, focused, Modifier.weight(0.45f))
        }
    }
}

@Composable
private fun DiagnosticControls(
    page: DiagnosticsPresentation,
    onControl: (DiagnosticControl) -> Unit,
    focused: (String) -> Unit,
    modifier: Modifier,
) {
    val list = rememberLazyListState()
    val requester = remember { FocusRequester() }
    val controls = page.controls
    LazyColumn(
        modifier.fillMaxHeight().testTag("diagnostics-controls"),
        state = list,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.actionGap, Alignment.CenterVertically),
    ) {
        page.hint?.let { hint ->
            item(key = "diagnostics-hint") {
                Text(stringResource(hint), color = TsuyuColors.secondary, fontSize = TsuyuType.body,
                    modifier = Modifier.testTag("diagnostics-hint"))
            }
        }
        itemsIndexed(controls, key = { _, control -> control.id }) { index, control ->
            val target = if (control.id == page.initialFocus) Modifier.focusRequester(requester) else Modifier
            TvAction(
                control.app?.label ?: stringResource(control.label),
                { onControl(control) },
                Modifier.fillMaxWidth().testTag(control.tag).then(target)
                    .onFocusChanged { if (it.isFocused) focused(control.id) }
                    .focusProperties {
                        if (index == 0) up = FocusRequester.Cancel
                        if (index == controls.lastIndex) down = FocusRequester.Cancel
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    },
            )
        }
    }
    LaunchedEffect(controls.map { it.id }, page.initialFocus) {
        val target = page.initialFocus
        if (list.layoutInfo.visibleItemsInfo.none { it.key == target }) {
            val position = controls.indexOfFirst { it.id == target } + if (page.hint == null) 0 else 1
            list.scrollToItem(position)
            snapshotFlow { list.layoutInfo.visibleItemsInfo.any { it.key == target } }.first { it }
        }
        requester.requestFocus(FocusDirection.Enter)
    }
}
