/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import androidx.annotation.StringRes
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.theme.AppState

internal enum class UpdateCard(@param:StringRes val title: Int, @param:StringRes val body: Int, val status: AppState) {
    NEVER(R.string.update_never_title, R.string.update_never_body, AppState.Working),
    CURRENT(R.string.update_current_title, R.string.update_checked_at, AppState.Working),
    AVAILABLE(R.string.update_available_title, R.string.update_available_body, AppState.Working),
    STOPPED(R.string.update_available_title, R.string.update_stopped_body, AppState.Unavailable),
    CHECKING(R.string.update_checking_title, R.string.update_checking_body, AppState.InProgress),
    DOWNLOADING(R.string.update_to_title, R.string.update_downloading_body, AppState.InProgress),
    INSTALLING(R.string.update_to_title, R.string.update_installing_body, AppState.InProgress),
    WAITING(R.string.update_waiting_title, R.string.update_waiting_body, AppState.Working),
    NEEDS_STARTUP(R.string.update_blocked_title, R.string.update_blocked_startup_body, AppState.UpdateBlocked),
    NEEDS_SERVICE(R.string.update_blocked_title, R.string.update_blocked_service_body, AppState.UpdateBlocked),
    UNCONFIRMED(R.string.update_unconfirmed_title, R.string.update_unconfirmed_body, AppState.ActionFailed),
    CHECK_FAILED(R.string.update_check_failed_title, R.string.update_cause_connection, AppState.ActionFailed),
    FAILED(R.string.update_failed_title, R.string.update_cause_incomplete, AppState.ActionFailed),
}

internal enum class UpdateAction(@param:StringRes val label: Int) {
    INSTALL(R.string.update_install),
    OPEN_STARTUP(R.string.update_open_startup),
    CHECK(R.string.update_check),
    AUTO(R.string.update_auto),
    PRERELEASES(R.string.update_prereleases),
}

internal data class UpdatesUi(
    val card: UpdateCard,
    @param:StringRes val body: Int,
    @param:StringRes val problem: Int?,
    val installed: String,
    val offered: String?,
    val actions: List<UpdateAction>,
    val auto: Boolean,
    val prereleases: Boolean,
    val switchable: Boolean,
    val checkedAt: Long?,
    val notes: String?,
)
