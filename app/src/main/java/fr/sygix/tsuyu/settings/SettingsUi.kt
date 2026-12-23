/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import androidx.annotation.StringRes
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.distribution.UpdateSummary
import fr.sygix.tsuyu.ui.theme.AppState

internal enum class ServiceAction(@param:StringRes val label: Int) {
    STOP(R.string.settings_stop),
    START(R.string.settings_start),
    RETRY(R.string.settings_retry),
    CHECK(R.string.settings_check_state),
    ASK_AGAIN(R.string.settings_ask_again),
    CANCEL(R.string.settings_cancel),
    OPEN_ANDROID(R.string.settings_open_android),
}

internal enum class ServiceState(
    @param:StringRes val title: Int,
    @param:StringRes val body: Int,
    @param:StringRes val value: Int,
    @param:StringRes val pause: Int,
    val status: AppState,
    val actions: List<ServiceAction>,
) {
    RUNNING(R.string.settings_running_title, R.string.settings_running_body, R.string.settings_state_active, R.string.settings_stop,
        AppState.Working, listOf(ServiceAction.STOP)),
    RESUME_FAILED(R.string.settings_running_title, R.string.settings_resume_body, R.string.settings_state_active, R.string.settings_stop,
        AppState.ActionFailed, listOf(ServiceAction.RETRY, ServiceAction.STOP)),
    STOPPING(R.string.settings_stopping_title, R.string.settings_stopping_body, R.string.settings_state_stopping, R.string.settings_state_stopping,
        AppState.InProgress, emptyList()),
    STOP_UNCONFIRMED(R.string.settings_unconfirmed_title, R.string.settings_unconfirmed_body, R.string.settings_state_unknown, R.string.settings_pause_unknown,
        AppState.StopUnconfirmed, listOf(ServiceAction.CHECK, ServiceAction.STOP)),
    PAUSE_UNSAVED(R.string.settings_unsaved_title, R.string.settings_unsaved_body, R.string.settings_state_unknown, R.string.settings_pause_unknown,
        AppState.ActionFailed, listOf(ServiceAction.CHECK, ServiceAction.STOP)),
    PAUSED(R.string.settings_paused_title, R.string.settings_paused_body, R.string.settings_state_paused, R.string.settings_state_paused,
        AppState.Paused, listOf(ServiceAction.START)),
    STOPPED(R.string.settings_stopped_title, R.string.settings_stopped_body, R.string.settings_state_stopped, R.string.settings_state_stopped,
        AppState.Unavailable, listOf(ServiceAction.START)),
    CHECKING(R.string.settings_checking_title, R.string.settings_checking_body, R.string.settings_state_checking, R.string.settings_state_checking,
        AppState.InProgress, listOf(ServiceAction.CHECK)),
    STARTING(R.string.settings_starting_title, R.string.settings_starting_body, R.string.settings_state_starting, R.string.settings_state_starting,
        AppState.InProgress, listOf(ServiceAction.CANCEL)),
    ASKING(R.string.settings_asking_title, R.string.settings_asking_body, R.string.settings_state_starting, R.string.settings_state_starting,
        AppState.InProgress, listOf(ServiceAction.ASK_AGAIN, ServiceAction.CANCEL)),
    DEBUGGING(R.string.settings_debugging_title, R.string.settings_debugging_body, R.string.settings_state_stopped, R.string.settings_state_stopped,
        AppState.ActionFailed, listOf(ServiceAction.OPEN_ANDROID)),
    UNAVAILABLE(R.string.settings_unavailable_title, R.string.settings_unavailable_body, R.string.settings_cause_settings, R.string.settings_state_stopped,
        AppState.ActionFailed, listOf(ServiceAction.OPEN_ANDROID)),
    FAILED(R.string.settings_failed_title, R.string.settings_failed_body, R.string.settings_state_stopped, R.string.settings_state_stopped,
        AppState.ActionFailed, listOf(ServiceAction.RETRY)),
}

internal data class SettingsUi(
    val service: ServiceState,
    @param:StringRes val value: Int,
    val actions: List<ServiceAction>,
    val startup: StartupCard,
    @param:StringRes val startupValue: Int,
    val updates: UpdateSummary?,
    val stoppable: Boolean,
    val confirming: Boolean,
)
