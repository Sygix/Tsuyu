/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import android.os.Bundle
import fr.sygix.tsuyu.ipc.ClientDiagnostic
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ipc.DiagnosticAttachment
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.DiagnosticDelivery
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsObserver
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsSnapshot
import fr.sygix.tsuyu.start.TestServerStub

internal class ClientsServer(vararg installed: String) : TestServerStub() {
    data class Decision(val uid: Int, val packages: List<String>, val choice: ConsentChoice?)

    val apps = installed.associateWithTo(linkedMapOf()) { InstalledApp(it.hashCode(), it) }
    val decisions = mutableListOf<Decision>()
    val evidence = mutableMapOf<String, ClientDiagnostic>()
    val undelivered = arrayListOf<String>()
    val lost = arrayListOf<String>()
    val actions = mutableListOf<Triple<Int, String, Boolean>>()
    var observer: ITsuyuDiagnosticsObserver? = null
    var reads = 0
    var failing = false
    var rejectingWatch = false
    var act: (Int, Boolean) -> Boolean = { uid, _ -> decisions.removeAll { it.uid == uid } }

    fun uid(name: String) = apps.getValue(name).uid
    fun decide(name: String, choice: ConsentChoice?) {
        decisions.removeAll { it.uid == uid(name) }
        decisions += Decision(uid(name), apps.filterValues { it.uid == uid(name) }.keys.toList(), choice)
    }

    override fun watchClientDiagnostics(observer: ITsuyuDiagnosticsObserver, watch: Boolean) {
        check(!watch || !rejectingWatch) { "Observer refused" }
        this.observer = observer.takeIf { watch }
    }

    override fun getClientDiagnostics(): ITsuyuDiagnosticsSnapshot {
        reads++
        check(!failing) { "Snapshot expired" }
        val rows = apps.keys.map { evidence[it] ?: diagnostic(it) }
        return object : ITsuyuDiagnosticsSnapshot.Stub() {
            override fun getPage(offset: Int) = Bundle().apply {
                putInt("total", rows.size)
                rows.getOrNull(offset)?.let { putBundle("0", it.toBundle()) }
            }
        }
    }

    override fun getAccess(): Bundle = error("Reading applications must not rewrite decisions")

    override fun getAccessForDiagnosticsRecovery() = Bundle().apply {
        putIntArray("uids", decisions.map { it.uid }.toIntArray())
        putIntArray("cleanupPending", decisions.filter { it.choice == null }.map { it.uid }.toIntArray())
        putIntArray("refused", decisions.filter { it.choice == ConsentChoice.REFUSE }.map { it.uid }.toIntArray())
        putStringArrayList("deliveryFailures", undelivered)
        putStringArrayList("unverifiedConnections", lost)
        decisions.forEach { decision ->
            decision.choice?.let { putInt("choice-${decision.uid}", it.wire) }
            putString("action-${decision.uid}", "token-${decision.uid}")
            putStringArrayList(decision.uid.toString(), ArrayList(decision.packages))
        }
    }

    override fun applyAccessAction(uid: Int, token: String, reset: Boolean): Boolean {
        actions += Triple(uid, token, reset)
        return act(uid, reset)
    }

    companion object {
        fun diagnostic(
            name: String,
            delivery: DiagnosticDelivery = DiagnosticDelivery.UNKNOWN,
            attachment: DiagnosticAttachment = DiagnosticAttachment.UNCONFIRMED,
            consent: DiagnosticConsent = DiagnosticConsent.UNDECIDED,
        ) = ClientDiagnostic(name, name, delivery, attachment, consent)
    }
}
