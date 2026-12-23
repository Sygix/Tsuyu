/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import fr.sygix.tsuyu.R

enum class AppState {
    Working, Paused, Unavailable,
    ActionFailed, ConnectionFailed, StopUnconfirmed, BootFailed, TvNotRecognised,
    InProgress, SavedListOnly, SettingsLost, AccessEnded, AccessRefused, UpdateBlocked, StartUnconfirmed,
}

enum class Severity(val tone: Tone?, @DrawableRes val icon: Int) {
    None(null, R.drawable.ic_info), Attention(Tone.Sun, R.drawable.ic_warning), Failure(Tone.Error, R.drawable.ic_error);

    internal val iconColor: Color
        get() = when (this) {
            None -> TsuyuColors.muted
            Attention -> TsuyuColors.sun
            Failure -> TsuyuColors.errorLine
        }

    internal fun lineColor(surface: Tone?): Color = if (surface == null) iconColor else when (this) {
        None -> surface.supporting
        Attention -> TsuyuColors.onSunContainer
        Failure -> TsuyuColors.onErrorContainer
    }
}

fun severityOf(state: AppState): Severity = when (state) {
    AppState.Working, AppState.Paused, AppState.Unavailable -> Severity.None
    AppState.ActionFailed, AppState.ConnectionFailed, AppState.StopUnconfirmed, AppState.BootFailed, AppState.TvNotRecognised,
    -> Severity.Failure
    AppState.InProgress, AppState.SavedListOnly, AppState.SettingsLost, AppState.AccessEnded, AppState.AccessRefused,
    AppState.UpdateBlocked, AppState.StartUnconfirmed,
    -> Severity.Attention
}
