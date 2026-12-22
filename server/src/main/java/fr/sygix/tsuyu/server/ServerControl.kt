/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.content.IntentSender
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import android.system.Os
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsObserver
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsSnapshot
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.ipc.IUpdateCommitGate
import fr.sygix.tsuyu.ipc.ManagerContract.ResultKey
import fr.sygix.tsuyu.ipc.PersistenceWire
import java.io.FileInputStream

internal class ServerControl(
    private val managerUid: Int,
    private val ready: () -> Boolean,
    private val stop: () -> Unit,
    private val clients: ClientService,
    private val persistence: PersistenceControl,
    private val updates: UpdateInstallation,
    private val diagnostics: ClientDiagnostics,
    private val diagnosticsChanges: DiagnosticsChanges,
    private val caller: () -> Int = Binder::getCallingUid,
    private val processUid: () -> Int = Os::getuid,
) : ITsuyuServer.Stub() {
    private fun enforceManager() { if (caller() != managerUid) throw SecurityException("Manager identity required") }

    private inline fun <T> asManager(block: () -> T): T {
        enforceManager()
        return block()
    }

    private inline fun <T> cleared(block: () -> T): T {
        val identity = Binder.clearCallingIdentity()
        try { return block() }
        finally { Binder.restoreCallingIdentity(identity) }
    }

    private inline fun <T> asManagerCleared(block: () -> T): T = asManager { cleared(block) }

    override fun getUid(): Int = asManager { processUid() }
    override fun isReady(): Boolean = asManager { ready() }
    override fun exit() = asManager { stop() }

    override fun getClientService(): IBinder = asManager { clients }
    override fun getRequest(token: String): Bundle = asManager { clients.request(token) }
    override fun confirm(token: String, allowed: Boolean) = asManager { clients.confirm(token, allowed) }
    override fun chooseAccess(token: String, choice: Int): Int =
        asManager { clients.chooseAccess(token, ConsentChoice.fromWire(choice)).wire }
    override fun applyAccessAction(uid: Int, token: String, reset: Boolean): Boolean =
        asManager { clients.applyAccessAction(uid, token, reset) }
    override fun getAccess(): Bundle = asManager { clients.accessList() }
    override fun getAccessForDiagnosticsRecovery(): Bundle = asManager { clients.accessList(readOnly = true) }
    override fun revoke(uid: Int) = asManager { clients.revoke(uid) }
    override fun resetRefusal(uid: Int): Boolean = asManager { clients.resetRefusal(uid) }
    override fun isIdle(): Boolean = asManager { clients.idle() }

    override fun getClientDiagnostics(): ITsuyuDiagnosticsSnapshot = asManager {
        check(ready()) { "Service is not ready" }
        cleared { DiagnosticsSnapshot(managerUid, diagnostics.snapshot(), caller) }
    }
    override fun watchClientDiagnostics(observer: ITsuyuDiagnosticsObserver, watch: Boolean) =
        asManager { diagnosticsChanges.watch(observer, watch) }

    override fun installUpdate(apk: ParcelFileDescriptor, size: Long, sha256: String): Bundle =
        apk.use { asManager { installationResult(InstallOutcome(InstallStatus.UNSUPPORTED)) } }
    override fun installVerifiedUpdate(apk: ParcelFileDescriptor, size: Long, sha256: String, status: IntentSender, gate: IUpdateCommitGate): Bundle =
        apk.use {
            asManagerCleared { installationResult(updates.install(FileInputStream(apk.fileDescriptor), size, sha256, status, gate)) }
        }
    override fun reconcileUpdateSession(sessionId: Int): Boolean = asManagerCleared { updates.reconcile(sessionId) }
    override fun settleUpdateCommit(sessionId: Int): Int = asManagerCleared { updates.settleCommit(sessionId) }
    private fun installationResult(outcome: InstallOutcome) =
        Bundle().apply { putString(ResultKey.INSTALL_STATUS, outcome.status.name); putString("detail", outcome.detail) }

    override fun getPersistence(): Bundle = asManagerCleared { persistenceResult(persistence.status()) }
    override fun preparePersistence(): Bundle = asManagerCleared { persistenceResult(persistence.prepare()) }
    override fun disableKeyExpiry(): Bundle = asManagerCleared { persistenceResult(persistence.disableExpiry()) }
    private fun persistenceResult(result: PersistenceSnapshot) =
        PersistenceWire(
            uid = result.uid,
            pkg = result.pkg,
            expiry = result.expiry,
            ready = result.ready,
            schedulable = result.schedulable,
        ).toBundle()

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        try { return super.onTransact(code, data, reply, flags) }
        catch (failure: RemoteException) { throw failure }
        catch (failure: RuntimeException) { throw failure }
        catch (failure: Exception) { throw IllegalStateException("Manager operation failed; check the service and retry", failure) }
    }
}
