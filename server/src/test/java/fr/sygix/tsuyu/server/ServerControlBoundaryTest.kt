/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.app.PendingIntent
import android.content.Intent
import android.content.IntentSender
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.Process
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ipc.ConsentOutcome
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsObserver
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.ipc.IUpdateCommit
import fr.sygix.tsuyu.ipc.IUpdateCommitGate
import fr.sygix.tsuyu.ipc.PersistenceWire
import fr.sygix.tsuyu.ipc.Preparation
import java.io.File
import java.io.InputStream
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import moe.shizuku.server.IShizukuApplication
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowBinder
import rikka.shizuku.ShizukuApiConstants.ATTACH_APPLICATION_PACKAGE_NAME

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [ServerControlBoundaryTest.CallingIdentity::class])
class ServerControlBoundaryTest {
    @Implements(Binder::class)
    class CallingIdentity : ShadowBinder() {
        companion object {
            val trace = mutableListOf<String>()

            @Implementation @JvmStatic fun clearCallingIdentity(): Long {
                val caller = Binder.getCallingUid()
                trace += "clear"
                setCallingUid(Process.SHELL_UID)
                return caller.toLong()
            }

            @Implementation @JvmStatic fun restoreCallingIdentity(token: Long) {
                trace += "restore"
                setCallingUid(token.toInt())
            }
        }
    }

    private val trace = CallingIdentity.trace
    private var ready = true
    private var failing = false
    private fun reached(collaborator: String) {
        trace += "$collaborator:${Binder.getCallingUid()}"
        check(!failing) { "$collaborator failed" }
    }

    private val updates = object : UpdateInstallation {
        override fun install(apk: InputStream, size: Long, sha256: String, status: IntentSender, gate: IUpdateCommitGate): InstallOutcome {
            reached("updates")
            return InstallOutcome(InstallStatus.SUBMITTED, "detail")
        }
        override fun reconcile(sessionId: Int): Boolean { reached("updates"); return true }
        override fun settleCommit(sessionId: Int): Int { reached("updates"); return ITsuyuServer.UPDATE_COMMIT_SETTLED }
    }
    private val clients = clientService(caller = { Binder.getCallingUid().also { trace += "clients:$it" } })
    private val server = serverControl(
        ready = { reached("ready"); ready },
        stop = { reached("stop") },
        processUid = { reached("processUid"); Process.SHELL_UID },
        clients = clients,
        persistence = PersistenceControl({ command -> reached("persistence ${command[1]}"); CommandResult(0, "1") }),
        updates = updates,
        diagnostics = clientDiagnostics { reached("diagnostics"); true },
    )
    private val observer = object : ITsuyuDiagnosticsObserver.Stub() {
        override fun changed() = Unit
        override fun linkToDeath(recipient: IBinder.DeathRecipient, flags: Int) = reached("observer")
    }
    private val gate = object : IUpdateCommitGate.Stub() {
        override fun commit(operation: IUpdateCommit) = error("Unexpected commit")
        override fun stage(sessionId: Int) = error("Unexpected stage")
    }
    private val context = RuntimeEnvironment.getApplication()
    private val status = PendingIntent.getBroadcast(context, 0, Intent("test.status"), PendingIntent.FLAG_IMMUTABLE).intentSender
    private val apk = File.createTempFile("tsuyu", ".apk")
    private val operations = ITsuyuServer::class.java.declaredMethods.filter { Modifier.isAbstract(it.modifiers) }.sortedBy { it.name }

    @Before fun startAsManager() = callAs(MANAGER_UID)

    private fun callAs(uid: Int) {
        ShadowBinder.setCallingUid(uid)
        trace.clear()
    }
    private fun openApk() = ParcelFileDescriptor.open(apk, ParcelFileDescriptor.MODE_READ_ONLY)
    private fun call(method: Method, descriptor: ParcelFileDescriptor): Any? {
        val arguments = method.parameterTypes.map { type ->
            when (type) {
                Int::class.java -> 1
                Long::class.java -> 1L
                Boolean::class.java -> true
                String::class.java -> "0".repeat(64)
                ParcelFileDescriptor::class.java -> descriptor
                IntentSender::class.java -> status
                IUpdateCommitGate::class.java -> gate
                ITsuyuDiagnosticsObserver::class.java -> observer
                else -> error("No sample argument for ${method.name}: $type")
            }
        }
        trace.clear()
        return try { method.invoke(server, *arguments.toTypedArray()) }
        catch (failure: InvocationTargetException) { throw failure.targetException }
    }

