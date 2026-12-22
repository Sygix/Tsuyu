/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.os.Binder
import android.os.Bundle
import android.os.RemoteCallbackList
import android.os.RemoteException
import android.util.Log
import fr.sygix.tsuyu.ipc.ClientDiagnostic
import fr.sygix.tsuyu.ipc.DiagnosticAttachment
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsObserver
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsSnapshot
import fr.sygix.tsuyu.ipc.ManagerContract.ResultKey

internal class ClientDiagnostics(
    private val deadline: Deadline,
    private val installed: () -> List<ClientInstallation>,
    private val current: (String) -> ClientInstallation?,
    private val inspect: (Int) -> InstalledClientGroup,
    private val consent: (AccessGroup) -> DiagnosticConsent,
    private val attachments: () -> List<ClientRecord>,
    private val delivery: DiagnosticDeliveryEvidence,
    private val observePackages: () -> Boolean,
) {
    fun snapshot(): List<ClientDiagnostic> {
        check(observePackages()) { "Package observation unavailable; refresh diagnostics" }
        return deadline.call(Deadline.Use.DIAGNOSTICS, block = ::inspectClients)
    }

    private fun inspectClients(): List<ClientDiagnostic> {
        val candidates = installed().groupBy { it.uid }
        val groups = candidates.keys.associateWith { uid ->
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            try { inspect(uid) }
            catch (cancelled: InterruptedException) { throw cancelled }
            catch (failure: Exception) {
                Log.w("TsuyuServer", "Client group could not be verified", failure)
                null
            }
        }
        val live = attachments().groupBy { it.uid }
        return candidates.flatMap { (uid, apps) ->
            val group = groups[uid]
            val connected = group != null && live[uid].orEmpty().any { it.installation == group }
            val attachment = when {
                !connected -> DiagnosticAttachment.UNCONFIRMED
                group.access.members.size == 1 -> DiagnosticAttachment.APP
                else -> DiagnosticAttachment.GROUP
            }
            val decision = group?.let { consent(it.access) } ?: DiagnosticConsent.UNVERIFIED
            apps.mapNotNull { app ->
                val verified = group?.installations?.get(app.name)
                val latest = verified ?: current(app.name)
                if (latest == null) null else {
                    check(app == latest) { "Installed clients changed; refresh diagnostics" }
                    ClientDiagnostic(app.name, app.key, delivery.outcome(app),
                        if (verified == null) DiagnosticAttachment.UNCONFIRMED else attachment,
                        if (verified == null) DiagnosticConsent.UNVERIFIED else decision,
                    )
                }
            }
        }
    }
}

internal class DiagnosticsSnapshot(
    private val managerUid: Int,
    private val rows: List<ClientDiagnostic>,
    private val caller: () -> Int = Binder::getCallingUid,
) : ITsuyuDiagnosticsSnapshot.Stub() {
    override fun getPage(offset: Int): Bundle {
        if (caller() != managerUid) throw SecurityException("Manager identity required")
        require(offset in 0..rows.size)
        val count = minOf(rows.size - offset, PAGE_SIZE)
        return Bundle().apply {
            putInt(ResultKey.DIAGNOSTICS_TOTAL, rows.size)
            repeat(count) { putBundle(it.toString(), rows[offset + it].toBundle()) }
        }
    }

    private companion object { const val PAGE_SIZE = 32 }
}

internal class DiagnosticsChanges {
    private val observers = RemoteCallbackList<ITsuyuDiagnosticsObserver>()

    @Synchronized fun watch(observer: ITsuyuDiagnosticsObserver, enabled: Boolean) {
        if (!enabled) {
            observers.unregister(observer)
        } else if (!isRegistered(observer)) {
            check(observers.register(observer)) { "Diagnostics callback unavailable; refresh diagnostics" }
        }
    }

    private fun isRegistered(observer: ITsuyuDiagnosticsObserver): Boolean {
        val binder = observer.asBinder()
        val count = observers.beginBroadcast()
        try {
            return (0 until count).any { observers.getBroadcastItem(it).asBinder() == binder }
        } finally { observers.finishBroadcast() }
    }

    @Synchronized fun changed() {
        val count = observers.beginBroadcast()
        try {
            repeat(count) { index ->
                try { observers.getBroadcastItem(index).changed() }
                catch (failure: RemoteException) { Log.w("TsuyuServer", "Diagnostics observer disconnected", failure) }
            }
        } finally { observers.finishBroadcast() }
    }
}
