/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import android.os.IBinder
import fr.sygix.tsuyu.ipc.DiagnosticAttachment
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.DiagnosticDelivery

internal data class ClientGroup(
    val uid: Int,
    val packageName: String,
    val names: List<String>,
    val consent: DiagnosticConsent = DiagnosticConsent.UNDECIDED,
    val delivery: DiagnosticDelivery = DiagnosticDelivery.UNKNOWN,
    val attachment: DiagnosticAttachment = DiagnosticAttachment.UNCONFIRMED,
    val connectionLost: Boolean = false,
    val actionToken: String = "",
)

internal sealed interface ClientsState {
    data object Loading : ClientsState
    data object Stopped : ClientsState
    data object Unavailable : ClientsState
    data class Ready(
        val groups: List<ClientGroup>,
        val server: IBinder? = null,
        val outdated: Boolean = false,
    ) : ClientsState
}
