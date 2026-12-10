/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.diagnostics

import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ipc.DiagnosticAttachment
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.DiagnosticDelivery
import fr.sygix.tsuyu.ui.theme.StatusKind

internal enum class DiagnosticAction { OPEN, REFRESH, BACK, START, ACCESS }

internal data class DiagnosticControl(
    val id: String,
    val action: DiagnosticAction,
    val label: Int = 0,
    val app: DiagnosticApp? = null,
) {
    val tag get() = app?.let { "diagnostics-app-${it.evidence.packageName}" } ?: id
}

internal data class DiagnosticFact(val tag: String, val label: Int, val value: Int, val attention: Boolean = false)

internal data class DiagnosticsPresentation(
    val statusText: Int?,
    val statusKind: StatusKind,
    val body: Int?,
    val hint: Int?,
    val facts: List<DiagnosticFact>,
    val controls: List<DiagnosticControl>,
    val initialFocus: String,
) {
    companion object {
        fun from(ui: DiagnosticsUi): DiagnosticsPresentation {
            val detail = ui.selected
            val backHome = DiagnosticControl(DiagnosticsUi.BACK, DiagnosticAction.BACK, R.string.return_home)
            val refresh = DiagnosticControl(DiagnosticsUi.REFRESH, DiagnosticAction.REFRESH, R.string.refresh)
            val body: Int?
            val hint: Int?
            val controls: List<DiagnosticControl>
            when (ui.status) {
                DiagnosticsStatus.LOADING -> {
                    body = R.string.diagnostics_loading
                    hint = null
                    controls = listOf(backHome)
                }
                DiagnosticsStatus.STOPPED -> {
                    body = R.string.diagnostics_stopped
                    hint = null
                    controls = listOf(DiagnosticControl(DiagnosticsUi.RECOVERY, DiagnosticAction.START, R.string.diagnostics_start), backHome)
                }
                DiagnosticsStatus.UNAVAILABLE -> {
                    body = R.string.diagnostics_unavailable
                    hint = null
                    controls = listOf(refresh, backHome)
                }
                DiagnosticsStatus.READY -> {
                    if (detail != null) {
                        body = null
                        hint = advice(detail)
                        controls = listOfNotNull(
                            DiagnosticControl(DiagnosticsUi.RECOVERY, DiagnosticAction.ACCESS, R.string.diagnostics_access)
                                .takeIf { detail.evidence.consent == DiagnosticConsent.REFUSED },
                            DiagnosticControl(DiagnosticsUi.BACK, DiagnosticAction.BACK, R.string.diagnostics_return_list),
                        )
                    } else {
                        hint = null
                        body = if (ui.apps.isEmpty()) R.string.diagnostics_empty else R.string.diagnostics_choose
                        controls = ui.apps.map { DiagnosticControl(it.id, DiagnosticAction.OPEN, app = it) } + refresh +
                            listOfNotNull(backHome.takeIf { ui.apps.isEmpty() })
                    }
                }
            }
            val statusText = if (detail != null) null else when (ui.status) {
                DiagnosticsStatus.READY -> R.string.running_title
                DiagnosticsStatus.STOPPED -> R.string.stopped_title
                DiagnosticsStatus.LOADING, DiagnosticsStatus.UNAVAILABLE -> null
            }
            return DiagnosticsPresentation(statusText,
                if (ui.status == DiagnosticsStatus.READY) StatusKind.ACTIVE else StatusKind.NEUTRAL,
                if (ui.refreshing) R.string.diagnostics_loading else body, hint, detail?.let(::facts).orEmpty(), controls,
                ui.focus?.takeIf { focus -> controls.any { it.id == focus } } ?: controls.first().id,
            )
        }

        private fun advice(app: DiagnosticApp): Int = with(app.evidence) {
            when {
                consent == DiagnosticConsent.REFUSED -> R.string.diagnostics_refused_hint
                consent == DiagnosticConsent.REVOCATION_PENDING -> R.string.diagnostics_revocation_hint
                consent == DiagnosticConsent.UNVERIFIED -> R.string.diagnostics_refresh_hint
                delivery in listOf(DiagnosticDelivery.PROVIDER_UNAVAILABLE, DiagnosticDelivery.FAILED) -> R.string.diagnostics_delivery_hint
                attachment != DiagnosticAttachment.APP || consent == DiagnosticConsent.UNDECIDED -> R.string.diagnostics_open_hint
                else -> R.string.diagnostics_known_hint
            }
        }

        private fun facts(app: DiagnosticApp): List<DiagnosticFact> = with(app.evidence) {
            val deliveryValue = when (delivery) {
                DiagnosticDelivery.UNKNOWN -> R.string.diagnostics_unknown
                DiagnosticDelivery.OBSERVED -> R.string.diagnostics_observed
                DiagnosticDelivery.PROVIDER_UNAVAILABLE -> R.string.diagnostics_no_provider
                DiagnosticDelivery.FAILED -> R.string.diagnostics_delivery_failed
            }
            val attachmentValue = when (attachment) {
                DiagnosticAttachment.UNCONFIRMED -> R.string.diagnostics_unconfirmed
                DiagnosticAttachment.APP -> R.string.diagnostics_attached
                DiagnosticAttachment.GROUP -> R.string.diagnostics_group
            }
            val consentValue = when (consent) {
                DiagnosticConsent.UNVERIFIED -> R.string.diagnostics_unknown
                DiagnosticConsent.UNDECIDED -> R.string.diagnostics_undecided
                DiagnosticConsent.ALLOWED -> R.string.access_status_allowed
                DiagnosticConsent.CONNECTION -> R.string.access_status_connection
                DiagnosticConsent.UNTIL_STOP -> R.string.access_status_until_stop
                DiagnosticConsent.REFUSED -> R.string.diagnostics_refused
                DiagnosticConsent.REVOCATION_PENDING -> R.string.diagnostics_revocation_pending
            }
            listOf(
                DiagnosticFact("diagnostics-delivery", R.string.diagnostics_delivery, deliveryValue,
                    delivery == DiagnosticDelivery.FAILED || delivery == DiagnosticDelivery.PROVIDER_UNAVAILABLE),
                DiagnosticFact("diagnostics-attachment", R.string.diagnostics_attachment, attachmentValue),
                DiagnosticFact("diagnostics-consent", R.string.diagnostics_consent, consentValue,
                    consent == DiagnosticConsent.REFUSED || consent == DiagnosticConsent.REVOCATION_PENDING),
            )
        }
    }
}
