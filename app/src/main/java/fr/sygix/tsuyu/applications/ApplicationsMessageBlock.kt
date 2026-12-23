/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.ScreenFocus
import fr.sygix.tsuyu.ui.scaffold.focusKey
import fr.sygix.tsuyu.ui.theme.ActionButton
import fr.sygix.tsuyu.ui.theme.BadgeSize
import fr.sygix.tsuyu.ui.theme.IconBadge
import fr.sygix.tsuyu.ui.theme.LoadingVisual
import fr.sygix.tsuyu.ui.theme.MascotBadge
import fr.sygix.tsuyu.ui.theme.ScreenMessage
import fr.sygix.tsuyu.ui.theme.Tone
import fr.sygix.tsuyu.ui.theme.TsuyuShapes

private val MessageAction = FocusKey("applications-message-action")

internal val ApplicationsMessage.focus get() = MessageAction.takeIf { action != null }

@Composable
internal fun ApplicationsMessageBlock(message: ApplicationsMessage, focus: ScreenFocus, onRetry: () -> Unit, onStart: () -> Unit) {
    ScreenMessage(
        stringResource(message.title),
        message = message.body?.let { stringResource(it) },
        visual = {
            when (message) {
                ApplicationsMessage.LOADING -> LoadingVisual()
                ApplicationsMessage.EMPTY -> MascotBadge()
                ApplicationsMessage.STOPPED -> IconBadge(R.drawable.ic_stop_circle, Tone.Neutral, size = BadgeSize.Message, shape = TsuyuShapes.cookie12)
                ApplicationsMessage.UNAVAILABLE -> IconBadge(R.drawable.ic_error, Tone.Error, size = BadgeSize.Message, shape = TsuyuShapes.cookie9)
            }
        },
        action = message.action?.let { label ->
            {
                val stopped = message == ApplicationsMessage.STOPPED
                ActionButton(
                    stringResource(label), if (stopped) onStart else onRetry, Modifier.focusKey(focus, MessageAction),
                    icon = if (stopped) R.drawable.ic_play_arrow else R.drawable.ic_refresh,
                )
            }
        },
    )
}
