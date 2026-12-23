/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import fr.sygix.tsuyu.clients.ClientGroup
import fr.sygix.tsuyu.clients.ClientsState
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ipc.DiagnosticAttachment
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.DiagnosticDelivery
import fr.sygix.tsuyu.ui.FocusPolicy
import fr.sygix.tsuyu.ui.theme.AppState
import fr.sygix.tsuyu.ui.theme.Severity
import fr.sygix.tsuyu.ui.theme.severityOf

internal object ApplicationsPresenter {
    fun list(clients: ClientsState, previous: ApplicationsUi? = null, chosen: ApplicationsFilter? = null): ApplicationsUi = when (clients) {
        ClientsState.Loading -> ApplicationsUi.Message(ApplicationsMessage.LOADING)
        ClientsState.Stopped -> ApplicationsUi.Message(ApplicationsMessage.STOPPED)
        ClientsState.Unavailable -> ApplicationsUi.Message(ApplicationsMessage.UNAVAILABLE)
        is ClientsState.Ready ->
            if (clients.groups.isEmpty()) ApplicationsUi.Message(ApplicationsMessage.EMPTY)
            else content(clients.groups, previous as? ApplicationsUi.Content, chosen)
    }

    private fun content(groups: List<ClientGroup>, previous: ApplicationsUi.Content?, chosen: ApplicationsFilter?): ApplicationsUi.Content {
        val filtered = groups.groupBy(::filter)
        val rows = ApplicationsFilter.entries.associateWith { filtered[it].orEmpty().map(::row) }
        val filter = previous?.filter ?: chosen ?: rows.entries.first { it.value.isNotEmpty() }.key
        val shown = rows.getValue(filter).map { it.uid }
        val focus = when (val wanted = previous?.focus) {
            null -> shown.firstOrNull()?.let { ApplicationsFocus.Row(it) } ?: ApplicationsFocus.Chip(filter)
            is ApplicationsFocus.Chip -> wanted
            is ApplicationsFocus.Row -> FocusPolicy.neighbour(
                wanted, previous.rows.map { ApplicationsFocus.Row(it.uid) }, shown.map { ApplicationsFocus.Row(it) },
            ) { ApplicationsFocus.Chip(filter) }
        }
        return ApplicationsUi.Content(rows, filter, focus)
    }

    private fun filter(group: ClientGroup) = when (group.consent) {
        DiagnosticConsent.ALLOWED, DiagnosticConsent.CONNECTION, DiagnosticConsent.UNTIL_STOP,
        DiagnosticConsent.REVOCATION_PENDING -> ApplicationsFilter.ALLOWED
        DiagnosticConsent.REFUSED -> ApplicationsFilter.REFUSED
        DiagnosticConsent.UNDECIDED, DiagnosticConsent.UNVERIFIED -> ApplicationsFilter.OTHER
    }

    private fun row(group: ClientGroup) = ApplicationRow(group.uid, group.packageName, group.names, when (card(group)) {
        ConnectionCard.FAILED -> StatusText(R.string.applications_not_delivered, severityOf(AppState.ConnectionFailed))
        ConnectionCard.LOST -> StatusText(R.string.applications_temporary_ended, severityOf(AppState.AccessEnded))
        else -> access(group)
    })

    fun access(group: ClientGroup) = when (group.consent) {
        DiagnosticConsent.ALLOWED -> StatusText(R.string.applications_status_allowed)
        DiagnosticConsent.CONNECTION -> StatusText(R.string.applications_status_connection)
        DiagnosticConsent.UNTIL_STOP -> StatusText(R.string.applications_status_until_stop)
        DiagnosticConsent.REFUSED -> StatusText(R.string.applications_status_refused, severityOf(AppState.AccessRefused))
        DiagnosticConsent.REVOCATION_PENDING -> StatusText(R.string.applications_status_revoke, severityOf(AppState.ActionFailed))
        DiagnosticConsent.UNVERIFIED -> StatusText(R.string.applications_status_unverified, Severity.Attention)
        DiagnosticConsent.UNDECIDED ->
            if (group.connectionLost) StatusText(R.string.applications_status_ended, severityOf(AppState.AccessEnded))
            else StatusText(R.string.applications_status_not_asked)
    }

    fun detail(
        clients: ClientsState,
        uid: Int,
        operation: ApplicationOperation = ApplicationOperation.NONE,
        focused: ApplicationAction? = null,
        refreshing: Boolean = false,
    ): ApplicationDetailUi = when (clients) {
        ClientsState.Loading -> ApplicationDetailUi.Message(ApplicationsMessage.LOADING)
        ClientsState.Stopped -> ApplicationDetailUi.Message(ApplicationsMessage.STOPPED)
        ClientsState.Unavailable -> ApplicationDetailUi.Message(ApplicationsMessage.UNAVAILABLE)
        is ClientsState.Ready -> clients.groups.firstOrNull { it.uid == uid }
            ?.let { page(it, operation, focused, refreshing) } ?: ApplicationDetailUi.Closed
    }