    @Test fun everyOperationRejectsStrangersBeforeReachingAnything() {
        assertFalse(operations.isEmpty())
        val otherUserManager = 100_000 + MANAGER_UID
        listOf(MANAGER_UID + 1, 0, Process.SHELL_UID, otherUserManager).forEach { stranger ->
            operations.forEach { method ->
                callAs(stranger)
                openApk().use { descriptor ->
                    assertThrows("${method.name} as $stranger", SecurityException::class.java) { call(method, descriptor) }
                    assertEquals("${method.name} as $stranger", emptyList<String>(), trace)
                }
            }
        }
    }

    @Test fun everyOperationReachesItsCollaboratorWithTheExpectedIdentity() {
        val asCaller = { name: String -> listOf("$name:$MANAGER_UID") }
        fun asShell(vararg names: String) = listOf("clear") + names.map { "$it:${Process.SHELL_UID}" } + "restore"
        val expected = mapOf(
            "getUid" to asCaller("processUid"),
            "isReady" to asCaller("ready"),
            "exit" to asCaller("stop"),
            "getClientService" to emptyList(),
            "installUpdate" to emptyList(),
            "watchClientDiagnostics" to asCaller("observer"),
            "getClientDiagnostics" to asCaller("ready") + asShell("diagnostics"),
            "getPersistence" to asShell("persistence get"),
            "preparePersistence" to asShell("persistence get", "persistence set"),
            "disableKeyExpiry" to asShell("persistence get", "persistence put"),
            "installVerifiedUpdate" to asShell("updates"),
            "reconcileUpdateSession" to asShell("updates"),
            "settleUpdateCommit" to asShell("updates"),
        )
        val delegatedToClients = setOf(
            "getRequest", "confirm", "chooseAccess", "applyAccessAction", "getAccess", "getAccessForDiagnosticsRecovery",
            "revoke", "resetRefusal", "isIdle",
        )
        assertEquals(operations.map { it.name }.toSet(), expected.keys + delegatedToClients)
        operations.forEach { method ->
            callAs(MANAGER_UID)
            openApk().use { call(method, it) }
            if (method.name in delegatedToClients) assertEquals(method.name, asCaller("clients"), trace.take(1))
            else assertEquals(method.name, expected[method.name], trace.distinct())
            assertEquals(method.name, MANAGER_UID, Binder.getCallingUid())
        }
    }

    @Test fun failedCollaboratorsStillRestoreTheCallerAndCloseTheReceivedFile() {
        failing = true
        listOf("disableKeyExpiry", "installVerifiedUpdate", "reconcileUpdateSession", "settleUpdateCommit").forEach { name ->
            callAs(MANAGER_UID)
            val descriptor = openApk()
            assertThrows(name, IllegalStateException::class.java) { call(operations.single { it.name == name }, descriptor) }
            assertEquals(name, "clear", trace.first())
            assertEquals(name, "restore", trace.last())
            assertEquals(name, MANAGER_UID, Binder.getCallingUid())
            if (name == "installVerifiedUpdate") assertThrows(IllegalStateException::class.java) { descriptor.fd }
            else descriptor.close()
        }
        val unobservable = serverControl(diagnostics = clientDiagnostics { false })
        callAs(MANAGER_UID)
        assertThrows(IllegalStateException::class.java) { unobservable.clientDiagnostics }
        assertEquals(listOf("clear", "restore"), trace)
        assertEquals(MANAGER_UID, Binder.getCallingUid())
    }

    @Test fun diagnosticsAreRefusedBeforeReadinessWithoutClearingTheCaller() {
        ready = false
        assertThrows(IllegalStateException::class.java) { server.clientDiagnostics }
        assertEquals(listOf("ready:$MANAGER_UID"), trace)
    }

    @Test fun resultsKeepTheirWireFormat() {
        val unsupported = serverControl(persistence = PersistenceControl({ args ->
            if (args[0].endsWith("settings")) CommandResult(0, "1") else CommandResult(1, "Unknown operation")
        }))
        assertEquals(
            PersistenceWire(Preparation.UNSUPPORTED, Preparation.UNSUPPORTED, expiry = 1L, ready = false, schedulable = true),
            PersistenceWire.fromBundle(unsupported.persistence),
        )
        val installed = server.installVerifiedUpdate(openApk(), 1, "0".repeat(64), status, gate)
        assertEquals(setOf("status", "detail"), installed.keySet())
        assertEquals("SUBMITTED", installed.getString("status"))
        assertEquals("detail", installed.getString("detail"))
        assertTrue(server.reconcileUpdateSession(1))
        assertEquals(ITsuyuServer.UPDATE_COMMIT_SETTLED, server.settleUpdateCommit(1))
        assertSame(clients, server.clientService)
    }

    @Test fun onlyTheRecoveryListKeepsStaleDecisions() {
        val storage = MemoryStorage(listOf(AccessDecision(AccessGroup(CLIENT_UID, mapOf("client" to "previous-signer")), true)))
        val server = serverControl(clients = clientService(storage = storage))
        server.accessForDiagnosticsRecovery
        assertEquals(1, storage.decisions.size)
        server.access
        assertTrue(storage.decisions.isEmpty())
    }

