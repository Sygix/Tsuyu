/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

enum class AppState {
    Working, Paused, Unavailable,
    ActionFailed, ConnectionFailed, StopUnconfirmed, BootFailed, TvNotRecognised,
    InProgress, SavedListOnly, SettingsLost, AccessEnded, AccessRefused, UpdateBlocked, StartUnconfirmed,
}

enum class Severity(val tone: Tone?) { None(null), Attention(Tone.Sun), Failure(Tone.Error) }

fun severityOf(state: AppState): Severity = when (state) {
    AppState.Working, AppState.Paused, AppState.Unavailable -> Severity.None
    AppState.ActionFailed, AppState.ConnectionFailed, AppState.StopUnconfirmed, AppState.BootFailed, AppState.TvNotRecognised,
    -> Severity.Failure
    AppState.InProgress, AppState.SavedListOnly, AppState.SettingsLost, AppState.AccessEnded, AppState.AccessRefused,
    AppState.UpdateBlocked, AppState.StartUnconfirmed,
    -> Severity.Attention
}
