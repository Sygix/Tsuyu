/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.SettingsBoot
import fr.sygix.tsuyu.host.SettingsDetails
import fr.sygix.tsuyu.host.SettingsLanguage
import fr.sygix.tsuyu.host.SettingsUpdates
import fr.sygix.tsuyu.ui.StopConfirmation
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.Hints
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.TsuyuScaffold
import fr.sygix.tsuyu.ui.scaffold.focusKey
import fr.sygix.tsuyu.ui.scaffold.rememberScreenFocus
import fr.sygix.tsuyu.ui.theme.AboutPanel
import fr.sygix.tsuyu.ui.theme.ActionButton
import fr.sygix.tsuyu.ui.theme.AppState
import fr.sygix.tsuyu.ui.theme.MascotSize
import fr.sygix.tsuyu.ui.theme.QrPage
import fr.sygix.tsuyu.ui.theme.SettingRow
import fr.sygix.tsuyu.ui.theme.SettingRows
import fr.sygix.tsuyu.ui.theme.SettingTiles
import fr.sygix.tsuyu.ui.theme.SideActions
import fr.sygix.tsuyu.ui.theme.Signature
import fr.sygix.tsuyu.ui.theme.SplitContent
import fr.sygix.tsuyu.ui.theme.StatusPanel
import fr.sygix.tsuyu.ui.theme.Tile
import fr.sygix.tsuyu.ui.theme.Tone
import fr.sygix.tsuyu.ui.theme.TsuyuColors
import fr.sygix.tsuyu.ui.theme.TsuyuType
import fr.sygix.tsuyu.ui.theme.severityOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

private const val AUTHOR_PAGE = "https://github.com/Sygix"
private const val AUTHOR_ADDRESS = "github.com/Sygix"
private const val PRODUCT = "Tsuyu"

private val detailsKey = FocusKey("settings-details")
private val startupKey = FocusKey("settings-startup")
private val pauseKey = FocusKey("settings-pause")
private val updatesKey = FocusKey("settings-updates")
private val languageKey = FocusKey("settings-language")
private val authorKey = FocusKey("settings-author")
private val ServiceAction.key get() = FocusKey("service-${name.lowercase()}")

@Composable
internal fun SettingsScreen(
    ui: SettingsUi,
    language: String?,
    frame: ScreenFrame,
    onOpen: (Destination) -> Unit,
    onAct: (ServiceAction) -> Unit,
    onKeep: () -> Unit,
    onStop: () -> Unit,
) {
    val focus = rememberScreenFocus(frame, detailsKey)
    TsuyuScaffold(
        frame, focus, stringResource(R.string.settings_title), Hints(stringResource(R.string.hint_choose), horizontal = true),
        subtitle = stringResource(R.string.settings_subtitle),
    ) {
        SettingTiles {
            val tile = Modifier.weight(1f).fillMaxHeight()
            Tile(
                stringResource(R.string.details_title), stringResource(ui.service.title), { onOpen(SettingsDetails) }, R.drawable.ic_info,
                Tone.Neutral, tile.focusKey(focus, detailsKey), severityOf(ui.service.status), badgeTone = Tone.Primary, large = true,
            )
            Tile(
                stringResource(R.string.settings_startup), stringResource(ui.startup.tile), { onOpen(SettingsBoot) }, R.drawable.ic_restart_alt,
                Tone.Sun, tile.focusKey(focus, startupKey), severityOf(ui.startup.status), large = true,
            )
        }
        SettingTiles {
            val tile = Modifier.weight(1f).fillMaxHeight()
            Tile(
                stringResource(R.string.settings_pause), stringResource(ui.service.pause),
                { if (ui.stoppable) onAct(ServiceAction.STOP) else onOpen(SettingsDetails) }, R.drawable.ic_pause,
                if (ui.service == ServiceState.PAUSED) Tone.Night else Tone.Lilac, tile.focusKey(focus, pauseKey, returns = !ui.stoppable), large = true,
            )
            ui.updates?.let {
                Tile(
                    stringResource(R.string.updates_title), stringResource(it.text, it.argument.orEmpty()), { onOpen(SettingsUpdates) },
                    R.drawable.ic_system_update, Tone.Primary, tile.focusKey(focus, updatesKey), severityOf(it.state), large = true,
                )
            }
            Tile(
                stringResource(R.string.language_title), language ?: stringResource(R.string.language_system), { onOpen(SettingsLanguage) },
                R.drawable.ic_translate, Tone.Mint, tile.focusKey(focus, languageKey), large = true,
            )
        }
    }
    if (ui.confirming) StopConfirmation(onKeep, onStop)
}

