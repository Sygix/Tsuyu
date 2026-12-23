/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.content.ComponentName
import android.content.Intent
import android.net.LocalSocket
import android.os.Binder
import android.os.Bundle
import android.os.Parcel
import android.os.Process.SHELL_UID
import fr.sygix.tsuyu.ipc.ConsentChoice
import java.io.DataInputStream
import java.io.InputStream
import java.lang.reflect.Modifier
import moe.shizuku.server.IRemoteProcess
import moe.shizuku.server.IShizukuApplication
import moe.shizuku.server.IShizukuService
import moe.shizuku.server.IShizukuServiceConnection
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import rikka.shizuku.ShizukuApiConstants.*

private const val REFUSED_UID = 10002
private const val ALLOWED_UID = 10003
private const val OTHER_ALLOWED_UID = 10004
private const val UNATTACHED_UID = 10005

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClientPrivilegesTest {
    private var caller = MANAGER_UID
    private val requests = mutableListOf<String>()
    private val commands = mutableListOf<Supervisor>()
    private val handles = mutableListOf<IRemoteProcess>()
    private var forwarded = 0
    private val storage = MemoryStorage(
        listOf(REFUSED_UID to false, ALLOWED_UID to true, OTHER_ALLOWED_UID to true).map { (uid, allowed) -> decision(uid, allowed) },
    )
    private val service = clientService(
        caller = { caller }, storage = storage, showRequest = { token, _ -> requests += token },
        launchProcess = { Supervisor().also(commands::add).session() },
    )
    private val target = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            forwarded++
            reply?.writeNoException()
            return true
        }
    }
    private val connection = object : IShizukuServiceConnection.Stub() {
        override fun connected(service: android.os.IBinder) = Unit
        override fun died() = Unit
    }
    private val userService = Bundle().apply { putParcelable(USER_SERVICE_ARG_COMPONENT, ComponentName("client", "client.Service")) }

    private val afterConsent = mapOf<String, () -> Any?>(
        "getVersion" to { service.getVersion() },
        "getUid" to { service.getUid() },
        "getSELinuxContext" to { service.getSELinuxContext() },
        "checkPermission" to { service.checkPermission("android.permission.DUMP") },
        "getSystemProperty" to { service.getSystemProperty("tsuyu.test", "") },
        "setSystemProperty" to { service.setSystemProperty("tsuyu.test", "1") },
        "newProcess" to ::command,
        "addUserService" to { service.addUserService(connection, userService) },
        "removeUserService" to { service.removeUserService(connection, userService) },
    )
    private val beforeConsent = setOf(
        "attachApplication", "requestPermission", "checkSelfPermission", "shouldShowRequestPermissionRationale", "isHidden",
    )

    private fun forTsuyuOnly(token: String) = mapOf<String, () -> Any?>(
        "exit" to { service.exit() },
        "attachUserService" to { service.attachUserService(Binder(), Bundle().apply { putString(USER_SERVICE_ARG_TOKEN, "token") }) },
        "dispatchPackageChanged" to { service.dispatchPackageChanged(Intent()) },
        "getFlagsForUid" to { service.getFlagsForUid(CLIENT_UID, 6) },
        "updateFlagsForUid" to { service.updateFlagsForUid(CLIENT_UID, 6, 2) },
        "request" to { service.request(token) },
        "accessList" to { service.accessList() },
        "applyAccessAction" to { service.applyAccessAction(CLIENT_UID, "token", false) },
        "resetRefusal" to { service.resetRefusal(REFUSED_UID) },
        "idle" to { service.idle() },
        "revoke" to { service.revoke(OTHER_ALLOWED_UID) },
        "dispatchPermissionConfirmationResult" to { answer() },
        "chooseAccess" to { service.chooseAccess(token, ConsentChoice.PERMANENT) },
        "confirm" to { service.confirm(token, true) },
    )

    @After fun stop() = service.shutdown()

    @Test fun onlyTsuyuDecidesWhoGetsAccess() {
        attach(ALLOWED_UID)
        attach(CLIENT_UID)
        service.requestPermission(7)
        val calls = forTsuyuOnly(requests.single())
        val decisions = storage.decisions
        for (stranger in listOf(CLIENT_UID, ALLOWED_UID, 0, SHELL_UID, 100_000 + MANAGER_UID)) {
            caller = stranger
            assertRefused("caller $stranger", "Manager identity required", calls)
            assertEquals("caller $stranger", decisions, storage.decisions)
        }
        caller = MANAGER_UID
        answer()
        assertEquals(decisions + decision(CLIENT_UID, true), storage.decisions)
    }

    @Test fun anAppWithoutConsentReachesNoPrivilegedCall() {
        val calls = afterConsent + ("forwarded transaction" to ::forward)
        attach(CLIENT_UID)
        assertRefused("undecided app", "Permission denied", calls)
        attach(REFUSED_UID)
        assertRefused("refused app", "Permission denied", calls)
        caller = UNATTACHED_UID
        assertRefused("unattached app", "Attach first", calls)
        assertEquals(0, commands.size)
        assertEquals(0, forwarded)
        attach(ALLOWED_UID)
        command()
        forward()
        assertEquals(1, commands.size)
        assertEquals(1, forwarded)
    }

    @Test fun everyCallOfferedToAppsHasAnAccessRule() {
        val offered = IShizukuService::class.java.declaredMethods.filter { Modifier.isAbstract(it.modifiers) }.map { it.name }
        assertEquals(emptyList<String>(), offered - forTsuyuOnly("token").keys - afterConsent.keys - beforeConsent)
    }

    @Test fun commandsAreLimitedPerAppAndEndWithItsConsent() {
        attach(OTHER_ALLOWED_UID)
        command()
        attach(ALLOWED_UID)
        val process = command()
        repeat(15) { command() }
        assertThrows("command 17", IllegalStateException::class.java) { command() }
        assertEquals(17, commands.size)
        caller = OTHER_ALLOWED_UID
        assertEquals("Process owner required", assertThrows("command of another app", IllegalStateException::class.java) { process.alive() }.message)
        caller = MANAGER_UID
        service.revoke(ALLOWED_UID)
        assertEquals(listOf(true) + List(16) { false }, commands.map { it.isAlive })
        caller = ALLOWED_UID
        assertEquals("Permission denied", assertThrows("command after revocation", IllegalStateException::class.java) { process.alive() }.message)
    }

    private fun Supervisor.session() = SessionProcess(this, LocalSocket(), DataInputStream(object : InputStream() {
        override fun read(): Int { stopped.await(); return -1 }
    }), 124, 123) { destroy() }

    private fun decision(uid: Int, allowed: Boolean) = AccessDecision(AccessGroup(uid, mapOf("client" to "signer")), allowed)

    private fun attach(uid: Int) {
        caller = uid
        service.attachApplication(object : IShizukuApplication.Stub() {
            override fun bindApplication(data: Bundle) = Unit
            override fun dispatchRequestPermissionResult(code: Int, data: Bundle) = Unit
            override fun showPermissionConfirmation(uid: Int, pid: Int, name: String, code: Int) = Unit
        }, Bundle().apply {
            putString(ATTACH_APPLICATION_PACKAGE_NAME, "client")
            putInt(ATTACH_APPLICATION_API_VERSION, 13)
        })
    }

    private fun answer() = service.dispatchPermissionConfirmationResult(
        CLIENT_UID, 123, 7, Bundle().apply { putBoolean(REQUEST_PERMISSION_REPLY_ALLOWED, true) },
    )

    private fun command() = service.newProcess(arrayOf("id"), null, null).also(handles::add)

    private fun forward() {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(BINDER_DESCRIPTOR)
            data.writeStrongBinder(target)
            data.writeInt(1)
            data.writeInt(0)
            service.transact(BINDER_TRANSACTION_transact, data, reply, 0)
            reply.readException()
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun assertRefused(who: String, reason: String, calls: Map<String, () -> Any?>) {
        val outcomes = calls.mapValues { (_, call) ->
            val outcome = runCatching { call() }
            (outcome.exceptionOrNull() as? SecurityException)?.message ?: "$outcome"
        }
        assertEquals("$who not refused with \"$reason\"", emptyMap<String, String>(), outcomes.filterValues { it != reason })
    }
}
