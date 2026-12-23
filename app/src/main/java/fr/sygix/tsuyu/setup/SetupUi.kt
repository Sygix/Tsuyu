/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.setup

import androidx.annotation.StringRes
import fr.sygix.tsuyu.R

internal enum class SetupStep { DEVELOPER, DEBUGGING, AUTHORIZATION, START }

internal enum class SetupBack { LEAVES, CANCELS, PREVIOUS }

internal data class SetupProgress(val step: Int, val total: Int)

internal enum class SetupAction(@param:StringRes val label: Int) {
    BEGIN(R.string.first_launch_begin),
    SETTINGS(R.string.first_launch_open_settings),
    UNDERSTOOD(R.string.first_launch_understood),
    ASK_AGAIN(R.string.first_launch_ask_again),
    SHOW_REQUEST(R.string.first_launch_show_request),
    CANCEL(R.string.first_launch_cancel),
    RETRY(R.string.first_launch_retry),
    ENABLE_RESTART(R.string.first_launch_enable_restart),
    LATER(R.string.first_launch_later),
    HOME(R.string.first_launch_go_home),
    RETURN(R.string.first_launch_return),
}

internal enum class SetupPage(
    @param:StringRes val title: Int,
    @param:StringRes val body: Int,
    val step: SetupStep? = null,
    @param:StringRes val note: Int? = null,
) {
    WELCOME(R.string.first_launch_welcome_title, R.string.first_launch_welcome_body),
    CHECKING(R.string.first_launch_checking_title, R.string.first_launch_checking_body),
    DEVELOPER(R.string.first_launch_developer_title, R.string.first_launch_developer_body, SetupStep.DEVELOPER),
    DEBUGGING(R.string.first_launch_debugging_title, R.string.first_launch_debugging_body, SetupStep.DEBUGGING, R.string.first_launch_debugging_note),
    DEBUGGING_UNKNOWN(R.string.first_launch_unknown_title, R.string.first_launch_unknown_body, note = R.string.first_launch_debugging_note),
    SETTINGS_UNAVAILABLE(R.string.first_launch_settings_title, R.string.first_launch_settings_body, note = R.string.first_launch_debugging_note),
    HELP(R.string.first_launch_authorize_title, R.string.first_launch_help_body, SetupStep.AUTHORIZATION),
    AUTHORIZE_AGAIN(R.string.first_launch_authorize_title, R.string.first_launch_help_body, SetupStep.AUTHORIZATION),
    WAITING(R.string.first_launch_waiting_title, R.string.first_launch_waiting_body, SetupStep.AUTHORIZATION, R.string.first_launch_waiting_note),
    STARTING(R.string.first_launch_starting_title, R.string.first_launch_starting_body, SetupStep.START),
    REFUSED(R.string.first_launch_refused_title, R.string.first_launch_refused_body, SetupStep.AUTHORIZATION),
    TIMED_OUT(R.string.first_launch_timeout_title, R.string.first_launch_timeout_body, SetupStep.AUTHORIZATION),
    DEBUGGING_MISSING(R.string.first_launch_missing_title, R.string.first_launch_missing_body, SetupStep.START),
    BUSY(R.string.first_launch_busy_title, R.string.first_launch_busy_body, SetupStep.START),
    PREPARATION_FAILED(R.string.first_launch_start_failed_title, R.string.first_launch_preparation_failed_body, SetupStep.START),
    START_FAILED(R.string.first_launch_start_failed_title, R.string.first_launch_start_failed_body, SetupStep.START),
    READY(R.string.first_launch_ready_title, R.string.first_launch_ready_body, SetupStep.START),
    PREPARING_RESTART(R.string.first_launch_restart_preparing_title, R.string.first_launch_restart_preparing_body, SetupStep.START),
    RESTART_FAILED(R.string.first_launch_restart_failed_title, R.string.first_launch_restart_failed_body, SetupStep.START),
    DONE(R.string.first_launch_done_title, R.string.first_launch_done_body),
    DONE_UNCONFIRMED(R.string.first_launch_done_title, R.string.first_launch_done_unconfirmed_body),
}

internal data class SetupUi(
    val page: SetupPage,
    val actions: List<SetupAction>,
    val progress: SetupProgress? = null,
    val askedAgain: Boolean = false,
    val developer: Boolean = false,
    val caller: String? = null,
    val back: SetupBack = SetupBack.PREVIOUS,
) {
    val focus get() = actions.firstOrNull()
}
