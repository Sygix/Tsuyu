/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.settings.tone
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.Hints
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.TsuyuScaffold
import fr.sygix.tsuyu.ui.scaffold.focusKey
import fr.sygix.tsuyu.ui.scaffold.rememberScreenFocus
import fr.sygix.tsuyu.ui.theme.ActionButton
import fr.sygix.tsuyu.ui.theme.NoticePanel
import fr.sygix.tsuyu.ui.theme.QrNote
import fr.sygix.tsuyu.ui.theme.RowNote
import fr.sygix.tsuyu.ui.theme.SettingRow
import fr.sygix.tsuyu.ui.theme.Severity
import fr.sygix.tsuyu.ui.theme.SettingRows
import fr.sygix.tsuyu.ui.theme.SplitContent
import fr.sygix.tsuyu.ui.theme.StatusPanel
import fr.sygix.tsuyu.ui.theme.Tone
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

private val coloured = listOf(UpdateCard.NEVER, UpdateCard.CURRENT, UpdateCard.AVAILABLE, UpdateCard.WAITING)
private val UpdateAction.key get() = FocusKey("update-${name.lowercase()}")

@Composable
internal fun UpdatesScreen(
    ui: UpdatesUi, frame: ScreenFrame, dispatcher: CoroutineDispatcher = Dispatchers.Default, onAct: (UpdateAction) -> Unit,
) {
    val main = ui.actions.firstOrNull() ?: UpdateAction.AUTO.takeIf { ui.switchable }
    val focus = rememberScreenFocus(frame, main?.key) { (UpdateAction.CHECK.takeIf { it in ui.actions } ?: main)?.key }
    TsuyuScaffold(
        frame, focus, stringResource(R.string.updates_title), Hints(stringResource(R.string.hint_choose)),
        subtitle = stringResource(R.string.update_installed_version, ui.installed),
    ) {
        val offered = ui.offered.orEmpty()
        val checked = ui.checkedAt?.let {
            val locales = LocalConfiguration.current.locales
            remember(it, locales) { formatUpdateTime(it, List(locales.size()) { index -> locales[index] }) }
        }
        SplitContent(main = {
            StatusPanel(
                stringResource(ui.card.title, offered),
                stringResource(ui.body, if (ui.card == UpdateCard.CURRENT) checked.orEmpty() else offered), ui.card.icon,
                ui.card.status.tone(Tone.Primary), if (ui.card in coloured) Tone.Primary else Tone.Neutral,
            )
            SettingRows {
                ui.problem?.let { NoticePanel(stringResource(it), Severity.Failure) }
                listOf(UpdateAction.AUTO to ui.auto, UpdateAction.PRERELEASES to ui.prereleases).forEach { (action, on) ->
                    SettingRow(
                        stringResource(action.label), stringResource(if (on) R.string.update_toggle_on else R.string.update_toggle_off),
                        Modifier.focusKey(focus, action.key, ui.switchable), if (ui.switchable) ({ onAct(action) }) else null,
                    )
                }
            }
            if (checked != null && ui.card != UpdateCard.CURRENT) {
                RowNote(stringResource(R.string.update_checked_at, checked), Modifier.testTag("update-checked"))
            }
        }) {
            ui.actions.forEach { action ->
                key(action) {
                    ActionButton(stringResource(action.label, offered), { onAct(action) }, Modifier.fillMaxWidth().focusKey(focus, action.key), icon = action.icon)
                }
            }
            ui.notes?.let { QrNote(it, stringResource(R.string.update_notes), Modifier.testTag("update-notes"), dispatcher) }
        }
    }
}

@get:DrawableRes
private val UpdateCard.icon: Int?
    get() = when (this) {
        UpdateCard.NEVER, UpdateCard.AVAILABLE -> R.drawable.ic_system_update
        UpdateCard.CURRENT -> R.drawable.ic_check
        UpdateCard.STOPPED -> R.drawable.ic_power_settings_new
        UpdateCard.CHECKING, UpdateCard.DOWNLOADING, UpdateCard.INSTALLING -> null
        UpdateCard.WAITING -> R.drawable.ic_schedule
        UpdateCard.NEEDS_STARTUP, UpdateCard.NEEDS_SERVICE -> R.drawable.ic_warning
        UpdateCard.UNCONFIRMED, UpdateCard.CHECK_FAILED, UpdateCard.FAILED -> R.drawable.ic_error
    }

@get:DrawableRes
private val UpdateAction.icon: Int?
    get() = when (this) {
        UpdateAction.INSTALL -> R.drawable.ic_download
        UpdateAction.OPEN_STARTUP -> R.drawable.ic_restart_alt
        UpdateAction.CHECK -> R.drawable.ic_refresh
        UpdateAction.AUTO, UpdateAction.PRERELEASES -> null
    }
