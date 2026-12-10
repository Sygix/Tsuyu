/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ipc

import android.os.Bundle

enum class DiagnosticDelivery { UNKNOWN, OBSERVED, PROVIDER_UNAVAILABLE, FAILED }
enum class DiagnosticAttachment { UNCONFIRMED, APP, GROUP }
enum class DiagnosticConsent { UNVERIFIED, UNDECIDED, ALLOWED, REFUSED, REVOCATION_PENDING, CONNECTION, UNTIL_STOP }

data class ClientDiagnostic(
    val packageName: String,
    val installation: String,
    val delivery: DiagnosticDelivery,
    val attachment: DiagnosticAttachment,
    val consent: DiagnosticConsent,
) {
    fun toBundle() = Bundle().apply {
        putString("package", packageName)
        putString("installation", installation)
        putString("delivery", delivery.name)
        putString("attachment", attachment.name)
        putString("consent", consent.name)
    }

    companion object {
        fun from(bundle: Bundle) = ClientDiagnostic(
            requireNotNull(bundle.getString("package")),
            requireNotNull(bundle.getString("installation")),
            DiagnosticDelivery.valueOf(requireNotNull(bundle.getString("delivery"))),
            DiagnosticAttachment.valueOf(requireNotNull(bundle.getString("attachment"))),
            DiagnosticConsent.valueOf(requireNotNull(bundle.getString("consent"))),
        )
    }
}