    private fun page(group: ClientGroup, operation: ApplicationOperation, focused: ApplicationAction?, refreshing: Boolean): ApplicationDetailUi.Page {
        val card = card(group)
        val actions = when (group.consent) {
            DiagnosticConsent.REFUSED -> listOf(ApplicationAction.RESET)
            DiagnosticConsent.REVOCATION_PENDING -> listOf(ApplicationAction.FINISH_REVOKE)
            DiagnosticConsent.UNDECIDED, DiagnosticConsent.UNVERIFIED -> listOf(ApplicationAction.REFRESH)
            else -> listOf(ApplicationAction.REFRESH, ApplicationAction.REVOKE)
        }
        return ApplicationDetailUi.Page(
            packageName = group.packageName,
            names = group.names,
            access = access(group),
            card = card,
            steps = operationStep(group, operation)?.let { steps(group, card).dropLast(1) + it } ?: steps(group, card),
            actions = actions,
            note = when {
                ApplicationAction.REVOKE !in actions -> null
                group.names.size > 1 -> R.string.applications_revoke_group_note
                else -> R.string.applications_revoke_note
            },
            focus = focused?.takeIf { it in actions } ?: actions.first(),
            refreshing = refreshing,
        )
    }

    private fun card(group: ClientGroup): ConnectionCard {
        val connected = group.attachment != DiagnosticAttachment.UNCONFIRMED
        val failed = group.delivery == DiagnosticDelivery.FAILED || group.delivery == DiagnosticDelivery.PROVIDER_UNAVAILABLE
        return when {
            group.consent == DiagnosticConsent.REVOCATION_PENDING -> ConnectionCard.REVOKE_INCOMPLETE
            group.consent == DiagnosticConsent.REFUSED -> ConnectionCard.REFUSED
            group.consent == DiagnosticConsent.UNVERIFIED -> ConnectionCard.UNVERIFIED
            group.consent == DiagnosticConsent.UNDECIDED && group.connectionLost -> ConnectionCard.LOST
            !connected && failed -> ConnectionCard.FAILED
            group.consent == DiagnosticConsent.UNDECIDED ->
                if (connected) ConnectionCard.CONNECTED_NOT_ASKED else ConnectionCard.NOT_ASKED
            !connected -> ConnectionCard.WAITING
            group.attachment == DiagnosticAttachment.GROUP -> ConnectionCard.GROUP_WORKING
            else -> ConnectionCard.WORKING
        }
    }

    private fun steps(group: ClientGroup, card: ConnectionCard): List<ConnectionStepUi> = when (card) {
        ConnectionCard.REVOKE_INCOMPLETE -> listOf(ConnectionStepUi(R.string.applications_step_revoke, StepResult.FAILURE))
        ConnectionCard.UNVERIFIED -> listOf(ConnectionStepUi(R.string.applications_status_unverified, StepResult.ATTENTION))
        ConnectionCard.REFUSED -> listOf(
            when {
                group.attachment != DiagnosticAttachment.UNCONFIRMED -> ConnectionStepUi(R.string.applications_step_app_contacted, StepResult.SEEN)
                group.delivery == DiagnosticDelivery.OBSERVED -> ConnectionStepUi(R.string.applications_step_contacted, StepResult.SEEN)
                else -> ConnectionStepUi(R.string.applications_step_no_connection, StepResult.MISSING)
            },
            ConnectionStepUi(R.string.applications_status_refused, StepResult.ATTENTION),
        )
        ConnectionCard.LOST -> listOfNotNull(
            delivered(group),
            ConnectionStepUi(R.string.applications_step_lost, StepResult.ATTENTION),
        )
        ConnectionCard.FAILED -> listOf(
            ConnectionStepUi(R.string.applications_step_no_answer, StepResult.FAILURE),
            ConnectionStepUi(R.string.applications_step_not_connected, StepResult.MISSING),
            decision(group),
        )
        else -> listOfNotNull(delivered(group), connection(group), decision(group))
    }

    private fun delivered(group: ClientGroup) = ConnectionStepUi(R.string.applications_step_contacted, StepResult.DONE)
        .takeIf { group.delivery == DiagnosticDelivery.OBSERVED }

    private fun connection(group: ClientGroup) = when (group.attachment) {
        DiagnosticAttachment.APP -> ConnectionStepUi(R.string.applications_step_connected, StepResult.DONE)
        DiagnosticAttachment.GROUP -> ConnectionStepUi(R.string.applications_step_group_connected, StepResult.DONE)
        DiagnosticAttachment.UNCONFIRMED -> ConnectionStepUi(
            if (group.delivery == DiagnosticDelivery.OBSERVED) R.string.applications_step_not_yet_connected
            else R.string.applications_step_no_connection,
            StepResult.MISSING,
        )
    }

    private fun decision(group: ClientGroup) =
        if (group.consent == DiagnosticConsent.UNDECIDED) ConnectionStepUi(R.string.applications_step_undecided, StepResult.MISSING)
        else ConnectionStepUi(R.string.applications_step_allowed, StepResult.DONE)

    private fun operationStep(group: ClientGroup, operation: ApplicationOperation): ConnectionStepUi? = when (operation) {
        ApplicationOperation.REVOKING -> ConnectionStepUi(R.string.applications_step_revoking, StepResult.ATTENTION)
        ApplicationOperation.RESETTING -> ConnectionStepUi(R.string.applications_step_resetting, StepResult.ATTENTION)
        ApplicationOperation.RESET_FAILED -> ConnectionStepUi(R.string.applications_step_reset_failed, StepResult.FAILURE)
            .takeIf { group.consent == DiagnosticConsent.REFUSED }
        ApplicationOperation.REVOKE_FAILED -> ConnectionStepUi(R.string.applications_step_revoke_failed, StepResult.FAILURE)
            .takeIf { filter(group) == ApplicationsFilter.ALLOWED && group.consent != DiagnosticConsent.REVOCATION_PENDING }
        ApplicationOperation.NONE -> null
    }
}