@Composable
internal fun DetailsScreen(
    ui: SettingsUi,
    version: String,
    frame: ScreenFrame,
    onAuthor: () -> Unit,
    onAct: (ServiceAction) -> Unit,
    onKeep: () -> Unit,
    onStop: () -> Unit,
) {
    val focus = rememberScreenFocus(frame, ui.actions.firstOrNull()?.key ?: authorKey)
    TsuyuScaffold(frame, focus, stringResource(R.string.details_title), Hints(stringResource(R.string.hint_choose))) {
        SplitContent(main = {
            StatusPanel(
                stringResource(ui.service.title), stringResource(ui.service.body), ui.service.icon, ui.service.status.tone(Tone.Primary),
                if (ui.service == ServiceState.PAUSED) Tone.Night else Tone.Neutral,
            )
            SettingRows {
                SettingRow(stringResource(R.string.settings_state), stringResource(ui.value))
                SettingRow(stringResource(R.string.settings_startup), stringResource(ui.startupValue))
                SettingRow(stringResource(R.string.settings_version), version)
            }
        }) {
            if (ui.actions.isNotEmpty()) SideActions {
                ui.actions.forEach { action ->
                    key(action) {
                        ActionButton(
                            stringResource(action.label), { onAct(action) }, Modifier.fillMaxWidth().focusKey(focus, action.key, returns = action != ServiceAction.STOP),
                            icon = action.icon, badgeTone = Tone.Lilac.takeIf { action == ServiceAction.STOP },
                        )
                    }
                }
            }
            AboutPanel(stringResource(R.string.settings_about), PRODUCT, stringResource(R.string.settings_about_author), AUTHOR_ADDRESS)
            ActionButton(
                stringResource(R.string.settings_about_qr), onAuthor, Modifier.fillMaxWidth().focusKey(focus, authorKey), icon = R.drawable.ic_qr_code_2,
            )
        }
    }
    if (ui.confirming) StopConfirmation(onKeep, onStop)
}

@Composable
internal fun AuthorScreen(version: String, frame: ScreenFrame, dispatcher: CoroutineDispatcher = Dispatchers.Default) {
    val focus = rememberScreenFocus(frame, authorKey)
    TsuyuScaffold(
        frame, focus, stringResource(R.string.settings_about), Hints(browse = false),
        subtitle = stringResource(R.string.settings_about_subtitle),
    ) {
        QrPage(AUTHOR_PAGE, Modifier.focusKey(focus, authorKey), dispatcher) {
            Signature("$PRODUCT $version", stringResource(R.string.settings_about_author), mascot = MascotSize.Author)
            Text(stringResource(R.string.settings_about_scan), color = TsuyuColors.text, style = TsuyuType.titleM)
            Text(stringResource(R.string.settings_about_site, AUTHOR_ADDRESS), color = TsuyuColors.muted, style = TsuyuType.bodyM)
        }
    }
}

internal fun AppState.tone(section: Tone): Tone = severityOf(this).tone ?: when (this) {
    AppState.Paused -> Tone.Night
    AppState.Unavailable -> Tone.Neutral
    else -> section
}

@get:DrawableRes
private val ServiceState.icon: Int?
    get() = when (this) {
        ServiceState.RUNNING -> R.drawable.ic_check
        ServiceState.PAUSED -> R.drawable.ic_bedtime
        ServiceState.STOPPED -> R.drawable.ic_power_settings_new
        ServiceState.STOPPING, ServiceState.CHECKING, ServiceState.STARTING -> null
        ServiceState.ASKING -> R.drawable.ic_key
        ServiceState.RESUME_FAILED, ServiceState.STOP_UNCONFIRMED, ServiceState.PAUSE_UNSAVED, ServiceState.DEBUGGING,
        ServiceState.UNAVAILABLE, ServiceState.FAILED,
        -> R.drawable.ic_error
    }

@get:DrawableRes
private val ServiceAction.icon: Int
    get() = when (this) {
        ServiceAction.STOP -> R.drawable.ic_pause
        ServiceAction.START -> R.drawable.ic_play_arrow
        ServiceAction.RETRY, ServiceAction.CHECK -> R.drawable.ic_refresh
        ServiceAction.ASK_AGAIN -> R.drawable.ic_key
        ServiceAction.CANCEL -> R.drawable.ic_close
        ServiceAction.OPEN_ANDROID -> R.drawable.ic_settings
    }
