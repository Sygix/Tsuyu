/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.setup

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.scaffold.Chrome
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.Hints
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.TsuyuScaffold
import fr.sygix.tsuyu.ui.scaffold.focusKey
import fr.sygix.tsuyu.ui.scaffold.rememberScreenFocus
import fr.sygix.tsuyu.ui.theme.*

internal val SetupAction.key get() = FocusKey(name)

@Composable
internal fun SetupScreen(ui: SetupUi, frame: ScreenFrame, onBack: () -> Unit = {}, act: (SetupAction) -> Unit) {
    val focus = rememberScreenFocus(frame, ui.focus?.key)
    val hints = if (ui.page == SetupPage.PREPARING_RESTART) Hints(back = stringResource(R.string.first_launch_wait), browse = false) else Hints(
        center = stringResource(R.string.hint_choose).takeIf { ui.actions.isNotEmpty() },
        back = stringResource(when (ui.back) {
            SetupBack.LEAVES -> R.string.hint_back_home
            SetupBack.CANCELS -> R.string.first_launch_cancel
            SetupBack.PREVIOUS -> R.string.first_launch_previous
        }),
        browse = ui.actions.size > 1,
        horizontal = ui.actions.size == 2,
    )
    TsuyuScaffold(frame, focus, title = null, hints, chrome = Chrome.Dimmed, onBack = onBack) {
        val page = ui.page
        IllustratedPage(brush(page), { Picture(page) }, eyebrow = {
            ui.progress?.let { StepProgress(stringResource(R.string.first_launch_step, it.step, it.total), it.step, it.total) }
        }) {
            Text(stringResource(page.title), color = TsuyuColors.text, style = TsuyuType.display)
            if (ui.askedAgain) StatusLine(stringResource(R.string.first_launch_asked_again), Severity.Attention)
            Text(stringResource(page.body), color = TsuyuColors.muted, style = TsuyuType.bodyL)
            page.note?.let { Text(stringResource(it), color = TsuyuColors.muted, style = TsuyuType.labelM) }
            if (page == SetupPage.READY) PanelRow(
                stringResource(R.string.first_launch_restart_title), stringResource(R.string.first_launch_restart_body), R.drawable.ic_restart_alt, Tone.Sun,
            )
            if (page == SetupPage.PREPARING_RESTART) Row(horizontalArrangement = Arrangement.spacedBy(TsuyuSpacing.l), verticalAlignment = Alignment.CenterVertically) {
                LoadingVisual()
                Text(stringResource(R.string.first_launch_wait), color = TsuyuColors.text, style = TsuyuType.bodyL)
            }
            if (!ui.askedAgain && !largeText) Spacer(Modifier.height(TsuyuSpacing.xs))
            (if (page == SetupPage.WAITING) listOf(ui.actions.take(1), ui.actions.drop(1)) else listOf(ui.actions)).forEach { row ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(TsuyuSpacing.m)) {
                    row.forEach { action -> key(action) {
                        ActionButton(
                            if (action == SetupAction.RETURN) stringResource(action.label, ui.caller.orEmpty()) else stringResource(action.label),
                            { act(action) }, Modifier.focusKey(focus, action.key).then(if (row.size > 1) Modifier.weight(1f) else Modifier.width(ActionWidth)), icon = icon(action),
                        )
                    } }
                }
            }
        }
    }
}

@DrawableRes
private fun icon(action: SetupAction) = when (action) {
    SetupAction.BEGIN -> R.drawable.ic_arrow_forward
    SetupAction.SETTINGS -> R.drawable.ic_settings
    SetupAction.UNDERSTOOD, SetupAction.ENABLE_RESTART -> R.drawable.ic_check
    SetupAction.ASK_AGAIN, SetupAction.RETRY -> R.drawable.ic_refresh
    SetupAction.SHOW_REQUEST -> R.drawable.ic_open_in_new
    SetupAction.CANCEL -> R.drawable.ic_close
    SetupAction.LATER -> R.drawable.ic_schedule
    SetupAction.HOME -> R.drawable.ic_home
    SetupAction.RETURN -> R.drawable.ic_arrow_back
}

private fun brush(page: SetupPage) = when (page) {
    SetupPage.DEVELOPER -> illustration(Tone.Sun, Tone.Peach)
    SetupPage.DEBUGGING -> illustration(Tone.Mint, Tone.Primary)
    SetupPage.PREPARING_RESTART -> illustration(Tone.Sun, Tone.Primary)
    SetupPage.HELP, SetupPage.AUTHORIZE_AGAIN -> TsuyuGradients.panel
    SetupPage.DEBUGGING_UNKNOWN, SetupPage.SETTINGS_UNAVAILABLE, SetupPage.REFUSED, SetupPage.TIMED_OUT, SetupPage.DEBUGGING_MISSING,
    SetupPage.BUSY, SetupPage.PREPARATION_FAILED, SetupPage.START_FAILED, SetupPage.RESTART_FAILED,
    -> illustration(Tone.Peach, Tone.Neutral)
    SetupPage.WELCOME, SetupPage.CHECKING, SetupPage.WAITING, SetupPage.STARTING, SetupPage.READY, SetupPage.DONE, SetupPage.DONE_UNCONFIRMED,
    -> illustration(Tone.Primary, Tone.Lilac)
}

@Composable
private fun Picture(page: SetupPage) = when (page) {
    SetupPage.WELCOME, SetupPage.READY, SetupPage.DONE, SetupPage.DONE_UNCONFIRMED -> MascotBadge(size = MascotSize.Panel)
    SetupPage.HELP, SetupPage.AUTHORIZE_AGAIN -> DialogExample(
        stringResource(R.string.first_launch_example), stringResource(R.string.first_launch_example_title), stringResource(R.string.first_launch_example_always),
        stringResource(R.string.first_launch_example_allow), stringResource(R.string.first_launch_cancel),
    )
    SetupPage.DEVELOPER -> LargeBadge(R.drawable.ic_developer_mode, Tone.Sun)
    SetupPage.DEBUGGING -> LargeBadge(R.drawable.ic_usb, Tone.Mint)
    SetupPage.DEBUGGING_UNKNOWN -> LargeBadge(R.drawable.ic_question_mark, Tone.Peach, TsuyuShapes.cookie6)
    SetupPage.WAITING -> LargeBadge(R.drawable.ic_hourglass_top, Tone.Primary)
    SetupPage.CHECKING, SetupPage.STARTING -> LargeBadge(R.drawable.ic_progress_activity, Tone.Lilac, TsuyuShapes.cookie12)
    SetupPage.PREPARING_RESTART -> LargeBadge(R.drawable.ic_restart_alt, Tone.Sun)
    SetupPage.DEBUGGING_MISSING -> LargeBadge(R.drawable.ic_usb_off, Tone.Peach, TsuyuShapes.cookie6)
    SetupPage.REFUSED -> LargeBadge(R.drawable.ic_gpp_maybe, Tone.Peach, TsuyuShapes.cookie9)
    SetupPage.TIMED_OUT -> LargeBadge(R.drawable.ic_timer_off, Tone.Sun)
    SetupPage.SETTINGS_UNAVAILABLE, SetupPage.BUSY, SetupPage.PREPARATION_FAILED, SetupPage.START_FAILED, SetupPage.RESTART_FAILED ->
        LargeBadge(R.drawable.ic_warning, Tone.Peach, TsuyuShapes.cookie6)
}
