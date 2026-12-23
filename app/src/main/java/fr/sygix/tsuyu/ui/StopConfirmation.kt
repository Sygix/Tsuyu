/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.theme.ActionButton
import fr.sygix.tsuyu.ui.theme.ActionVariant
import fr.sygix.tsuyu.ui.theme.ConfirmPanel
import fr.sygix.tsuyu.ui.theme.Hint
import fr.sygix.tsuyu.ui.theme.HintKey
import fr.sygix.tsuyu.ui.theme.TsuyuTheme

@Composable
fun StopConfirmation(onKeep: () -> Unit, onStop: () -> Unit) {
    Dialog(onKeep, DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false)) {
        TsuyuTheme {
            val keep = remember { FocusRequester() }
            val stop = remember { FocusRequester() }
            val hints = listOf(
                Hint(HintKey.Horizontal, stringResource(R.string.hint_browse)),
                Hint(HintKey.Center, stringResource(R.string.hint_choose)),
                Hint(HintKey.Back, stringResource(R.string.stop_keep_running)),
            )
            ConfirmPanel(stringResource(R.string.stop_confirm_title), stringResource(R.string.stop_confirm_body), hints, Modifier.testTag("stop-confirmation")) {
                ActionButton(
                    stringResource(R.string.stop_keep_running), onKeep,
                    Modifier.weight(1f).focusRequester(keep).focusProperties { right = stop }.testTag("stop-keep"), icon = R.drawable.ic_play_arrow,
                )
                ActionButton(
                    stringResource(R.string.stop_tsuyu), onStop,
                    Modifier.weight(1f).focusRequester(stop).focusProperties { left = keep }.testTag("stop-confirm"), ActionVariant.Danger, R.drawable.ic_pause,
                )
            }
            LaunchedEffect(Unit) { keep.requestFocus() }
        }
    }
}
