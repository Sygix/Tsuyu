/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import fr.sygix.tsuyu.clients.ClientGroup
import fr.sygix.tsuyu.clients.ClientsState
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.applications.ApplicationsFilter.ALLOWED
import fr.sygix.tsuyu.applications.ApplicationsFilter.OTHER
import fr.sygix.tsuyu.applications.ApplicationsFilter.REFUSED
import fr.sygix.tsuyu.applications.ApplicationsFocus.Chip
import fr.sygix.tsuyu.applications.ApplicationsFocus.Row
import fr.sygix.tsuyu.applications.StepResult.ATTENTION
import fr.sygix.tsuyu.applications.StepResult.DONE
import fr.sygix.tsuyu.applications.StepResult.FAILURE
import fr.sygix.tsuyu.applications.StepResult.MISSING
import fr.sygix.tsuyu.applications.StepResult.SEEN
import fr.sygix.tsuyu.ipc.DiagnosticAttachment
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.DiagnosticDelivery
import fr.sygix.tsuyu.ui.theme.Severity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ApplicationsPresenterTest {
    private data class Case(
        val group: ClientGroup,
        val filter: ApplicationsFilter,
        val status: Int,
        val severity: Severity,
        val card: ConnectionCard,
        val steps: List<StepResult>,
        val actions: List<ApplicationAction>,
    )

    private val granted = listOf(ApplicationAction.REFRESH, ApplicationAction.REVOKE)
    private val refresh = listOf(ApplicationAction.REFRESH)
    private val cases = listOf(
        Case(group(consent = DiagnosticConsent.ALLOWED, delivery = DiagnosticDelivery.OBSERVED, attachment = DiagnosticAttachment.APP),
            ALLOWED, R.string.applications_status_allowed, Severity.None, ConnectionCard.WORKING, listOf(DONE, DONE, DONE), granted),
        Case(group(consent = DiagnosticConsent.CONNECTION, attachment = DiagnosticAttachment.GROUP),
            ALLOWED, R.string.applications_status_connection, Severity.None, ConnectionCard.GROUP_WORKING, listOf(DONE, DONE), granted),
        Case(group(consent = DiagnosticConsent.UNTIL_STOP, delivery = DiagnosticDelivery.OBSERVED),
            ALLOWED, R.string.applications_status_until_stop, Severity.None, ConnectionCard.WAITING, listOf(DONE, MISSING, DONE), granted),
        Case(group(consent = DiagnosticConsent.ALLOWED, delivery = DiagnosticDelivery.FAILED),
            ALLOWED, R.string.applications_not_delivered, Severity.Failure, ConnectionCard.FAILED, listOf(FAILURE, MISSING, DONE), granted),
        Case(group(consent = DiagnosticConsent.ALLOWED, delivery = DiagnosticDelivery.FAILED, attachment = DiagnosticAttachment.APP),
            ALLOWED, R.string.applications_status_allowed, Severity.None, ConnectionCard.WORKING, listOf(DONE, DONE), granted),
        Case(group(consent = DiagnosticConsent.REVOCATION_PENDING),
            ALLOWED, R.string.applications_status_revoke, Severity.Failure, ConnectionCard.REVOKE_INCOMPLETE, listOf(FAILURE), listOf(ApplicationAction.FINISH_REVOKE)),
        Case(group(consent = DiagnosticConsent.REFUSED, attachment = DiagnosticAttachment.APP),
            REFUSED, R.string.applications_status_refused, Severity.Attention, ConnectionCard.REFUSED, listOf(SEEN, ATTENTION), listOf(ApplicationAction.RESET)),
        Case(group(consent = DiagnosticConsent.UNDECIDED),
            OTHER, R.string.applications_status_not_asked, Severity.None, ConnectionCard.NOT_ASKED, listOf(MISSING, MISSING), refresh),
        Case(group(consent = DiagnosticConsent.UNDECIDED, delivery = DiagnosticDelivery.PROVIDER_UNAVAILABLE),
            OTHER, R.string.applications_not_delivered, Severity.Failure, ConnectionCard.FAILED, listOf(FAILURE, MISSING, MISSING), refresh),
        Case(group(consent = DiagnosticConsent.UNDECIDED, attachment = DiagnosticAttachment.APP),
            OTHER, R.string.applications_status_not_asked, Severity.None, ConnectionCard.CONNECTED_NOT_ASKED, listOf(DONE, MISSING), refresh),
        Case(group(consent = DiagnosticConsent.UNDECIDED, delivery = DiagnosticDelivery.OBSERVED, lost = true),
            OTHER, R.string.applications_temporary_ended, Severity.Attention, ConnectionCard.LOST, listOf(DONE, ATTENTION), refresh),
        Case(group(consent = DiagnosticConsent.UNVERIFIED),
            OTHER, R.string.applications_status_unverified, Severity.Attention, ConnectionCard.UNVERIFIED, listOf(ATTENTION), refresh),
    )

    @Test fun eachGroupStateHasItsChipNoticeStepsAndActions() = cases.forEach { case ->
        val list = list(case.group)
        val page = page(case.group)
        assertEquals("$case", case.filter, list.filter)
        assertEquals("$case", StatusText(case.status, case.severity), list.rows.single().status)
        assertEquals("$case", case.card, page.card)
        assertEquals("$case", case.steps, page.steps.map { it.result })
        assertEquals("$case", case.actions, page.actions)
        assertEquals("$case", case.actions.first(), page.focus)
    }

    @Test fun aRowAndItsPageShareTheSameSeverity() = cases.forEach { case ->
        val levels = mapOf(FAILURE to Severity.Failure, ATTENTION to Severity.Attention)
        val shown = page(case.group).steps.firstNotNullOfOrNull { levels[it.result] } ?: Severity.None
        assertEquals("$case", list(case.group).rows.single().status.severity, shown)
    }

    @Test fun theListStartsOnTheFirstRowOfTheFirstChipThatHasOne() {
        val allowed = group(1, DiagnosticConsent.ALLOWED)
        val refused = group(2, DiagnosticConsent.REFUSED)
        val other = group(3)
        listOf(
            listOf(other, refused, allowed) to (ALLOWED to 1),
            listOf(other, refused) to (REFUSED to 2),
            listOf(other) to (OTHER to 3),
        ).forEach { (groups, expected) ->
            val list = list(*groups.toTypedArray())
            assertEquals(expected.first, list.filter)
            assertEquals(Row(expected.second), list.focus)
        }
    }

    @Test fun focusFollowsTheAppThenTheNextRowThePreviousRowAndTheChip() {
        val (a, b, c) = (1..3).map { group(it, DiagnosticConsent.ALLOWED) }
        val refused = group(4, DiagnosticConsent.REFUSED)
        val onB = list(a, b, c).copy(focus = Row(2))
        listOf(
            listOf(c, b, a) to Row(2),
            listOf(a, c) to Row(3),
            listOf(a) to Row(1),
            listOf(refused) to Chip(ALLOWED),
            listOf(a, b.copy(consent = DiagnosticConsent.REFUSED), c) to Row(3),
        ).forEach { (groups, focus) ->
            val next = ApplicationsPresenter.list(ClientsState.Ready(groups), onB) as ApplicationsUi.Content
            assertEquals(ALLOWED, next.filter)
            assertEquals(focus, next.focus)
        }
    }

    @Test fun aFocusedChipStaysFocusedWhenRowsChange() {
        val before = list(group(1, DiagnosticConsent.ALLOWED)).copy(filter = OTHER, focus = Chip(OTHER))
        val after = ApplicationsPresenter.list(ClientsState.Ready(listOf(group(2))), before) as ApplicationsUi.Content
        assertEquals(Chip(OTHER), after.focus)
        assertEquals(listOf(2), after.rows.map { it.uid })
    }

    @Test fun aChosenChipReturnsAfterAMessageEvenWithoutRows() {
        val ready = ClientsState.Ready(listOf(group(1, DiagnosticConsent.ALLOWED), group(2)))
        val message = ApplicationsUi.Message(ApplicationsMessage.LOADING)
        val other = ApplicationsPresenter.list(ready, message, OTHER) as ApplicationsUi.Content
        assertEquals(OTHER to Row(2), other.filter to other.focus)
        val refused = ApplicationsPresenter.list(ready, message, ApplicationsFilter.REFUSED) as ApplicationsUi.Content
        assertEquals(ApplicationsFilter.REFUSED to Chip(ApplicationsFilter.REFUSED), refused.filter to refused.focus)
    }

    @Test fun missingListsAreMessagesOnTheListAndOnAPage() = listOf(
        ClientsState.Loading to ApplicationsMessage.LOADING,
        ClientsState.Stopped to ApplicationsMessage.STOPPED,
        ClientsState.Unavailable to ApplicationsMessage.UNAVAILABLE,
    ).forEach { (clients, message) ->
        assertEquals(ApplicationsUi.Message(message), ApplicationsPresenter.list(clients))
        assertEquals(ApplicationDetailUi.Message(message), ApplicationsPresenter.detail(clients, 1))
    }

    @Test fun noDetectedAppIsAnEmptyListAndAPageWithoutItsGroupCloses() {
        val none = ClientsState.Ready(emptyList())
        assertEquals(ApplicationsUi.Message(ApplicationsMessage.EMPTY), ApplicationsPresenter.list(none))
        assertEquals(ApplicationDetailUi.Closed, ApplicationsPresenter.detail(none, 1))
    }

    @Test fun removingAccessIsNeverTheFallbackFocus() {
        ApplicationAction.entries.forEach { focused ->
            cases.forEach { case ->
                val focus = page(case.group, focused = focused).focus
                if (focused != ApplicationAction.REVOKE) assertNotEquals("$case", ApplicationAction.REVOKE, focus)
            }
        }
        assertEquals(ApplicationAction.REVOKE, page(cases.first().group, focused = ApplicationAction.REVOKE).focus)
    }

    @Test fun anOperationReplacesTheDecisionLineUntilItsOutcomeIsKnown() {
        val granted = group(consent = DiagnosticConsent.ALLOWED)
        val refused = group(consent = DiagnosticConsent.REFUSED)
        val pending = group(consent = DiagnosticConsent.REVOCATION_PENDING)
        listOf(
            Triple(granted, ApplicationOperation.REVOKING, R.string.applications_step_revoking to ATTENTION),
            Triple(granted, ApplicationOperation.REVOKE_FAILED, R.string.applications_step_revoke_failed to FAILURE),
            Triple(pending, ApplicationOperation.REVOKE_FAILED, R.string.applications_step_revoke to FAILURE),
            Triple(refused, ApplicationOperation.RESETTING, R.string.applications_step_resetting to ATTENTION),
            Triple(refused, ApplicationOperation.RESET_FAILED, R.string.applications_step_reset_failed to FAILURE),
            Triple(granted, ApplicationOperation.RESET_FAILED, R.string.applications_step_allowed to DONE),
        ).forEach { (group, operation, line) ->
            assertEquals("$operation", ConnectionStepUi(line.first, line.second), page(group, operation).steps.last())
        }
    }

    @Test fun theRemovalNoteNamesTheWholeGroup() {
        val single = group(consent = DiagnosticConsent.ALLOWED)
        assertEquals(R.string.applications_revoke_note, page(single).note)
        assertEquals(R.string.applications_revoke_group_note, page(single.copy(names = listOf("Flicky", "Fluffy"))).note)
        assertEquals(null, page(group()).note)
    }

    private fun list(vararg groups: ClientGroup) =
        ApplicationsPresenter.list(ClientsState.Ready(groups.toList())) as ApplicationsUi.Content

    private fun page(group: ClientGroup, operation: ApplicationOperation = ApplicationOperation.NONE, focused: ApplicationAction? = null) =
        ApplicationsPresenter.detail(ClientsState.Ready(listOf(group)), group.uid, operation, focused) as ApplicationDetailUi.Page

    private fun group(
        uid: Int = 1,
        consent: DiagnosticConsent = DiagnosticConsent.UNDECIDED,
        delivery: DiagnosticDelivery = DiagnosticDelivery.UNKNOWN,
        attachment: DiagnosticAttachment = DiagnosticAttachment.UNCONFIRMED,
        lost: Boolean = false,
    ) = ClientGroup(uid, "app$uid", listOf("App $uid"), consent, delivery, attachment, lost)
}
