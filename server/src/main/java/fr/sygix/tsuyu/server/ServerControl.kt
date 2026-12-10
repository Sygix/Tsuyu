/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.os.Binder
import android.system.Os
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsObserver
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsSnapshot
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.ipc.IUpdateCommitGate

internal class ServerControl(
    private val managerUid: Int,
    private val ready: () -> Boolean,
    private val stop: () -> Unit,
    private val caller: () -> Int = Binder::getCallingUid,
    private val processUid: () -> Int = Os::getuid,
    private val clients: ClientService? = null,
    private val persistence: PersistenceControl? = null,
    private val updates: UpdateInstallation? = null,
    private val diagnostics: ClientDiagnostics? = null,
    private val diagnosticsChanges: DiagnosticsChanges? = null,
) : ITsuyuServer.Stub() {
    private fun enforceManager() { if (caller() != managerUid) throw SecurityException("Manager identity required") }
    override fun getUid(): Int { enforceManager(); return processUid() }
    override fun isReady(): Boolean { enforceManager(); return ready() }
    override fun exit() { enforceManager(); stop() }
    override fun getClientService(): android.os.IBinder { enforceManager(); return requireNotNull(clients) }
    override fun getRequest(token: String): android.os.Bundle { enforceManager(); return requireNotNull(clients).request(token) }
    override fun confirm(token: String, allowed: Boolean) { enforceManager(); requireNotNull(clients).confirm(token, allowed) }
    override fun chooseAccess(token: String, choice: Int): Int {
        enforceManager()
        return requireNotNull(clients).chooseAccess(token, ConsentChoice.fromWire(choice)).wire
    }
    override fun applyAccessAction(uid: Int, token: String, reset: Boolean): Boolean {
        enforceManager()
        return requireNotNull(clients).applyAccessAction(uid, token, reset)
    }
    override fun getAccess(): android.os.Bundle { enforceManager(); return requireNotNull(clients).accessList() }
    override fun getAccessForDiagnosticsRecovery(): android.os.Bundle {
        enforceManager()
        return requireNotNull(clients).accessList(readOnly = true)
    }
    override fun revoke(uid: Int) { enforceManager(); requireNotNull(clients).revoke(uid) }
    override fun resetRefusal(uid: Int): Boolean { enforceManager(); return requireNotNull(clients).resetRefusal(uid) }
    override fun isIdle(): Boolean { enforceManager(); return requireNotNull(clients).idle() }
    override fun getClientDiagnostics(): ITsuyuDiagnosticsSnapshot {
        enforceManager()
        check(ready()) { "Service is not ready" }
        val identity = Binder.clearCallingIdentity()
        try {
            return DiagnosticsSnapshot(managerUid, requireNotNull(diagnostics).snapshot(), caller)
        } finally { Binder.restoreCallingIdentity(identity) }
    }
    override fun watchClientDiagnostics(observer: ITsuyuDiagnosticsObserver, watch: Boolean) {
        enforceManager()
        requireNotNull(diagnosticsChanges).watch(observer, watch)
    }
    override fun installUpdate(apk: android.os.ParcelFileDescriptor, size: Long, sha256: String): android.os.Bundle {
        enforceManager()
        apk.close()
        return installationResult(InstallOutcome(InstallStatus.UNSUPPORTED))
    }
    override fun installVerifiedUpdate(apk: android.os.ParcelFileDescriptor, size: Long, sha256: String, status: android.content.IntentSender, gate: IUpdateCommitGate): android.os.Bundle {
        enforceManager()
        val identity = Binder.clearCallingIdentity()
        try {
            val outcome = android.os.ParcelFileDescriptor.AutoCloseInputStream(apk).use { requireNotNull(updates).install(it, size, sha256, status, gate) }
            return installationResult(outcome)
        } finally { Binder.restoreCallingIdentity(identity) }
    }
    private fun installationResult(outcome: InstallOutcome) =
        android.os.Bundle().apply { putString("status", outcome.status.name); putString("detail", outcome.detail) }
    override fun reconcileUpdateSession(sessionId: Int): Boolean {
        enforceManager()
        val identity = Binder.clearCallingIdentity()
        try { return requireNotNull(updates).reconcile(sessionId) }
        finally { Binder.restoreCallingIdentity(identity) }
    }
    override fun settleUpdateCommit(sessionId: Int): Int {
        enforceManager()
        val identity = Binder.clearCallingIdentity()
        try { return requireNotNull(updates).settleCommit(sessionId) }
        finally { Binder.restoreCallingIdentity(identity) }
    }
    override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
        try { return super.onTransact(code, data, reply, flags) }
        catch (failure: android.os.RemoteException) { throw failure }
        catch (failure: RuntimeException) { throw failure }
        catch (failure: Exception) { throw IllegalStateException("Manager operation failed; check the service and retry", failure) }
    }
    private fun snapshot(operation: () -> PersistenceSnapshot): android.os.Bundle {
        enforceManager()
        val identity = Binder.clearCallingIdentity()
        try {
            val result = operation()
            return android.os.Bundle().apply { putString("uid", result.uid.name); putString("package", result.pkg.name); if (result.expiry != null) putLong("expiry", result.expiry); putBoolean("ready", result.ready); putBoolean("schedulable", result.schedulable) }
        } finally { Binder.restoreCallingIdentity(identity) }
    }
    override fun getPersistence() = snapshot { requireNotNull(persistence).status() }
    override fun preparePersistence() = snapshot { requireNotNull(persistence).prepare() }
    override fun disableKeyExpiry() = snapshot { requireNotNull(persistence).disableExpiry() }
}
