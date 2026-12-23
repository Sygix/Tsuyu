/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.help

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.host.Problem
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.Hints
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.TsuyuScaffold
import fr.sygix.tsuyu.ui.scaffold.focusKey
import fr.sygix.tsuyu.ui.scaffold.rememberScreenFocus
import fr.sygix.tsuyu.ui.theme.ActionButton
import fr.sygix.tsuyu.ui.theme.AppRow
import fr.sygix.tsuyu.ui.theme.AppState
import fr.sygix.tsuyu.ui.theme.BadgeSize
import fr.sygix.tsuyu.ui.theme.ChoiceRow
import fr.sygix.tsuyu.ui.theme.IconBadge
import fr.sygix.tsuyu.ui.theme.InfoPanel
import fr.sygix.tsuyu.ui.theme.NoticePanel
import fr.sygix.tsuyu.ui.theme.SplitContent
import fr.sygix.tsuyu.ui.theme.TipPanel
import fr.sygix.tsuyu.ui.theme.Tone
import fr.sygix.tsuyu.ui.theme.TsuyuColors
import fr.sygix.tsuyu.ui.theme.TsuyuShapes
import fr.sygix.tsuyu.ui.theme.TsuyuSpacing
import fr.sygix.tsuyu.ui.theme.TsuyuType
import fr.sygix.tsuyu.ui.theme.severityOf

internal val troubleshootingKey = FocusKey("help-troubleshooting")
internal val linkKey = FocusKey("help-link")
internal val Problem.focusKey get() = FocusKey("help-problem-$name")

private class Step(@param:StringRes val text: Int, @param:DrawableRes val icon: Int, val tone: Tone, val shape: Shape)

private val steps = listOf(
    Step(R.string.help_step_enable, R.drawable.ic_usb, Tone.Mint, TsuyuShapes.cookie12),
    Step(R.string.help_step_allow, R.drawable.ic_verified_user, Tone.Primary, TsuyuShapes.cookie9),
    Step(R.string.help_step_keep, R.drawable.ic_toggle_on, Tone.Sun, TsuyuShapes.cookie6),
    Step(R.string.help_step_restart, R.drawable.ic_restart_alt, Tone.Lilac, TsuyuShapes.cookie12),
)

@Composable
internal fun HelpScreen(frame: ScreenFrame, onTroubleshooting: () -> Unit) {
    val focus = rememberScreenFocus(frame, troubleshootingKey)
    TsuyuScaffold(frame, focus, stringResource(R.string.help_title), Hints(stringResource(R.string.hint_choose)), subtitle = stringResource(R.string.help_subtitle)) {
        steps.withIndex().chunked(2).forEach { pair ->
            PairRow {
                pair.forEach { (index, step) -> StepPanel(index + 1, step, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
        AppRow(
            stringResource(R.string.help_troubleshooting), stringResource(R.string.help_troubleshooting_note), onTroubleshooting,
            Tone.Neutral, Modifier.focusKey(focus, troubleshootingKey),
        ) { IconBadge(R.drawable.ic_build, Tone.Sun, size = BadgeSize.App, shape = TsuyuShapes.cookie9) }
    }
}

@Composable
private fun StepPanel(number: Int, step: Step, modifier: Modifier) = InfoPanel(modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(TsuyuSpacing.m)) {
        IconBadge(step.icon, step.tone, shape = step.shape)
        Text(stringResource(step.text), Modifier.weight(1f), TsuyuColors.text, style = TsuyuType.bodyL)
        Text("$number", color = TsuyuColors.muted, style = TsuyuType.titleL)
    }
}

@Composable
internal fun TroubleshootingScreen(frame: ScreenFrame, onProblem: (Problem) -> Unit) {
    val focus = rememberScreenFocus(frame, Problem.entries.first().focusKey)
    TsuyuScaffold(frame, focus, stringResource(R.string.help_troubleshooting), Hints(stringResource(R.string.hint_choose), horizontal = true), subtitle = stringResource(R.string.help_list_subtitle)) {
        Problem.entries.chunked(2).forEach { pair ->
            PairRow {
                pair.forEach { problem ->
                    val ui = HelpPresenter.problem(problem)
                    ChoiceRow(
                        stringResource(ui.title), ui.icon, ui.tone, { onProblem(problem) },
                        Modifier.weight(1f).fillMaxHeight().focusKey(focus, problem.focusKey),
                    )
                }
            }
        }
    }
}

@Composable
internal fun ProblemScreen(frame: ScreenFrame, problem: Problem, onLink: (HelpLink, failed: () -> Unit) -> Unit) {
    val ui = HelpPresenter.problem(problem)
    val focus = rememberScreenFocus(frame, linkKey)
    var failed by rememberSaveable { mutableStateOf(false) }
    val subtitle = if (ui.link == HelpLink.APPLICATIONS) R.string.help_app_subtitle else R.string.help_startup_subtitle
    TsuyuScaffold(frame, focus, stringResource(R.string.help_troubleshooting), Hints(stringResource(R.string.hint_choose)), subtitle = stringResource(subtitle)) {
        SplitContent(
            main = {
                InfoPanel(stringResource(ui.title), ui.icon, ui.tone, body = stringResource(ui.body))
                if (failed) NoticePanel(stringResource(R.string.help_settings_failed), severityOf(AppState.ActionFailed))
            },
            side = {
                ActionButton(
                    stringResource(ui.link.label),
                    {
                        failed = false
                        onLink(ui.link) { failed = true }
                    },
                    Modifier.fillMaxWidth().focusKey(focus, linkKey), icon = ui.link.icon,
                )
                TipPanel(stringResource(R.string.help_next)) {
                    Text(stringResource(ui.next), color = TsuyuColors.muted, style = TsuyuType.labelM)
                }
            },
        )
    }
}

private val ProblemUi.tone get() = severityOf(state).tone ?: Tone.Neutral

@Composable
private fun PairRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(TsuyuSpacing.l), content = content)
