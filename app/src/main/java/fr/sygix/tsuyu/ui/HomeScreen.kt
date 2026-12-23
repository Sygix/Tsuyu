/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.theme.*

@Composable
fun HomeScreen(ui: HomeUi, active: Boolean = true, onAction: (Action) -> Unit) {
    StateScreen(ui, onAction, home = true, requestFocus = active && !ui.confirmStop) {
        ui.notice?.let { StatusSurface(stringResource(R.string.update_installed, it), StatusKind.ACTIVE, Modifier.testTag("update-notice")) }
        if (ui.updateBlocked) StatusSurface(stringResource(R.string.update_blocked_home), StatusKind.ATTENTION, Modifier.testTag("update-blocked"))
        ui.persistenceStatus?.let {
            StatusSurface(stringResource(it), if (ui.persistenceAttention) StatusKind.ATTENTION else StatusKind.ACTIVE, Modifier.testTag("persistence-status"))
        }
        if (ui.manualPause) StatusSurface(stringResource(R.string.stop_paused), StatusKind.NEUTRAL, Modifier.testTag("manual-pause"))
    }
    if (ui.confirmStop) StopConfirmation(onAction)
}

@Composable
private fun StopConfirmation(onAction: (Action) -> Unit) {
    Dialog(onDismissRequest = { onAction(Action.KEEP_RUNNING) }, properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false)) {
        TsuyuTheme {
            val keep = remember { FocusRequester() }
            val stop = remember { FocusRequester() }
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxWidth(0.82f)
                    .onPreviewKeyEvent {
                        if (it.key != Key.Back) false else {
                            if (it.type == KeyEventType.KeyUp) onAction(Action.KEEP_RUNNING)
                            true
                        }
                    }
                    .background(TsuyuColors.raised, RoundedCornerShape(TsuyuSpacing.panelRadius))
                    .padding(32.dp).testTag("stop-confirmation"),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Text(stringResource(R.string.stop_confirm_title), fontSize = TsuyuType.title, color = TsuyuColors.text)
                Text(stringResource(R.string.stop_confirm_body), fontSize = TsuyuType.body, color = TsuyuColors.secondary)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    TvAction(stringResource(R.string.stop_keep_running), { onAction(Action.KEEP_RUNNING) },
                        Modifier.weight(1f).testTag("stop-keep").focusRequester(keep).focusProperties {
                            left = FocusRequester.Cancel; right = stop; up = FocusRequester.Cancel; down = FocusRequester.Cancel
                        })
                    TvAction(stringResource(R.string.stop_tsuyu), { onAction(Action.CONFIRM_STOP) },
                        Modifier.weight(1f).testTag("stop-confirm").focusRequester(stop).focusProperties {
                            left = keep; right = FocusRequester.Cancel; up = FocusRequester.Cancel; down = FocusRequester.Cancel
                        }, destructive = true)
                }
            }
            LaunchedEffect(Unit) { keep.requestFocus(FocusDirection.Enter) }
        }
    }
}

@Composable
fun StateScreen(ui: ScreenUi, onAction: (Action) -> Unit, home: Boolean = false, requestFocus: Boolean = true, details: @Composable ColumnScope.() -> Unit = {}) {
    val focusable = ui.controls.filter { it.enabled }
    val requesters = remember(ui.controls.map { it.id }) { ui.controls.associate { it.id to FocusRequester() } }
    TsuyuTheme {
        Row(
            Modifier.fillMaxSize().background(TsuyuColors.background)
                .padding(horizontal = TsuyuSpacing.horizontal, vertical = TsuyuSpacing.vertical)
                .testTag("screen-${ui.screen.name.lowercase()}"),
        ) {
            Column(Modifier.weight(0.55f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.gap)) {
                BrandHeader(home)
                Spacer(Modifier.height(8.dp))
                Text(localized(ui.title, ui.titleArgs), fontSize = TsuyuType.title, lineHeight = TsuyuType.titleLine, color = TsuyuColors.text, modifier = Modifier.testTag("state-title"))
                Text(localized(ui.body, ui.bodyArgs), fontSize = TsuyuType.body, color = TsuyuColors.secondary, modifier = Modifier.testTag("state-body"))
                if (ui.busy) OperationProgress(Modifier.padding(vertical = 8.dp))
                details()
            }
            Spacer(Modifier.width(TsuyuSpacing.gutter))
            Column(
                Modifier.weight(0.45f).fillMaxHeight().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.actionGap, Alignment.CenterVertically),
            ) {
                ui.controls.forEach { control ->
                    key(control.id) {
                        val index = focusable.indexOf(control)
                        TvAction(
                            localized(control.label, control.args), { onAction(control.action) },
                            Modifier.fillMaxWidth().testTag(control.id)
                                .focusRequester(requesters.getValue(control.id))
                                .focusProperties {
                                    up = focusable.getOrNull(index - 1)?.let { requesters.getValue(it.id) } ?: FocusRequester.Cancel
                                    down = focusable.getOrNull(index + 1)?.let { requesters.getValue(it.id) } ?: FocusRequester.Cancel
                                    left = FocusRequester.Cancel; right = FocusRequester.Cancel
                                },
                            enabled = control.enabled,
                        )
                    }
                }
            }
        }
        LaunchedEffect(ui.screen, ui.focus, requesters, focusable.map { it.id }, requestFocus) {
            if (!requestFocus) return@LaunchedEffect
            val target = requesters[ui.focus]?.takeIf { focusable.any { it.id == ui.focus } }
            if (target?.requestFocus(FocusDirection.Enter) != true) {
                focusable.firstOrNull()?.let { requesters.getValue(it.id).requestFocus(FocusDirection.Enter) }
            }
        }
    }
}

@Composable
fun localized(resource: Int, args: List<Any>): String =
    stringResource(resource, *args.map { if (it is Int) stringResource(it) else it }.toTypedArray())
