/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageInstaller.SessionParams
import android.os.Process.SHELL_UID
import fr.sygix.tsuyu.ipc.ITsuyuServer.UPDATE_COMMIT_SETTLED
import fr.sygix.tsuyu.ipc.ITsuyuServer.UPDATE_COMMIT_UNVERIFIED
import fr.sygix.tsuyu.ipc.IUpdateCommit
import fr.sygix.tsuyu.ipc.IUpdateCommitGate
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBinder
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateSessionTest {
    private val context = RuntimeEnvironment.getApplication()
    private val sessions = context.packageManager.packageInstaller
    private val updates = updateInstallation(context, 0, MANAGER_UID)

    private fun session(owner: String, sealed: Boolean): Int {
        val id = sessions.createSession(SessionParams(SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(owner) })
        ReflectionHelpers.setField(sessions.getSessionInfo(id), "sealed", sealed)
        return id
    }

    @Test fun onlyAnUpdateThatWasNotSentIsAbandoned() {
        val unsent = session(UpdateInstaller.PACKAGE, sealed = false)
        val sent = session(UpdateInstaller.PACKAGE, sealed = true)
        val gone = 9_999
        assertEquals(
            listOf(UPDATE_COMMIT_UNVERIFIED, UPDATE_COMMIT_SETTLED, UPDATE_COMMIT_SETTLED),
            listOf(unsent, sent, gone).map(updates::settleCommit),
        )
        assertEquals(listOf(true, false, true), listOf(unsent, sent, gone).map(updates::reconcile))
        assertEquals(listOf(sent), sessions.allSessions.map { it.sessionId })
    }

    @Test fun theSessionOfAnotherAppIsNeverTouched() {
        val other = session("other", sealed = false)
        assertThrows("settleCommit", IllegalStateException::class.java) { updates.settleCommit(other) }
        assertThrows("reconcile", IllegalStateException::class.java) { updates.reconcile(other) }
        assertEquals(listOf(other), sessions.allSessions.map { it.sessionId })
    }

    @Test fun onlyTsuyuSubmitsOrAbandonsAnUpdate() {
        val id = session(UpdateInstaller.PACKAGE, sealed = false)
        val installer = updates.javaClass.declaredFields.single { it.type == UpdateInstaller::class.java }.name
        ReflectionHelpers.setField(ReflectionHelpers.getField<UpdateInstaller>(updates, installer), "launch") { _: List<String> ->
            Supervisor("Success: created install session [$id]").apply { destroy() }
        }
        val gate = object : IUpdateCommitGate.Stub() {
            override fun stage(sessionId: Int) = true
            override fun commit(operation: IUpdateCommit): Boolean {
                for (stranger in listOf(CLIENT_UID, 0, SHELL_UID)) {
                    ShadowBinder.setCallingUid(stranger)
                    assertThrows("submit by $stranger", IllegalStateException::class.java) { operation.submit() }
                    assertThrows("abandon by $stranger", IllegalStateException::class.java) { operation.abandon() }
                }
                assertEquals(listOf(id), sessions.allSessions.map { it.sessionId })
                ShadowBinder.setCallingUid(MANAGER_UID)
                operation.submit()
                return true
            }
        }
        val apk = "abc".toByteArray()
        val digest = MessageDigest.getInstance("SHA-256").digest(apk).toHexString()
        val status = PendingIntent.getBroadcast(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE).intentSender
        assertEquals(InstallOutcome(InstallStatus.SUBMITTED), updates.install(apk.inputStream(), apk.size.toLong(), digest, status, gate))
    }
}
