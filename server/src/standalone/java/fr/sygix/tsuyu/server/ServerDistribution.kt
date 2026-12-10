/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.content.Context
import android.os.Binder
import android.util.Log
import fr.sygix.tsuyu.ipc.IUpdateCommit
import java.util.concurrent.atomic.AtomicBoolean
import android.content.IntentSender
import fr.sygix.tsuyu.ipc.IUpdateCommitGate
import fr.sygix.tsuyu.ipc.ITsuyuServer
import java.io.InputStream

internal fun updateInstallation(context: Context, userId: Int, managerUid: Int): UpdateInstallation {
    val packages = context.packageManager.packageInstaller
    val installer = UpdateInstaller(userId, abandonSession = { if (packages.getSessionInfo(it) != null) packages.abandonSession(it) })
    return object : UpdateInstallation {
        override fun shutdown() = installer.shutdown()
        override fun settleCommit(sessionId: Int): Int {
            require(sessionId > 0)
            if (installer.revokePendingCommit(sessionId)) return ITsuyuServer.UPDATE_COMMIT_REVOKED
            val info = packages.getSessionInfo(sessionId) ?: return ITsuyuServer.UPDATE_COMMIT_SETTLED
            check(info.appPackageName == UpdateInstaller.PACKAGE) { "Session does not belong to Tsuyu" }
            return if (info.isSealed) ITsuyuServer.UPDATE_COMMIT_SETTLED else ITsuyuServer.UPDATE_COMMIT_UNVERIFIED
        }
        override fun reconcile(sessionId: Int): Boolean {
            require(sessionId > 0)
            return installer.reconcile(sessionId) close@{ id ->
                val info = packages.getSessionInfo(id) ?: return@close true
                check(info.appPackageName == UpdateInstaller.PACKAGE) { "Session does not belong to Tsuyu" }
                if (info.isSealed) return@close false
                packages.abandonSession(id)
                true
            }
        }
        override fun install(apk: InputStream, size: Long, sha256: String, status: IntentSender, gate: IUpdateCommitGate): InstallOutcome =
            installer.install(apk, size, sha256, gate::stage) { prepared ->
                val available = AtomicBoolean(true)
                try {
                    gate.commit(object : IUpdateCommit.Stub() {
                        override fun submit() {
                            check(Binder.getCallingUid() == managerUid && available.compareAndSet(true, false))
                            val identity = Binder.clearCallingIdentity()
                            try {
                                submitUpdate(prepared, packages::openSession) { it.commit(status) }
                            }
                            finally { Binder.restoreCallingIdentity(identity) }
                        }
                        override fun abandon() {
                            check(Binder.getCallingUid() == managerUid)
                            val identity = Binder.clearCallingIdentity()
                            try { prepared.abandon() }
                            finally { Binder.restoreCallingIdentity(identity) }
                        }
                    })
                } finally { available.set(false) }
            }
    }
}

internal fun <S : AutoCloseable> submitUpdate(prepared: UpdateInstaller.Prepared, openSession: (Int) -> S, commit: (S) -> Unit) {
    val session = openSession(prepared.id)
    try { prepared.submit { commit(session) } }
    finally {
        try { session.close() }
        catch (failure: Exception) { Log.w("TsuyuServer", "Cannot close update session handle", failure) }
    }
}
