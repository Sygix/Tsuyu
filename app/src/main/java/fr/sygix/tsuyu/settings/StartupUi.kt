/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import androidx.annotation.StringRes
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.theme.AppState

internal enum class StartupCard(
    @param:StringRes val title: Int,
    @param:StringRes val body: Int,
    @param:StringRes val tile: Int,
    val status: AppState,
) {
    OFF(R.string.settings_startup_off_title, R.string.settings_startup_off_body, R.string.settings_startup_off, AppState.Unavailable),
    CHECKING(R.string.settings_checking_title, R.string.settings_checking_body, R.string.settings_state_checking, AppState.InProgress),
    STARTING(R.string.settings_starting_title, R.string.settings_starting_body, R.string.settings_state_checking, AppState.InProgress),
    ASKING(R.string.settings_asking_title, R.string.settings_asking_body, R.string.settings_state_checking, AppState.InProgress),
    ON(R.string.settings_startup_on_title, R.string.settings_startup_on_body, R.string.settings_startup_on, AppState.Working),
    RESTARTED(R.string.settings_startup_done_title, R.string.settings_startup_done_body, R.string.settings_startup_on, AppState.Working),
    PAUSED(R.string.settings_paused_title, R.string.settings_startup_paused_body, R.string.settings_startup_on, AppState.Paused),
    PAUSED_OFF(R.string.settings_paused_title, R.string.settings_startup_paused_body, R.string.settings_startup_off, AppState.Paused),
    TO_CONFIRM(R.string.settings_startup_confirm_title, R.string.settings_startup_confirm_body, R.string.settings_startup_to_confirm, AppState.StartUnconfirmed),
    NOT_CHECKED(R.string.settings_startup_unverified_title, R.string.settings_startup_unverified_body, R.string.settings_startup_on, AppState.StartUnconfirmed),
    UNVERIFIED(R.string.settings_startup_unverified_title, R.string.settings_startup_unverified_body, R.string.settings_startup_to_repair, AppState.BootFailed),
    UNREAD(R.string.settings_startup_unread_title, R.string.settings_startup_unread_body, R.string.settings_state_unknown, AppState.StartUnconfirmed),
    FAILED(R.string.settings_startup_failed_title, R.string.settings_startup_failed_body, R.string.settings_startup_off, AppState.ActionFailed),
    REQUIRED(R.string.settings_startup_required_title, R.string.settings_startup_required_body, R.string.settings_startup_required_title, AppState.TvNotRecognised),
    RENEWAL_FAILED(R.string.settings_startup_renewal_title, R.string.settings_startup_renewal_body, R.string.settings_startup_to_repair, AppState.ActionFailed),
    UNAVAILABLE(R.string.settings_unavailable_title, R.string.settings_unavailable_body, R.string.settings_startup_to_repair, AppState.ActionFailed),
}

internal enum class StartupAction(@param:StringRes val label: Int) {
    RENEW(R.string.settings_startup_renew),
    REPAIR(R.string.settings_startup_repair),
    ENABLE(R.string.settings_startup_enable),
    REFRESH(R.string.settings_refresh),
    ASK_AGAIN(R.string.settings_ask_again),
    CANCEL(R.string.settings_cancel),
    GO_TO_START(R.string.settings_startup_go_to_start),
    OPEN_ANDROID(R.string.settings_open_android),
    DISABLE(R.string.settings_startup_disable),
}

internal data class StartupUi(
    val card: StartupCard,
    val actions: List<StartupAction>,
    @param:StringRes val expiry: Int?,
    val focus: StartupAction?,
)

internal enum class ExpiryCard(@param:StringRes val title: Int, @param:StringRes val body: Int, val status: AppState) {
    CHOOSE(R.string.settings_expiry_choose_title, R.string.settings_expiry_choose_body, AppState.Working),
    OFF(R.string.settings_expiry_off_title, R.string.settings_expiry_off_body, AppState.Working),
    UNVERIFIED(R.string.settings_expiry_unverified_title, R.string.settings_expiry_unverified_body, AppState.StartUnconfirmed),
    UNAVAILABLE(R.string.settings_expiry_unavailable_title, R.string.settings_expiry_unavailable_body, AppState.StartUnconfirmed),
    READING(R.string.settings_expiry_reading_title, R.string.settings_checking_body, AppState.InProgress),
}

internal enum class ExpiryAction(@param:StringRes val label: Int) {
    KEEP(R.string.settings_expiry_keep),
    REMOVE(R.string.settings_expiry_remove),
    REFRESH(R.string.settings_refresh),
}

internal data class ExpiryUi(val card: ExpiryCard, val actions: List<ExpiryAction>) {
    val note get() = ExpiryAction.REMOVE in actions
}
