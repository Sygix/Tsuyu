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
import java.io.InputStream

internal fun updateInstallation(context: Context, userId: Int, managerUid: Int): UpdateInstallation {
    val packages = context.packageManager.packageInstaller
    val installer = UpdateInstaller(userId, abandonSession = { if (packages.getSessionInfo(it) != null) packages.abandonSession(it) })
    return object : UpdateInstallation {
        override fun shutdown() = installer.shutdown()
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
                                val session = packages.openSession(prepared.id)
                                try { prepared.submit { session.commit(status) } }
                                finally {
                                    try { session.close() }
                                    catch (failure: Exception) { Log.w("TsuyuServer", "Cannot close update session handle", failure) }
                                }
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
