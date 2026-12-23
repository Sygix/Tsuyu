/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import android.content.pm.PackageManager
import android.os.Bundle
import fr.sygix.tsuyu.access.readableLabel
import fr.sygix.tsuyu.ipc.ClientDiagnostic
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ipc.DiagnosticAttachment
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.DiagnosticDelivery
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.ipc.ManagerContract.ResultKey

internal data class InstalledApp(val uid: Int, val label: String)

internal fun PackageManager.installedApp(name: String): InstalledApp? = try {
    val info = getApplicationInfo(name, 0)
    InstalledApp(info.uid, readableLabel(info.loadLabel(this)) ?: name)
} catch (missing: PackageManager.NameNotFoundException) {
    null
}

internal class ClientSnapshotReader(private val installed: (String) -> InstalledApp?) {
    fun read(service: ITsuyuServer): List<ClientGroup> {
        val evidence = evidence(service)
        val access = service.accessForDiagnosticsRecovery
        val undelivered = access.getStringArrayList("deliveryFailures").orEmpty().toSet()
        val lost = access.getStringArrayList("unverifiedConnections").orEmpty().toSet()
        val decided = (access.getIntArray("uids") ?: intArrayOf()).toSet()
        val members = evidence.map { it.packageName } + decided.flatMap { access.getStringArrayList(it.toString()).orEmpty() }
        val apps = members.distinct().mapNotNull { name -> installed(name)?.let { name to it } }
        return apps.groupBy { (_, app) -> app.uid }.map { (uid, group) ->
            val packages = group.map { it.first }.toSet()
            val observed = evidence.filter { it.packageName in packages }
            ClientGroup(
                uid = uid,
                packageName = packages.min(),
                names = group.map { it.second.label }.sortedBy { it.lowercase() },
                consent = if (uid in decided) access.decision(uid)
                    else if (observed.any { it.consent == DiagnosticConsent.UNVERIFIED }) DiagnosticConsent.UNVERIFIED
                    else DiagnosticConsent.UNDECIDED,
                delivery = delivery(observed, packages.any { it in undelivered }),
                attachment = observed.maxOfOrNull { it.attachment } ?: DiagnosticAttachment.UNCONFIRMED,
                connectionLost = packages.any { it in lost },
                actionToken = access.getString("action-$uid").orEmpty(),
            )
        }.sortedWith(compareBy<ClientGroup> { it.names.first().lowercase() }.thenBy { it.uid })
    }

    private fun Bundle.decision(uid: Int): DiagnosticConsent = when {
        uid in (getIntArray("cleanupPending") ?: intArrayOf()) -> DiagnosticConsent.REVOCATION_PENDING
        uid in (getIntArray("refused") ?: intArrayOf()) -> DiagnosticConsent.REFUSED
        else -> when (ConsentChoice.fromWire(getInt("choice-$uid", ConsentChoice.DISMISS.wire))) {
            ConsentChoice.PERMANENT -> DiagnosticConsent.ALLOWED
            ConsentChoice.CONNECTION -> DiagnosticConsent.CONNECTION
            ConsentChoice.UNTIL_STOP -> DiagnosticConsent.UNTIL_STOP
            ConsentChoice.REFUSE -> DiagnosticConsent.REFUSED
            ConsentChoice.DISMISS -> DiagnosticConsent.UNVERIFIED
        }
    }

    private fun delivery(observed: List<ClientDiagnostic>, undelivered: Boolean): DiagnosticDelivery {
        val outcomes = observed.map { it.delivery }
        return when {
            undelivered || DiagnosticDelivery.FAILED in outcomes -> DiagnosticDelivery.FAILED
            DiagnosticDelivery.OBSERVED in outcomes -> DiagnosticDelivery.OBSERVED
            else -> outcomes.firstOrNull() ?: DiagnosticDelivery.UNKNOWN
        }
    }

    private fun evidence(service: ITsuyuServer): List<ClientDiagnostic> {
        val snapshot = service.clientDiagnostics
        val apps = mutableListOf<ClientDiagnostic>()
        var expected: Int? = null
        do {
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            val page = snapshot.getPage(apps.size)
            val total = page.getInt(ResultKey.DIAGNOSTICS_TOTAL, -1)
            val count = page.size() - 1
            check(total >= apps.size && (expected == null || total == expected))
            check(count <= total - apps.size && (count > 0 || total == apps.size))
            expected = total
            repeat(count) { apps += ClientDiagnostic.from(requireNotNull(page.getBundle(it.toString()))) }
        } while (apps.size < expected)
        return apps
    }
}