    @Test fun accessActionsForwardTheirTokenAndReset() {
        val storage = MemoryStorage(listOf(AccessDecision(AccessGroup(CLIENT_UID, mapOf("client" to "signer")), false)))
        val server = serverControl(clients = clientService(storage = storage))
        val token = requireNotNull(server.access.getString("action-$CLIENT_UID"))
        assertFalse(server.applyAccessAction(CLIENT_UID, "other", true))
        assertFalse(server.applyAccessAction(CLIENT_UID, token, false))
        assertEquals(1, storage.decisions.size)
        assertTrue(server.applyAccessAction(CLIENT_UID, token, true))
        assertTrue(storage.decisions.isEmpty())
    }

    @Test fun choicesAreTranslatedFromAndToTheWireWhileAPendingRequestKeepsTheServerBusy() {
        val requests = mutableListOf<String>()
        val storage = MemoryStorage()
        val service = clientService(storage = storage, showRequest = { token, _ -> requests += token })
        val server = serverControl(clients = service)
        try {
            assertTrue(server.isIdle)
            callAs(CLIENT_UID)
            service.attachApplication(object : IShizukuApplication.Stub() {
                override fun bindApplication(data: Bundle) = Unit
                override fun dispatchRequestPermissionResult(code: Int, data: Bundle) = Unit
                override fun showPermissionConfirmation(uid: Int, pid: Int, name: String, code: Int) = Unit
            }, Bundle().apply { putString(ATTACH_APPLICATION_PACKAGE_NAME, "client") })
            service.requestPermission(1)
            callAs(MANAGER_UID)
            assertFalse(server.isIdle)
            assertThrows(IllegalArgumentException::class.java) { server.chooseAccess(requests.single(), 5) }
            assertEquals(ConsentOutcome.ACCEPTED.wire, server.chooseAccess(requests.single(), ConsentChoice.PERMANENT.wire))
            assertTrue(storage.decisions.single().allowed)
            assertEquals(ConsentOutcome.EXPIRED.wire, server.chooseAccess("unknown", ConsentChoice.PERMANENT.wire))
        } finally { service.shutdown() }
    }

    @Test fun diagnosticsObserverIsAddedAndRemoved() {
        val changes = DiagnosticsChanges()
        val server = serverControl(diagnosticsChanges = changes)
        var notifications = 0
        val observer = object : ITsuyuDiagnosticsObserver.Stub() {
            override fun changed() { notifications++ }
        }
        server.watchClientDiagnostics(observer, true)
        changes.changed()
        server.watchClientDiagnostics(observer, false)
        changes.changed()
        assertEquals(1, notifications)
    }

    @Test fun managerReadsTheUidAndReadinessAndStopsTheServer() {
        var ready = false
        var stopped = false
        val server = serverControl(ready = { ready }, stop = { stopped = true }, caller = { MANAGER_UID })
        assertEquals(2000, server.uid)
        assertFalse(server.isReady)
        ready = true
        assertTrue(server.isReady)
        server.exit()
        assertTrue(stopped)
    }

    @Test fun checkedPlatformFailuresAreMarshalableBinderErrors() {
        val server = serverControl(caller = { 10100 }, processUid = { throw java.io.IOException("Platform lookup failed") })
        val request = android.os.Parcel.obtain()
        val reply = android.os.Parcel.obtain()
        try {
            request.writeInterfaceToken("fr.sygix.tsuyu.ipc.ITsuyuServer")
            val failure = runCatching { server.transact(1, request, reply, 0); reply.readException() }.exceptionOrNull()
            assertTrue(failure is IllegalStateException)
        } finally { request.recycle(); reply.recycle() }
    }

    @Test fun refusedInstallsCloseTheReceivedFile() {
        listOf("installUpdate", "installVerifiedUpdate").forEach { name ->
            callAs(MANAGER_UID + 1)
            val descriptor = openApk()
            val refusal = assertThrows(name, SecurityException::class.java) { call(operations.single { it.name == name }, descriptor) }
            assertEquals(name, "Manager identity required", refusal.message)
            assertEquals(name, emptyList<String>(), trace)
            assertThrows(name, IllegalStateException::class.java) { descriptor.fd }
        }
    }

    @Test fun legacyInstallIsUnsupportedAndClosesTheReceivedFile() {
        val descriptor = openApk()
        val result = server.installUpdate(descriptor, 1, "0".repeat(64))
        assertEquals("UNSUPPORTED", result.getString("status"))
        assertEquals("", result.getString("detail"))
        assertThrows(IllegalStateException::class.java) { descriptor.fd }
    }
}
