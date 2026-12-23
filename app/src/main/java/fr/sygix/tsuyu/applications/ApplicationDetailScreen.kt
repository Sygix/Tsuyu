/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import android.icu.text.ListFormatter
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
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
import fr.sygix.tsuyu.ui.theme.ActionButton
import fr.sygix.tsuyu.ui.theme.ActionVariant
import fr.sygix.tsuyu.ui.theme.AppHeader
import fr.sygix.tsuyu.ui.theme.ConnectionStep
import fr.sygix.tsuyu.ui.theme.InfoPanel
import fr.sygix.tsuyu.ui.theme.SplitContent
import fr.sygix.tsuyu.ui.theme.StepState
import fr.sygix.tsuyu.ui.theme.Tone
import fr.sygix.tsuyu.ui.theme.TsuyuColors
import fr.sygix.tsuyu.ui.theme.TsuyuType
import fr.sygix.tsuyu.ui.theme.appTone

private val ApplicationAction.key get() = FocusKey("application-action-$name")

@Composable
internal fun ApplicationDetailScreen(
    ui: ApplicationDetailUi,
    frame: ScreenFrame,
    onAction: (ApplicationAction) -> Unit,
    onFocus: (ApplicationAction) -> Unit,
    onRetry: () -> Unit,
    onStart: () -> Unit,
) {
    val page = ui as? ApplicationDetailUi.Page
    val main = when (ui) {
        ApplicationDetailUi.Closed -> null
        is ApplicationDetailUi.Message -> ui.message.focus
        is ApplicationDetailUi.Page -> ui.focus.key
    }
    val focus = rememberScreenFocus(frame, main)
    val title = if (page == null) stringResource(R.string.applications_title) else null
    TsuyuScaffold(frame, focus, title, Hints(stringResource(R.string.hint_choose), browse = page != null && page.actions.size > 1)) {
        when (ui) {
            ApplicationDetailUi.Closed -> Unit
            is ApplicationDetailUi.Message -> ApplicationsMessageBlock(ui.message, focus, onRetry, onStart)
            is ApplicationDetailUi.Page -> {
                AppHeader(ui.names.joinToString(), stringResource(ui.access.text), appTone(ui.packageName))
                SplitContent(main = { Connection(ui) }, side = { Actions(ui, focus, onAction, onFocus) })
            }
        }
    }
}

@Composable
private fun Connection(page: ApplicationDetailUi.Page) {
    val look = page.card.look
    val names = ListFormatter.getInstance().format(page.names)
    InfoPanel(
        stringResource(page.card.title), look.icon, look.tone,
        eyebrow = stringResource(R.string.applications_connection),
        body = stringResource(if (page.names.size > 1) page.card.groupBody else page.card.body, names),
        tone = if (look.tone == Tone.Mint) Tone.Mint else Tone.Neutral,
    ) {
        page.steps.forEach { ConnectionStep(stringResource(it.text), it.result.state) }
    }
}

@Composable
private fun Actions(
    page: ApplicationDetailUi.Page,
    focus: ScreenFocus,
    onAction: (ApplicationAction) -> Unit,
    onFocus: (ApplicationAction) -> Unit,
) {
    page.actions.forEach { action ->
        key(action) {
            val refreshing = action == ApplicationAction.REFRESH && page.refreshing
            ActionButton(
                stringResource(if (refreshing) R.string.applications_refreshing else action.label), { onAction(action) },
                Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFocus(action) }.focusKey(focus, action.key, returns = action.variant != ActionVariant.Danger),
                action.variant, action.icon,
            )
        }
    }
    page.note?.let { Text(stringResource(it), color = TsuyuColors.muted, style = TsuyuType.labelM) }
}

private class CardLook(@param:DrawableRes val icon: Int, val tone: Tone)

private val ConnectionCard.look
    get() = when (this) {
        ConnectionCard.WORKING -> CardLook(R.drawable.ic_link, Tone.Mint)
        ConnectionCard.GROUP_WORKING -> CardLook(R.drawable.ic_group, Tone.Mint)
        ConnectionCard.WAITING -> CardLook(R.drawable.ic_hourglass_top, Tone.Sun)
        ConnectionCard.NOT_ASKED, ConnectionCard.CONNECTED_NOT_ASKED -> CardLook(R.drawable.ic_touch_app, Tone.Primary)
        ConnectionCard.FAILED -> CardLook(R.drawable.ic_link_off, Tone.Error)
        ConnectionCard.LOST -> CardLook(R.drawable.ic_link_off, Tone.Sun)
        ConnectionCard.REFUSED -> CardLook(R.drawable.ic_block, Tone.Sun)
        ConnectionCard.REVOKE_INCOMPLETE -> CardLook(R.drawable.ic_block, Tone.Error)
        ConnectionCard.UNVERIFIED -> CardLook(R.drawable.ic_question_mark, Tone.Sun)
    }

private val StepResult.state
    get() = when (this) {
        StepResult.DONE -> StepState.Done
        StepResult.SEEN -> StepState.Seen
        StepResult.MISSING -> StepState.Waiting
        StepResult.ATTENTION -> StepState.Attention
        StepResult.FAILURE -> StepState.Failed
    }

private val ApplicationAction.variant
    get() = if (this == ApplicationAction.REVOKE || this == ApplicationAction.FINISH_REVOKE) ActionVariant.Danger else ActionVariant.Primary

private val ApplicationAction.icon
    get() = when (this) {
        ApplicationAction.REFRESH -> R.drawable.ic_refresh
        ApplicationAction.REVOKE -> R.drawable.ic_block
        ApplicationAction.FINISH_REVOKE -> R.drawable.ic_delete_forever
        ApplicationAction.RESET -> R.drawable.ic_lock_open
    }
