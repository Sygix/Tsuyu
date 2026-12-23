/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.diagnostics

import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ipc.ClientDiagnostic
import fr.sygix.tsuyu.ipc.DiagnosticAttachment
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.DiagnosticDelivery
import org.junit.Assert.assertEquals
import org.junit.Test

internal class DiagnosticsPresentationTest {
    @Test fun eachStateWithoutAppsExplainsItselfAndOffersItsOwnRecovery() {
        for ((status, body, actions) in listOf(
            Triple(DiagnosticsStatus.LOADING, R.string.diagnostics_loading, listOf(DiagnosticAction.BACK)),
            Triple(DiagnosticsStatus.READY, R.string.diagnostics_empty, listOf(DiagnosticAction.REFRESH, DiagnosticAction.BACK)),
            Triple(DiagnosticsStatus.UNAVAILABLE, R.string.diagnostics_unavailable, listOf(DiagnosticAction.REFRESH, DiagnosticAction.BACK)),
            Triple(DiagnosticsStatus.STOPPED, R.string.diagnostics_stopped, listOf(DiagnosticAction.START, DiagnosticAction.BACK)),
        )) {
            val shown = DiagnosticsPresentation.from(DiagnosticsUi(status))
            assertEquals("$status", body, shown.body)
            assertEquals("$status", actions, shown.controls.map { it.action })
        }
    }

    @Test fun deliveryAttachmentAndConsentAreSeparateAndOnlyARefusalLeadsToAccess() {
        for ((consent, value, actions) in listOf(
            Triple(DiagnosticConsent.REFUSED, R.string.diagnostics_refused, listOf(DiagnosticAction.ACCESS, DiagnosticAction.BACK)),
            Triple(DiagnosticConsent.UNDECIDED, R.string.diagnostics_undecided, listOf(DiagnosticAction.BACK)),
        )) {
            val app = DiagnosticApp(ClientDiagnostic("client", "client", DiagnosticDelivery.OBSERVED, DiagnosticAttachment.GROUP, consent), "Client")
            val shown = DiagnosticsPresentation.from(DiagnosticsUi(DiagnosticsStatus.READY, listOf(app), selected = app))
            assertEquals("$consent", listOf(
                R.string.diagnostics_delivery to R.string.diagnostics_observed,
                R.string.diagnostics_attachment to R.string.diagnostics_group,
                R.string.diagnostics_consent to value,
            ), shown.facts.map { it.label to it.value })
            assertEquals("$consent", actions, shown.controls.map { it.action })
        }
    }
}
