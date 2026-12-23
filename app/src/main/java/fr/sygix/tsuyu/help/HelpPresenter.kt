/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.help

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.host.Problem
import fr.sygix.tsuyu.ui.theme.AppState

internal enum class HelpLink(@param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    SETTINGS(R.string.help_open_settings, R.drawable.ic_settings),
    HOME(R.string.help_go_home, R.drawable.ic_home),
    APPLICATIONS(R.string.help_show_apps, R.drawable.ic_apps),
}

internal data class ProblemUi(
    @param:StringRes val title: Int,
    @param:StringRes val body: Int,
    @param:StringRes val next: Int,
    @param:DrawableRes val icon: Int,
    val state: AppState,
    val link: HelpLink,
)

internal object HelpPresenter {
    fun problem(problem: Problem): ProblemUi = when (problem) {
        Problem.SETTINGS_UNAVAILABLE -> ProblemUi(
            R.string.help_settings, R.string.help_settings_body, R.string.help_settings_next,
            R.drawable.ic_settings, AppState.ActionFailed, HelpLink.SETTINGS,
        )
        Problem.DEBUGGING_MISSING -> ProblemUi(
            R.string.help_debugging, R.string.help_debugging_body, R.string.help_debugging_next,
            R.drawable.ic_usb_off, AppState.ActionFailed, HelpLink.SETTINGS,
        )
        Problem.NOT_RECOGNIZED -> ProblemUi(
            R.string.help_recognition, R.string.help_recognition_body, R.string.help_recognition_next,
            R.drawable.ic_key_off, AppState.TvNotRecognised, HelpLink.HOME,
        )
        Problem.REFUSED -> ProblemUi(
            R.string.help_refused, R.string.help_refused_body, R.string.help_refused_next,
            R.drawable.ic_link_off, AppState.ActionFailed, HelpLink.HOME,
        )
        Problem.TIMEOUT -> ProblemUi(
            R.string.help_timeout, R.string.help_timeout_body, R.string.help_timeout_next,
            R.drawable.ic_timer_off, AppState.ActionFailed, HelpLink.HOME,
        )
        Problem.BUSY -> ProblemUi(
            R.string.help_busy, R.string.help_busy_body, R.string.help_busy_next,
            R.drawable.ic_hourglass_top, AppState.InProgress, HelpLink.HOME,
        )
        Problem.START_UNCONFIRMED -> ProblemUi(
            R.string.help_unconfirmed, R.string.help_unconfirmed_body, R.string.help_unconfirmed_next,
            R.drawable.ic_help, AppState.StartUnconfirmed, HelpLink.HOME,
        )
        Problem.APP_NOT_CONNECTED -> ProblemUi(
            R.string.help_app, R.string.help_app_body, R.string.help_app_next,
            R.drawable.ic_apps, AppState.ConnectionFailed, HelpLink.APPLICATIONS,
        )
    }
}
