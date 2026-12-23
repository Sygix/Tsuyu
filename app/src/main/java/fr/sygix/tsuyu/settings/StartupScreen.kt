/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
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
import fr.sygix.tsuyu.ui.theme.SettingRow
import fr.sygix.tsuyu.ui.theme.SplitContent
import fr.sygix.tsuyu.ui.theme.StatusPanel
import fr.sygix.tsuyu.ui.theme.Tone
import fr.sygix.tsuyu.ui.theme.TsuyuColors
import fr.sygix.tsuyu.ui.theme.TsuyuType

private val expiryKey = FocusKey("startup-expiry")
private val StartupAction.key get() = FocusKey("startup-${name.lowercase()}")
private val ExpiryAction.key get() = FocusKey("expiry-${name.lowercase()}")

@Composable
internal fun StartupScreen(ui: StartupUi, frame: ScreenFrame, onExpiry: () -> Unit, onAct: (StartupAction) -> Unit) {
    val focus = rememberScreenFocus(frame, ui.focus?.key ?: expiryKey.takeIf { ui.expiry != null })
    TsuyuScaffold(
        frame, focus, stringResource(R.string.settings_startup), Hints(stringResource(R.string.hint_choose)),
        subtitle = stringResource(R.string.settings_startup_subtitle),
    ) {
        SplitContent(main = {
            StatusPanel(
                stringResource(ui.card.title), stringResource(ui.card.body), ui.card.icon,
                if (ui.card == StartupCard.OFF) Tone.Sun else ui.card.status.tone(Tone.Sun),
                when (ui.card) {
                    StartupCard.ON, StartupCard.RESTARTED -> Tone.Sun
                    StartupCard.PAUSED, StartupCard.PAUSED_OFF -> Tone.Night
                    else -> Tone.Neutral
                },
            )
            ui.expiry?.let {
                SettingRow(stringResource(R.string.settings_expiry_title), stringResource(it), Modifier.focusKey(focus, expiryKey), onExpiry)
            }
        }) {
            ui.actions.forEach { action ->
                key(action) {
                    ActionButton(
                        stringResource(action.label), { onAct(action) },
                        Modifier.fillMaxWidth().focusKey(focus, action.key, returns = action != StartupAction.DISABLE), icon = action.icon,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ExpiryScreen(ui: ExpiryUi, frame: ScreenFrame, onAct: (ExpiryAction) -> Unit) {
    val focus = rememberScreenFocus(frame, ui.actions.firstOrNull()?.key)
    TsuyuScaffold(
        frame, focus, stringResource(R.string.settings_expiry_title), Hints(stringResource(R.string.hint_choose)),
        subtitle = stringResource(R.string.settings_expiry_subtitle),
    ) {
        SplitContent(main = {
            StatusPanel(
                stringResource(ui.card.title), stringResource(ui.card.body), ui.card.icon, ui.card.status.tone(Tone.Sun),
                if (ui.card == ExpiryCard.OFF) Tone.Sun else Tone.Neutral,
            )
        }) {
            ui.actions.forEach { action ->
                key(action) {
                    ActionButton(
                        stringResource(action.label), { onAct(action) },
                        Modifier.fillMaxWidth().focusKey(focus, action.key, returns = action != ExpiryAction.REMOVE),
                        icon = action.icon, badgeTone = Tone.Sun.takeIf { action == ExpiryAction.REMOVE },
                    )
                }
            }
            if (ui.note) Text(stringResource(R.string.settings_expiry_note), color = TsuyuColors.muted, style = TsuyuType.supportingAid)
        }
    }
}

@get:DrawableRes
private val StartupCard.icon: Int?
    get() = when (this) {
        StartupCard.CHECKING, StartupCard.STARTING -> null
        StartupCard.OFF -> R.drawable.ic_restart_alt
        StartupCard.ON, StartupCard.RESTARTED -> R.drawable.ic_check
        StartupCard.PAUSED, StartupCard.PAUSED_OFF -> R.drawable.ic_bedtime
        StartupCard.TO_CONFIRM -> R.drawable.ic_help
        StartupCard.NOT_CHECKED, StartupCard.UNVERIFIED, StartupCard.UNREAD -> R.drawable.ic_warning
        StartupCard.ASKING, StartupCard.REQUIRED -> R.drawable.ic_key
        StartupCard.FAILED, StartupCard.RENEWAL_FAILED, StartupCard.UNAVAILABLE -> R.drawable.ic_error
    }

@get:DrawableRes
private val StartupAction.icon: Int
    get() = when (this) {
        StartupAction.RENEW, StartupAction.ASK_AGAIN -> R.drawable.ic_key
        StartupAction.REPAIR -> R.drawable.ic_build
        StartupAction.ENABLE -> R.drawable.ic_check
        StartupAction.REFRESH -> R.drawable.ic_refresh
        StartupAction.CANCEL -> R.drawable.ic_close
        StartupAction.GO_TO_START -> R.drawable.ic_play_arrow
        StartupAction.OPEN_ANDROID -> R.drawable.ic_settings
        StartupAction.DISABLE -> R.drawable.ic_block
    }

@get:DrawableRes
private val ExpiryCard.icon: Int?
    get() = when (this) {
        ExpiryCard.CHOOSE -> R.drawable.ic_schedule
        ExpiryCard.OFF -> R.drawable.ic_check
        ExpiryCard.UNVERIFIED, ExpiryCard.UNAVAILABLE -> R.drawable.ic_warning
        ExpiryCard.READING -> null
    }

@get:DrawableRes
private val ExpiryAction.icon: Int
    get() = when (this) {
        ExpiryAction.KEEP -> R.drawable.ic_check
        ExpiryAction.REMOVE -> R.drawable.ic_block
        ExpiryAction.REFRESH -> R.drawable.ic_refresh
    }
