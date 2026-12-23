/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import androidx.annotation.StringRes
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.theme.Severity

internal data class StatusText(@param:StringRes val text: Int, val severity: Severity = Severity.None)

internal enum class ApplicationsFilter(@param:StringRes val label: Int, @param:StringRes val empty: Int) {
    ALLOWED(R.string.applications_allowed, R.string.applications_allowed_empty),
    REFUSED(R.string.applications_refused, R.string.applications_refused_empty),
    OTHER(R.string.applications_other, R.string.applications_other_empty),
}

internal sealed interface ApplicationsFocus {
    data class Row(val uid: Int) : ApplicationsFocus
    data class Chip(val filter: ApplicationsFilter) : ApplicationsFocus
}

internal data class ApplicationRow(val uid: Int, val packageName: String, val names: List<String>, val status: StatusText)

internal enum class ApplicationsMessage(
    @param:StringRes val title: Int,
    @param:StringRes val body: Int? = null,
    @param:StringRes val action: Int? = null,
) {
    LOADING(R.string.applications_loading),
    EMPTY(R.string.applications_empty),
    STOPPED(R.string.applications_stopped, R.string.applications_stopped_body, R.string.applications_start),
    UNAVAILABLE(R.string.applications_unavailable, R.string.applications_unavailable_body, R.string.applications_retry),
}

internal sealed interface ApplicationsUi {
    data class Message(val message: ApplicationsMessage) : ApplicationsUi
    data class Content(
        val groups: Map<ApplicationsFilter, List<ApplicationRow>>,
        val filter: ApplicationsFilter,
        val focus: ApplicationsFocus,
    ) : ApplicationsUi {
        val rows get() = groups.getValue(filter)
    }
}

internal enum class ApplicationAction(@param:StringRes val label: Int) {
    REFRESH(R.string.applications_refresh),
    REVOKE(R.string.applications_revoke),
    FINISH_REVOKE(R.string.applications_finish_revoke),
    RESET(R.string.applications_reset),
}

internal enum class ApplicationOperation { NONE, REVOKING, REVOKE_FAILED, RESETTING, RESET_FAILED }

internal enum class ConnectionCard(
    @param:StringRes val title: Int,
    @param:StringRes val body: Int,
    @param:StringRes val groupBody: Int = body,
) {
    WORKING(R.string.applications_card_working, R.string.applications_card_working_body),
    GROUP_WORKING(R.string.applications_step_group_connected, R.string.applications_card_group_body),
    WAITING(R.string.applications_card_waiting, R.string.applications_card_waiting_body),
    NOT_ASKED(R.string.applications_card_waiting, R.string.applications_card_not_asked_body, R.string.applications_card_not_asked_group_body),
    CONNECTED_NOT_ASKED(R.string.applications_card_connected, R.string.applications_card_not_asked_body, R.string.applications_card_not_asked_group_body),
    FAILED(R.string.applications_card_failed, R.string.applications_card_failed_body),
    LOST(R.string.applications_temporary_ended, R.string.applications_card_lost_body, R.string.applications_card_lost_group_body),
    REFUSED(R.string.applications_status_refused, R.string.applications_card_refused_body),
    REVOKE_INCOMPLETE(R.string.applications_card_revoke, R.string.applications_card_revoke_body),
    UNVERIFIED(R.string.applications_card_unverified, R.string.applications_card_unverified_body),
}

internal enum class StepResult { DONE, SEEN, MISSING, ATTENTION, FAILURE }

internal data class ConnectionStepUi(@param:StringRes val text: Int, val result: StepResult)

internal sealed interface ApplicationDetailUi {
    data object Closed : ApplicationDetailUi
    data class Message(val message: ApplicationsMessage) : ApplicationDetailUi
    data class Page(
        val packageName: String,
        val names: List<String>,
        val access: StatusText,
        val card: ConnectionCard,
        val steps: List<ConnectionStepUi>,
        val actions: List<ApplicationAction>,
        @param:StringRes val note: Int?,
        val focus: ApplicationAction,
        val refreshing: Boolean = false,
    ) : ApplicationDetailUi
}
