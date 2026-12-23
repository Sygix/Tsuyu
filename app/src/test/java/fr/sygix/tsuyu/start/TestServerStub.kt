/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.start

import android.os.Binder
import android.os.Bundle
import fr.sygix.tsuyu.ipc.ConsentOutcome
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsObserver
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsSnapshot
import fr.sygix.tsuyu.ipc.ITsuyuServer

internal const val SERVER_PID = 123

internal fun ServerBroker.connectReadyServer() {
    val (token, generation) = prepare()
    receive(2000, Bundle().apply {
        putString("token", token)
        putString("generation", generation)
        putBinder("server", object : TestServerStub() {
            override fun getUid() = 2000
            override fun isReady() = true
            override fun exit() = Unit
        })
    }, SERVER_PID)
}

abstract class TestServerStub : ITsuyuServer.Stub() {
    override fun getClientService() = Binder()
    override fun getRequest(token: String) = Bundle()
    override fun confirm(token: String, allowed: Boolean) = Unit
    override fun chooseAccess(token: String, choice: Int) = ConsentOutcome.ACCEPTED.wire
    override fun applyAccessAction(uid: Int, token: String, reset: Boolean): Boolean {
        if (reset) return resetRefusal(uid)
        revoke(uid)
        return true
    }
    override fun getAccess() = Bundle()
    override fun getAccessForDiagnosticsRecovery() = getAccess()
    override fun getClientDiagnostics(): ITsuyuDiagnosticsSnapshot = error("No diagnostic snapshot")
    override fun watchClientDiagnostics(observer: ITsuyuDiagnosticsObserver, watch: Boolean) = Unit
    override fun revoke(uid: Int) = Unit
    override fun getPersistence() = Bundle()
    override fun preparePersistence() = Bundle()
    override fun disableKeyExpiry() = Bundle()
    override fun resetRefusal(uid: Int) = false
    override fun isIdle() = true
    override fun installUpdate(apk: android.os.ParcelFileDescriptor, size: Long, sha256: String) = Bundle()
    override fun installVerifiedUpdate(apk: android.os.ParcelFileDescriptor, size: Long, sha256: String, status: android.content.IntentSender, gate: fr.sygix.tsuyu.ipc.IUpdateCommitGate) = Bundle()
    override fun reconcileUpdateSession(sessionId: Int) = true
    override fun settleUpdateCommit(sessionId: Int) = ITsuyuServer.UPDATE_COMMIT_UNVERIFIED
}
