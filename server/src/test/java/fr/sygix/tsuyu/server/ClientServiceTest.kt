/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.content.Intent
import android.os.Bundle
import android.os.Binder
import android.os.IBinder
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ipc.ConsentOutcome
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import moe.shizuku.server.IShizukuApplication
import moe.shizuku.server.IShizukuService
import moe.shizuku.server.IShizukuServiceConnection
import org.junit.Assert.*
import org.junit.Test
import org.junit.After
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import rikka.shizuku.ShizukuApiConstants.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ClientServiceTest {
    private var uid = 110001
    private var pid = 123
    private var group = AccessGroup(uid, mapOf("client" to "signer"))
    private var missingUid: Int? = null
    private var storageFails = false
    private var beforeWrite: () -> Unit = {}
    private val storage = object : AccessStorage {
        var decisions = emptyList<AccessDecision>()
        var writes = 0
        override fun read() = decisions
        override fun write(decisions: List<AccessDecision>) {
            writes++
            check(!storageFails)
            beforeWrite()
            this.decisions = decisions
        }
    }
    private val deadline = Deadline()
    private val identities = ClientIdentity(deadline) { requested -> check(requested != missingUid); group }
    private val access = AccessAuthority(identities::resolve, storage)
    private var time = 0L
    private val opened = java.util.concurrent.ConcurrentLinkedQueue<Pair<String, Int>>()
    private val results = java.util.concurrent.CopyOnWriteArrayList<Pair<Int, Boolean>>()
    private val requestEnds = mutableListOf<Pair<String, ConsentOutcome>>()
    private var death: android.os.IBinder.DeathRecipient? = null
    private var cleanupFails = false
    private var bindFails = false
    private var stops = 0
    private var showFails = false
    private class Probe : ClientProcess {
        @Volatile var running = true
        @Volatile var verified = true
        var beforeRead: () -> Unit = {}
        override fun liveness(): ProcessLiveness {
            beforeRead()
            return when {
                !verified -> ProcessLiveness.UNVERIFIED
                running -> ProcessLiveness.ALIVE
                else -> ProcessLiveness.EXITED
            }
        }
        override fun close() = Unit
    }
    private class Child : Process() {
        @Volatile var running = true
        override fun getInputStream() = ByteArrayInputStream(byteArrayOf())
        override fun getErrorStream() = ByteArrayInputStream(byteArrayOf())
        override fun getOutputStream() = ByteArrayOutputStream()
        override fun waitFor() = 0
        override fun exitValue() = 0
        override fun destroy() { running = false }
        override fun isAlive() = running
    }
    private val probes = mutableMapOf<Int, Probe>()
    private val unobservable = mutableSetOf<Int>()
    private var processOverride: (() -> ClientProcess)? = null
    private var daemonCleanupFails = false
    private var beforeDaemonStop: () -> Unit = {}
    private var childToken: String? = null
    private var child: Child? = null
    private val services = UserServices("unused", 1, { true }, { command ->
        childToken = command.last()
        Child().also { child = it }
    }, { beforeDaemonStop(); check(!daemonCleanupFails); it.destroy() }, { 333 })
    private val service = ClientService(
        10002, access, identities, deadline, {}, services, { uid }, { pid }, { "shell-context" },
        elapsed = { time }, showRequest = { token, user -> check(!showFails) { "No screen" }; opened.add(token to user) },
        onRequestEnded = { token, outcome -> requestEnds += token to outcome },
        stopClient = { _, _ -> stops++; check(!cleanupFails) },
        observeProcess = { _, pid ->
            if (pid in unobservable) null else processOverride?.invoke() ?: probes.getOrPut(pid, ::Probe)
        },
    )
    @After fun cleanup() { service.shutdown(); deadline.close() }
    private var metadata: Bundle? = null
    private var beforeBindDispatch: () -> Unit = {}
    private var onBind: () -> Unit = {}
    private val callback = object : IShizukuApplication.Stub() {
        override fun bindApplication(data: Bundle) {
            check(!bindFails)
            beforeBindDispatch()
            metadata = data
            onBind()
        }
        override fun dispatchRequestPermissionResult(code: Int, data: Bundle) { results.add(code to data.getBoolean(REQUEST_PERMISSION_REPLY_ALLOWED)) }
        override fun linkToDeath(recipient: android.os.IBinder.DeathRecipient, flags: Int) { death = recipient }
        override fun showPermissionConfirmation(uid: Int, pid: Int, name: String, code: Int) = Unit
    }
    private fun attach(name: String = "client") = service.attachApplication(callback, Bundle().apply { putString(ATTACH_APPLICATION_PACKAGE_NAME, name); putInt(ATTACH_APPLICATION_API_VERSION, 13) })
    @Test fun diagnosticsAndEffectiveAccessCanReadTheSameLiveProcessConcurrently() {
        val processPid = File("/proc/self/stat").readText().substringBefore(' ').toInt()
        val processUid = File("/proc/self/status").useLines { lines ->
            lines.first { it.startsWith("Uid:") }.substringAfter(':').trim().takeWhile(Char::isDigit).toInt()
        }
        processOverride = { requireNotNull(ProcClientProcess.open(processUid, processPid)) }
        attach()
        assertTrue(grant(ConsentChoice.CONNECTION, 60))

        val gate = CyclicBarrier(2)
        val threads = Executors.newFixedThreadPool(2)
        try {
            val diagnostics = threads.submit {
                repeat(32) {
                    gate.await(3, TimeUnit.SECONDS)
                    assertEquals(1, service.diagnosticAttachments().size)
                    assertEquals(DiagnosticConsent.CONNECTION, service.diagnosticConsent(group))
                }
            }
            val permission = threads.submit {
                repeat(32) {
                    gate.await(3, TimeUnit.SECONDS)
                    assertTrue(service.checkSelfPermission())
                }
            }
            diagnostics.get(6, TimeUnit.SECONDS)
            permission.get(6, TimeUnit.SECONDS)
            assertEquals(0, storage.writes)
        } finally { threads.shutdownNow() }
    }

    @Test fun diagnosticsRequiresCompletedAttachmentWithLiveCallback() {
        bindFails = true
        assertThrows(IllegalStateException::class.java) { attach() }
        assertTrue(service.diagnosticAttachments().isEmpty())
        bindFails = false
        attach()
        assertEquals(listOf("client"), service.diagnosticAttachments().map { it.packageName })
        assertFalse(service.checkSelfPermission())
        requireNotNull(death).binderDied()
        assertTrue(service.diagnosticAttachments().isEmpty())
    }

    @Test fun refusedGroupIsListedAndItsResetNeverGrantsAccess() {
        attach()
        access.decide(uid, false)
        val client = uid
        uid = 10002
        val listed = service.accessList()
        assertArrayEquals(intArrayOf(client), listed.getIntArray("refused"))
        assertArrayEquals(intArrayOf(client), listed.getIntArray("uids"))
        assertEquals(arrayListOf("client"), listed.getStringArrayList(client.toString()))
        assertTrue(service.idle())
        assertTrue(service.resetRefusal(client))
        assertFalse(service.resetRefusal(client))
        assertTrue(storage.decisions.isEmpty())
        assertEquals(0, service.accessList().getIntArray("refused")?.size)
        uid = client
        assertFalse(service.checkSelfPermission())
        assertFalse(service.shouldShowRequestPermissionRationale())
        assertThrows(SecurityException::class.java) { service.resetRefusal(client) }
        assertThrows(SecurityException::class.java) { service.idle() }
        uid = 10002
        access.decide(client, true)
        assertFalse(service.resetRefusal(client))
        assertTrue(access.allowed(client))
    }
    @Test fun authorizationsReloadedAsEmptyGrantNothingUntilTheUserDecidesAgain() {
        attach()
        access.decide(uid, true)
        assertEquals(13, service.getVersion())
        storage.decisions = emptyList()
        access.reload()
        assertFalse(service.checkSelfPermission())
        assertThrows(SecurityException::class.java) { service.getVersion() }
        service.requestPermission(61)
        val token = opened.single().first
        assertFalse(service.checkSelfPermission())
        uid = 10002
        service.confirm(token, true)
        uid = 110001
        assertTrue(service.checkSelfPermission())
    }
    @Test fun changedIdentityIsNeitherListedAsRefusedNorReset() {
        access.decide(uid, false)
        val client = uid
        group = AccessGroup(uid, mapOf("client" to "other-signer"))
        identities.invalidate()
        uid = 10002
        assertEquals(0, service.accessList().getIntArray("refused")?.size)
        assertFalse(service.resetRefusal(client))
    }

    @Test fun openingAccessRecoveryDoesNotPurgeUnrelatedStaleGrants() {
        access.decide(uid, true)
        val stored = storage.decisions
        group = group.copy(members = mapOf("client" to "other-signer"))
        identities.invalidate()
        uid = 10002
        assertArrayEquals(intArrayOf(), service.accessList(readOnly = true).getIntArray("uids"))
        assertEquals(stored, storage.decisions)
    }

    @Test fun openingAccessRecoveryKeepsValidRefusalsWhenAnUnrelatedGrantIsOrphaned() {
        val absent = AccessGroup(110004, mapOf("uninstalled" to "signer"))
        missingUid = absent.uid
        val stored = listOf(AccessDecision(absent, true), AccessDecision(group, false))
        storage.decisions = stored
        storageFails = true
        uid = 10002
        val recovered = service.accessList(readOnly = true)
        assertArrayEquals(intArrayOf(group.uid), recovered.getIntArray("uids"))
        assertArrayEquals(intArrayOf(group.uid), recovered.getIntArray("refused"))
        assertEquals(stored, storage.decisions)
    }
    @Test fun attachmentRejectsSpoofAndPrivilegesRequireConsent() {
        assertThrows(SecurityException::class.java) { service.getVersion() }
        assertThrows(IllegalArgumentException::class.java) { attach("spoof") }
        attach()
        assertEquals(13, metadata?.getInt(BIND_APPLICATION_SERVER_VERSION))
        assertEquals(6, metadata?.getInt(BIND_APPLICATION_SERVER_PATCH_VERSION))
        assertFalse(service.checkSelfPermission())
        assertThrows(SecurityException::class.java) { service.getVersion() }
        access.decide(uid, true)
        assertEquals(13, service.getVersion())
        assertEquals("shell-context", service.getSELinuxContext())
        group = group.copy(members = mapOf("replacement" to "other-signer"))
        assertFalse(service.checkSelfPermission())
        assertThrows(SecurityException::class.java) { service.getVersion() }
        deadline.close()
    }
    @Test fun clientsCannotAdministerEvenWithGrantedBinder() {
        attach(); access.decide(uid, true)
        assertFalse(service.isHidden(uid))
        uid = 10002
        service.dispatchPackageChanged(Intent())
        val api: IShizukuService = service
        api.dispatchPackageChanged(null)
        assertEquals(1, storage.read().size)
        assertTrue(storage.read().single().allowed)
        deadline.close()
    }
    @Test fun wireIdsRemainSparseAndDoNotCollideWithForwarding() {
        val expected = mapOf("getVersion" to 3, "getUid" to 4, "newProcess" to 8, "attachApplication" to 18, "exit" to 101, "updateFlagsForUid" to 107)
        expected.forEach { (method, code) ->
            val field = IShizukuService.Stub::class.java.getDeclaredField("TRANSACTION_$method").apply { isAccessible = true }
            assertEquals(code, field.getInt(null))
        }
        assertEquals(1, BINDER_TRANSACTION_transact)
        deadline.close()
    }
    @Test fun zeroMaskAndClearingDenialDoNotRevokeAnExistingGrant() {
        attach(); access.decide(uid, true)
        val clientUid = uid
        uid = 10002
        service.updateFlagsForUid(clientUid, 0, 0)
        assertTrue(access.allowed(clientUid))
        service.updateFlagsForUid(clientUid, 4, 0)
        assertTrue(access.allowed(clientUid))
        deadline.close()
    }
    @Test fun upstreamNullConnectionAndPropertyDefaultAreAccepted() {
        attach(); access.decide(uid, true)
        val api: IShizukuService = service
        val options = Bundle().apply {
            putParcelable(USER_SERVICE_ARG_COMPONENT, android.content.ComponentName("client", "client.Service"))
            putBoolean(USER_SERVICE_ARG_REMOVE, true)
        }
        assertEquals(1, api.removeUserService(null, options))
        assertEquals("", api.getSystemProperty("tsuyu.test.missing", null))
        deadline.close()
    }
    @Test fun explicitConsentReturnsMatchingCodeAndReplayCannotChangeIt() {
        attach(); service.requestPermission(73)
        val token = opened.single().first
        assertEquals(1, opened.single().second)
        uid = 10002
        assertEquals(110001, service.request(token).getInt("uid"))
        service.confirm(token, true)
        service.confirm(token, false)
        assertEquals(listOf(73 to true), results.toList())
        uid = 110001
        assertTrue(service.checkSelfPermission())
    }
    @Test fun lateConfirmationReturnsDenialWithTheOriginalCodeWithoutRecordingARefusal() {
        attach(); service.requestPermission(17)
        val token = opened.single().first
        time = 120001
        uid = 10002
        service.confirm(token, true)
        assertEquals(listOf(17 to false), results.toList())
        assertEquals(0, service.accessList().getIntArray("refused")?.size)
        uid = 110001
        assertFalse(service.checkSelfPermission())
        assertFalse(service.shouldShowRequestPermissionRationale())
        service.requestPermission(18)
        assertEquals(2, opened.size)
    }
    @Test fun unopenableConsentScreenDeniesWithoutRecordingARefusal() {
        attach()
        showFails = true
        assertThrows(IllegalStateException::class.java) { service.requestPermission(41) }
        assertEquals(listOf(41 to false), results.toList())
        assertFalse(service.shouldShowRequestPermissionRationale())
        showFails = false
        service.requestPermission(42)
        assertEquals(1, opened.size)
    }
    @Test fun explicitRefusalIsAnsweredWithoutAnotherPromptUntilReset() {
        attach(); service.requestPermission(31)
        uid = 10002
        service.confirm(opened.single().first, false)
        uid = 110001
        assertTrue(service.shouldShowRequestPermissionRationale())
        service.requestPermission(32)
        assertEquals(1, opened.size)
        assertEquals(listOf(31 to false, 32 to false), results.toList())
        uid = 10002
        assertTrue(service.resetRefusal(110001))
        uid = 110001
        service.requestPermission(33)
        assertEquals(2, opened.size)
    }
    @Test fun clientDeathCannotAuthorizePendingConsent() {
        attach(); service.requestPermission(19)
        val token = opened.single().first
        requireNotNull(death).binderDied()
        uid = 10002
        service.confirm(token, true)
        assertTrue(storage.read().isEmpty())
        assertTrue(results.isEmpty())
    }
    @Test fun pendingRequestsAreFinite() {
        attach(); service.requestPermission(1); service.requestPermission(2)
        assertThrows(IllegalStateException::class.java) { service.requestPermission(3) }
        assertEquals(2, opened.size)
        assertFalse(service.checkSelfPermission())
    }
    @Test fun askingAgainShowsThePendingRequestAndAnswersItOnce() {
        attach(); service.requestPermission(1); service.requestPermission(2)
        val first = opened.first()
        service.requestPermission(1)
        assertEquals(first, opened.last())
        assertEquals(3, opened.size)
        assertTrue(results.isEmpty())
        uid = 10002
        service.confirm(first.first, true)
        assertEquals(1, results.count { it == 1 to true })
    }
    @Test fun aSecondAppOfAGroupAttachesEvenWhenAndroidDoesNotAnnounceItsInstallation() {
        assertTrue(identities.packageObservation(0, {}) { _, _, _ -> }.invoke())
        attach(); assertNotNull(service.diagnosticAttachments().singleOrNull()); access.decide(uid, true)
        assertTrue(service.checkSelfPermission())
        group = group.copy(members = mapOf("client" to "signer", "second" to "signer"))
        pid = 124
        attach("second")
        assertFalse(service.checkSelfPermission())
        service.requestPermission(5)
        uid = 10002
        val request = service.request(opened.single().first)
        assertEquals(listOf("second", "client"), request.getStringArrayList("packages"))
    }
    @Test fun aRunningAppAsksForTheWholeGroupOnceAnotherAppJoinedIt() {
        assertTrue(identities.packageObservation(0, {}) { _, _, _ -> }.invoke())
        attach(); access.decide(uid, true)
        group = group.copy(members = mapOf("client" to "signer", "second" to "signer"))
        service.requestPermission(5)
        assertFalse(service.checkSelfPermission())
        uid = 10002
        val token = opened.single().first
        assertEquals(listOf("client", "second"), service.request(token).getStringArrayList("packages"))
        service.confirm(token, true)
        uid = 110001
        assertTrue(service.checkSelfPermission())
        assertEquals(listOf(5 to true), results.toList())
    }
    @Test fun anAppReplacedByAnotherSignerCannotAskWithItsOldConnection() {
        attach()
        group = group.copy(members = mapOf("client" to "changed-signer"))
        assertThrows(IllegalStateException::class.java) { service.requestPermission(5) }
        assertTrue(opened.isEmpty())
    }
    @Test fun signerChangeBetweenRequestAndConfirmationNeverPublishesSuccess() {
        attach(); service.requestPermission(23)
        val token = opened.single().first
        group = group.copy(members = mapOf("client" to "changed-signer"))
        uid = 10002
        service.confirm(token, true)
        assertEquals(listOf(23 to false), results.toList())
        assertTrue(storage.read().isEmpty())
    }
    @Test fun groupConsentCompletesEveryMatchingPendingCodeAndAlreadyGrantedRequests() {
        group = group.copy(members = mapOf("client" to "signer", "second" to "signer"))
        attach(); service.requestPermission(47)
        val secondResults = java.util.concurrent.CopyOnWriteArrayList<Pair<Int, Boolean>>()
        val second = object : IShizukuApplication.Stub() {
            override fun bindApplication(data: Bundle) = Unit
            override fun dispatchRequestPermissionResult(code: Int, data: Bundle) { secondResults.add(code to data.getBoolean(REQUEST_PERMISSION_REPLY_ALLOWED)) }
            override fun showPermissionConfirmation(uid: Int, pid: Int, name: String, code: Int) = Unit
        }
        pid = 124
        service.attachApplication(second, Bundle().apply { putString(ATTACH_APPLICATION_PACKAGE_NAME, "second"); putInt(ATTACH_APPLICATION_API_VERSION, 13) })
        service.requestPermission(48)
        uid = 10002
        service.confirm(opened.first().first, true)
        assertEquals(listOf(47 to true), results.toList())
        assertEquals(listOf(48 to true), secondResults.toList())
        uid = 110001
        assertEquals(13, service.getVersion())
        service.requestPermission(49)
        assertEquals(listOf(48 to true, 49 to true), secondResults.toList())
        assertEquals(2, opened.size)
        pid = 123
        assertEquals(13, service.getVersion())
    }
    @Test fun onewayWithUnavailablePidStillRequiresAnAttachedConsentingUid() {
        attach(); access.decide(uid, true); pid = 0
        var calls = 0
        val target = object : android.os.Binder() {
            override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
                assertEquals(27, code)
                assertEquals(android.os.IBinder.FLAG_ONEWAY, flags)
                calls++
                return true
            }
        }
        fun forward() {
            val data = android.os.Parcel.obtain()
            try {
                data.writeInterfaceToken(BINDER_DESCRIPTOR)
                data.writeStrongBinder(target); data.writeInt(27); data.writeInt(android.os.IBinder.FLAG_ONEWAY)
                assertTrue(service.transact(1, data, null, android.os.IBinder.FLAG_ONEWAY))
            } finally { data.recycle() }
        }
        forward()
        assertEquals(1, calls)
        access.decide(uid, false)
        forward()
        assertEquals(1, calls)
        uid = 110002
        forward()
        assertEquals(1, calls)
    }
    @Test fun legacyClientTransactionsForwardOnlyBinderCallFlags() {
        service.attachApplication(callback, Bundle().apply { putString(ATTACH_APPLICATION_PACKAGE_NAME, "client"); putInt(ATTACH_APPLICATION_API_VERSION, 12) })
        access.decide(uid, true)
        val seen = mutableListOf<Int>()
        val target = object : android.os.Binder() {
            override fun onTransact(code: Int, data: android.os.Parcel, reply: android.os.Parcel?, flags: Int): Boolean {
                seen.add(flags)
                return true
            }
        }
        listOf(0x10, 0x11, 0x30).forEach { incoming ->
            val data = android.os.Parcel.obtain()
            try {
                data.writeInterfaceToken(BINDER_DESCRIPTOR)
                data.writeStrongBinder(target); data.writeInt(5)
                assertTrue(service.transact(1, data, null, incoming))
            } finally { data.recycle() }
        }
        assertEquals(listOf(0, android.os.IBinder.FLAG_ONEWAY, 0x20), seen)
    }
    @Test fun revocationClearsTheDecisionSoAnUnchangedClientCanRequestAgain() {
        attach(); access.decide(uid, true)
        val clientUid = uid
        uid = 10002
        service.revoke(clientUid)
        assertTrue(storage.read().isEmpty())
        uid = clientUid
        assertFalse(service.checkSelfPermission())
        assertFalse(service.shouldShowRequestPermissionRationale())
        service.requestPermission(91)
        assertEquals(1, opened.size)
        uid = 10002
        service.confirm(opened.single().first, true)
        uid = clientUid
        assertTrue(service.checkSelfPermission())
        assertEquals(listOf(91 to true), results.toList())
    }
    @Test fun failedRevocationRemainsVisibleAndRetryableWithoutRestoringConsent() {
        attach()
        access.decide(uid, true)
        val clientUid = uid
        uid = 10002
        cleanupFails = true
        assertThrows(IllegalStateException::class.java) { service.revoke(clientUid) }
        assertFalse(access.allowed(clientUid))
        assertArrayEquals(intArrayOf(clientUid), service.accessList().getIntArray("uids"))
        assertArrayEquals(intArrayOf(clientUid), service.accessList().getIntArray("cleanupPending"))
        uid = clientUid
        assertThrows(IllegalStateException::class.java) { service.requestPermission(92) }
        uid = 10002
        cleanupFails = false
        service.revoke(clientUid)
        assertEquals(2, stops)
        assertTrue(service.accessList().getIntArray("uids")!!.isEmpty())
        assertTrue(storage.read().isEmpty())
    }

    @Test fun diagnosticsShowsPendingCleanupForTheUidAfterGroupMembershipChanges() {
        group = group.copy(members = group.members + ("shared" to "signer"))
        attach()
        access.decide(uid, true)
        val clientUid = uid
        uid = 10002
        cleanupFails = true
        assertThrows(IllegalStateException::class.java) { service.revoke(clientUid) }
        group = group.copy(members = mapOf("client" to "signer"))
        assertEquals(DiagnosticConsent.REVOCATION_PENDING, service.diagnosticConsent(group))
        uid = clientUid
        assertFalse(service.checkSelfPermission())
    }
    @Test fun failedConsentRemovalStillDeniesCallsAndRunsEveryCleanupStep() {
        attach()
        access.decide(uid, true)
        val clientUid = uid
        uid = 10002
        storageFails = true
        assertThrows(IllegalStateException::class.java) { service.revoke(clientUid) }
        assertEquals(1, stops)
        uid = clientUid
        assertFalse(service.checkSelfPermission())
        assertThrows(SecurityException::class.java) { service.getVersion() }
        uid = 10002
        assertArrayEquals(intArrayOf(clientUid), service.accessList().getIntArray("cleanupPending"))
        storageFails = false
        service.revoke(clientUid)
        assertTrue(storage.read().isEmpty())
        assertEquals(2, stops)
    }

    @Test fun connectionGrantEndsWhenTheLastVerifiedProcessDiesEvenWithLiveCallbacks() {
        val first = Probe()
        val second = Probe()
        probes[123] = first
        probes[124] = second
        group = group.copy(members = mapOf("client" to "signer", "second" to "signer"))
        attach()
        assertTrue(grant(ConsentChoice.CONNECTION, 60))
        assertEquals(listOf(60 to true), results)
        launchDaemon()
        pid = 124
        attach("second")
        val lastDeath = requireNotNull(death)
        first.running = false
        service.processDied(uid, 123)
        assertEquals(DiagnosticConsent.CONNECTION, service.diagnosticConsent(group))
        assertTrue(service.checkSelfPermission())
        assertTrue(requireNotNull(child).isAlive)
        assertTrue(callback.isBinderAlive)
        second.running = false
        assertEquals(DiagnosticConsent.UNDECIDED, service.diagnosticConsent(group))
        probes[124] = Probe()
        attach("second")
        lastDeath.binderDied()
        service.processDied(uid, 124)
        assertFalse(metadata!!.getBoolean(BIND_APPLICATION_PERMISSION_GRANTED))
        assertFalse(service.checkSelfPermission())
        assertFalse(service.shouldShowRequestPermissionRationale())
        assertFalse(requireNotNull(child).isAlive)
        assertThrows(SecurityException::class.java) { service.addUserService(connection(), daemonOptions()) }
        assertEquals(0, stops)
        assertTrue(storage.decisions.isEmpty())
        service.requestPermission(61)
        assertEquals(2, opened.size)
    }

    @Test fun reattachmentWithNoGapPreservesTheGrantAndIgnoresAnOldDeath() {
        probes[pid] = Probe()
        attach()
        assertTrue(grant(ConsentChoice.CONNECTION, 62))
        val oldDeath = requireNotNull(death)
        attach()
        oldDeath.binderDied()
        service.processDied(uid, pid)
        assertFalse(metadata!!.getBoolean(BIND_APPLICATION_PERMISSION_GRANTED))
        assertTrue(service.checkSelfPermission())
        requireNotNull(death).binderDied()
        attach()
        assertFalse(service.checkSelfPermission())
    }

    @Test fun untilStopSurvivesDisconnectButIsNeverPersistedByReadingOrWritingEffectiveFlags() {
        attach()
        assertTrue(grant(ConsentChoice.UNTIL_STOP, 63))
        launchDaemon()
        requireNotNull(death).binderDied()
        assertTrue(requireNotNull(child).isAlive)
        val clientUid = uid
        uid = 10002
        assertEquals(2, service.getFlagsForUid(clientUid, 6))
        service.updateFlagsForUid(clientUid, 6, 2)
        assertEquals(ConsentChoice.UNTIL_STOP.wire, service.accessList().getInt("choice-$clientUid"))
        assertEquals(DiagnosticConsent.UNTIL_STOP, service.diagnosticConsent(group))
        assertEquals(ConsentChoice.UNTIL_STOP.wire, service.accessList(readOnly = true).getInt("choice-$clientUid"))
        assertEquals(0, storage.writes)
        assertTrue(storage.decisions.isEmpty())
        uid = clientUid
        attach()
        assertTrue(metadata!!.getBoolean(BIND_APPLICATION_PERMISSION_GRANTED))
        val restarted = ClientService(
            10002, AccessAuthority(identities::resolve, storage), identities, deadline, {}, UserServices("unused", 1),
            { uid }, { pid }, { "shell-context" }, observeProcess = { _, _ -> null },
        )
        try {
            restarted.attachApplication(callback, Bundle().apply { putString(ATTACH_APPLICATION_PACKAGE_NAME, "client") })
            assertFalse(restarted.checkSelfPermission())
        } finally { restarted.shutdown() }
    }

    @Test fun unavailableConnectionObservationCannotGrantOrRecordARefusal() {
        unobservable += pid
        attach()
        assertFalse(grant(ConsentChoice.CONNECTION, 64))
        assertEquals(listOf(64 to false), results)
        assertTrue(storage.decisions.isEmpty())
        assertFalse(service.checkSelfPermission())
        assertFalse(service.shouldShowRequestPermissionRationale())
        service.requestPermission(65)
        assertEquals(2, opened.size)
    }

    @Test fun automaticCleanupFailureStaysDeniedAndRetryNeverForceStopsTheClient() {
        val probe = Probe()
        probes[pid] = probe
        attach()
        assertTrue(grant(ConsentChoice.CONNECTION, 66))
        launchDaemon()
        daemonCleanupFails = true
        probe.running = false
        service.processDied(uid, pid)
        probes[pid] = Probe()
        attach()
        assertFalse(service.checkSelfPermission())
        assertThrows(IllegalStateException::class.java) { service.requestPermission(67) }
        val clientUid = uid
        uid = 10002
        assertArrayEquals(intArrayOf(clientUid), service.accessList().getIntArray("cleanupPending"))
        daemonCleanupFails = false
        service.revoke(clientUid)
        assertTrue(service.accessList().getIntArray("uids")!!.isEmpty())
        assertFalse(requireNotNull(child).isAlive)
        assertEquals(0, stops)
        uid = clientUid
        service.requestPermission(68)
        assertEquals(2, opened.size)
    }

    @Test fun temporaryConsentCannotFollowAnIdentityChangeOrBeRestoredByRestoringTheOldGroup() {
        attach()
        assertTrue(grant(ConsentChoice.UNTIL_STOP, 69))
        launchDaemon()
        val original = group
        group = group.copy(members = mapOf("client" to "new-signer"))
        service.identitiesChanged()
        assertFalse(service.checkSelfPermission())
        assertFalse(requireNotNull(child).isAlive)
        group = original
        attach()
        assertFalse(service.checkSelfPermission())
        assertEquals(0, stops)
    }

    @Test fun aServiceLaunchedBeforeItsAppChangedIdentityIsNotAttached() {
        attach()
        assertTrue(grant(ConsentChoice.PERMANENT, 95))
        service.addUserService(connection(), daemonOptions())
        group = group.copy(members = mapOf("client" to "new-signer"))
        assertEquals("Permission denied", assertThrows(SecurityException::class.java) { attachDaemon() }.message)
    }

    @Test fun dismissalDeniesOnlyItsOwnCodeAndDoesNotSaveARefusal() {
        attach()
        service.requestPermission(70)
        service.requestPermission(71)
        val clientUid = uid
        uid = 10002
        assertEquals(ConsentOutcome.ACCEPTED, service.chooseAccess(opened.first().first, ConsentChoice.DISMISS))
        assertEquals(listOf(70 to false), results)
        assertEquals(ConsentOutcome.ACCEPTED, service.chooseAccess(opened.last().first, ConsentChoice.PERMANENT))
        uid = clientUid
        assertEquals(listOf(70 to false, 71 to true), results)
        assertTrue(service.checkSelfPermission())
    }

    @Test fun aLiveCallbackCannotAuthorizeAnUnverifiableRequestOwnerForAnyDuration() {
        unobservable += pid
        attach()
        val clientUid = uid
        listOf(ConsentChoice.UNTIL_STOP, ConsentChoice.PERMANENT, ConsentChoice.REFUSE).forEachIndexed { index, choice ->
            service.requestPermission(index)
            assertTrue(callback.isBinderAlive)
            service.processDied(uid, pid)
            uid = 10002
            assertEquals(ConsentOutcome.OWNER_UNVERIFIED, service.chooseAccess(opened.last().first, choice))
            uid = clientUid
            assertFalse(service.checkSelfPermission())
        }
        assertEquals(listOf(0 to false, 1 to false, 2 to false), results)
        assertEquals(0, storage.writes)
    }

    @Test fun completedOverlapKeepsTheGrantAvailableThroughTheServer() {
        val first = Probe()
        probes[pid] = first
        attach()
        assertTrue(grant(ConsentChoice.CONNECTION, 72))
        launchDaemon()
        pid++
        attach()
        first.running = false
        assertFalse(metadata!!.getBoolean(BIND_APPLICATION_PERMISSION_GRANTED))
        assertTrue(service.checkSelfPermission())
        assertTrue(requireNotNull(child).isAlive)
    }

    @Test fun theLastConnectionDyingDuringBinderDispatchCannotTransferItsGrant() {
        val first = Probe()
        probes[pid] = first
        attach()
        assertTrue(grant(ConsentChoice.CONNECTION, 86))
        launchDaemon()
        pid++
        beforeBindDispatch = { first.running = false }
        attach()
        assertFalse(metadata!!.getBoolean(BIND_APPLICATION_PERMISSION_GRANTED))
        assertFalse(service.checkSelfPermission())
        assertThrows(SecurityException::class.java) { service.getVersion() }
        assertFalse(requireNotNull(child).isAlive)
        service.requestPermission(87)
        assertEquals(2, opened.size)
    }

    @Test fun losingVerificationWhileChoosingDeniesTheReachableCallbackWithoutSavingConsent() {
        attach()
        service.requestPermission(88)
        val probe = probes.getValue(pid)
        val token = opened.last().first
        val clientUid = uid
        uid = 10002
        assertEquals(clientUid, service.request(token).getInt("uid"))
        probe.verified = false
        assertTrue(callback.isBinderAlive)
        assertEquals(ConsentOutcome.OWNER_UNVERIFIED, service.chooseAccess(token, ConsentChoice.CONNECTION))
        assertEquals(listOf(88 to false), results)
        assertEquals(ConsentOutcome.OWNER_UNVERIFIED, service.chooseAccess(token, ConsentChoice.PERMANENT))
        assertEquals(listOf(88 to false), results)
        assertEquals(0, storage.writes)
    }

    @Test fun observingVerificationLossBeforeConfirmationDeniesAndClosesTheMatchingRequest() {
        attach()
        service.requestPermission(89)
        val token = opened.last().first
        probes.getValue(pid).verified = false
        service.processDied(uid, pid)
        assertEquals(listOf(token to ConsentOutcome.OWNER_UNVERIFIED), requestEnds)
        assertEquals(listOf(89 to false), results)
        uid = 10002
        assertEquals(ConsentOutcome.OWNER_UNVERIFIED.wire, service.request(token).getInt("outcome"))
        assertEquals(ConsentOutcome.OWNER_UNVERIFIED, service.chooseAccess(token, ConsentChoice.PERMANENT))
        assertEquals(listOf(89 to false), results)
        time = 120001
        assertEquals(ConsentOutcome.EXPIRED, service.chooseAccess(token, ConsentChoice.PERMANENT))
        assertEquals(0, storage.writes)
    }

    @Test fun replacingAnUnverifiableRequestOwnerNotifiesItsReachableCallbackOnlyOnce() {
        attach()
        service.requestPermission(90)
        val token = opened.last().first
        probes.getValue(pid).verified = false
        probes[pid] = Probe()
        attach()
        assertEquals(listOf(token to ConsentOutcome.OWNER_UNVERIFIED), requestEnds)
        assertEquals(listOf(90 to false), results)
        uid = 10002
        assertEquals(ConsentOutcome.OWNER_UNVERIFIED.wire, service.request(token).getInt("outcome"))
        assertEquals(ConsentOutcome.OWNER_UNVERIFIED, service.chooseAccess(token, ConsentChoice.CONNECTION))
        assertEquals(listOf(90 to false), results)
        assertEquals(0, storage.writes)
    }

    @Test fun anUnobservedSiblingReceivesTheEffectiveUntilStopGrant() {
        grantToUnobservedSibling(ConsentChoice.UNTIL_STOP)
    }

    @Test fun anUnobservedSiblingReceivesTheEffectivePermanentGrant() {
        grantToUnobservedSibling(ConsentChoice.PERMANENT)
    }

    @Test fun aSiblingLosingVerificationGetsDenialAndTheMatchingRecoveryReason() {
        attach()
        service.requestPermission(93)
        val ownerToken = opened.last().first
        pid++
        attach()
        service.requestPermission(94)
        val siblingToken = opened.last().first
        probes.getValue(pid).verified = false
        uid = 10002
        assertEquals(ConsentOutcome.ACCEPTED, service.chooseAccess(ownerToken, ConsentChoice.UNTIL_STOP))
        assertEquals(listOf(93 to true, 94 to false), results)
        assertEquals(listOf(siblingToken to ConsentOutcome.OWNER_UNVERIFIED), requestEnds)
        assertEquals(ConsentOutcome.OWNER_UNVERIFIED.wire, service.request(siblingToken).getInt("outcome"))
    }

    private fun grantToUnobservedSibling(choice: ConsentChoice) {
        attach()
        service.requestPermission(91)
        val ownerToken = opened.last().first
        pid++
        unobservable += pid
        attach()
        service.requestPermission(92)
        val clientUid = uid
        uid = 10002
        assertEquals(ConsentOutcome.ACCEPTED, service.chooseAccess(ownerToken, choice))
        assertEquals(listOf(91 to true, 92 to true), results)
        uid = clientUid
        assertTrue(service.checkSelfPermission())
    }

    @Test fun anAttachmentCannotBridgeTheLastConnectionDyingBeforeItsCallback() {
        val previous = attachAfterGap(ConsentChoice.CONNECTION)
        assertFalse(previous.isAlive)
        assertFalse(metadata!!.getBoolean(BIND_APPLICATION_PERMISSION_GRANTED))
        assertFalse(service.checkSelfPermission())
        assertThrows(SecurityException::class.java) { service.getVersion() }
        assertFalse(service.shouldShowRequestPermissionRationale())
        service.requestPermission(80)
        assertEquals(2, opened.size)
    }

    @Test fun anUntilStopGrantAndDaemonSurviveAGapBeforeTheNextCallback() {
        assertTrue(attachAfterGap(ConsentChoice.UNTIL_STOP).isAlive)
        assertTrue(metadata!!.getBoolean(BIND_APPLICATION_PERMISSION_GRANTED))
        assertTrue(service.checkSelfPermission())
    }

    @Test fun aPermanentGrantAndDaemonSurviveAGapBeforeTheNextCallback() {
        assertTrue(attachAfterGap(ConsentChoice.PERMANENT).isAlive)
        assertTrue(metadata!!.getBoolean(BIND_APPLICATION_PERMISSION_GRANTED))
        assertTrue(service.checkSelfPermission())
        assertTrue(storage.decisions.single().allowed)
    }

    private fun attachAfterGap(choice: ConsentChoice): Child {
        val first = Probe()
        probes[pid] = first
        attach()
        assertTrue(grant(choice, 79))
        launchDaemon()
        pid++
        var reads = 0
        probes[pid] = Probe().apply {
            beforeRead = { if (++reads == 2) first.running = false }
        }
        attach()
        assertFalse(first.running)
        return requireNotNull(child)
    }

    @Test fun verificationLossDeniesAndCleansUpButOnlyNormalExitIsQuiet() {
        attach()
        assertTrue(grant(ConsentChoice.CONNECTION, 81))
        launchDaemon()
        probes.getValue(pid).verified = false
        assertFalse(service.checkSelfPermission())
        assertThrows(SecurityException::class.java) { service.getVersion() }
        assertFalse(requireNotNull(child).isAlive)
        val clientUid = uid
        uid = 10002
        val accessAfterLoss = service.accessList()
        assertTrue(accessAfterLoss.getIntArray("uids")!!.isEmpty())
        assertEquals(arrayListOf("client"), accessAfterLoss.getStringArrayList("unverifiedConnections"))
        uid = clientUid
        probes[pid] = Probe()
        attach()
        assertFalse(service.checkSelfPermission())
        assertFalse(service.shouldShowRequestPermissionRationale())
        assertTrue(grant(ConsentChoice.CONNECTION, 82))
        assertEquals(listOf(81 to true, 82 to true), results)
        launchDaemon()
        probes.getValue(pid).running = false
        service.processDied(uid, pid)
        assertFalse(requireNotNull(child).isAlive)
        uid = 10002
        val accessAfterExit = service.accessList()
        assertTrue(accessAfterExit.getIntArray("uids")!!.isEmpty())
        assertTrue(accessAfterExit.getStringArrayList("unverifiedConnections")!!.isEmpty())
        assertEquals(0, stops)
        assertEquals(0, storage.writes)
    }

    @Test fun failedUnverifiableReplacementLeavesThePreviousLiveAttachmentAndDaemonIntact() {
        attach()
        assertTrue(grant(ConsentChoice.CONNECTION, 78))
        launchDaemon()
        unobservable += pid
        onBind = { error("Callback failed") }
        assertThrows(IllegalStateException::class.java) { attach() }
        assertTrue(service.checkSelfPermission())
        assertTrue(requireNotNull(child).isAlive)
    }

    @Test fun aSuccessfulUnverifiableReplacementReportsLossOfTheLastVerifiedConnection() {
        attach()
        assertTrue(grant(ConsentChoice.CONNECTION, 83))
        launchDaemon()
        unobservable += pid
        attach()
        assertFalse(metadata!!.getBoolean(BIND_APPLICATION_PERMISSION_GRANTED))
        assertFalse(service.checkSelfPermission())
        assertFalse(requireNotNull(child).isAlive)
        val clientUid = uid
        uid = 10002
        assertEquals(arrayListOf("client"), service.accessList().getStringArrayList("unverifiedConnections"))
        uid = clientUid
        unobservable -= pid
        attach()
        assertFalse(service.checkSelfPermission())
        assertTrue(grant(ConsentChoice.CONNECTION, 84))
        assertEquals(listOf(83 to true, 84 to true), results)
    }

    @Test fun losingAnOverlappingConnectionDuringAnUnverifiableReplacementReportsVerificationLoss() {
        attach()
        assertTrue(grant(ConsentChoice.CONNECTION, 85))
        launchDaemon()
        val firstPid = pid
        val second = Probe()
        pid++
        probes[pid] = second
        attach()
        pid = firstPid
        unobservable += pid
        onBind = { second.running = false }
        attach()
        assertFalse(metadata!!.getBoolean(BIND_APPLICATION_PERMISSION_GRANTED))
        assertFalse(service.checkSelfPermission())
        assertFalse(requireNotNull(child).isAlive)
        val clientUid = uid
        uid = 10002
        assertEquals(arrayListOf("client"), service.accessList().getStringArrayList("unverifiedConnections"))
        assertEquals(0, stops)
        assertEquals(0, service.getFlagsForUid(clientUid, 6))
    }

    @Test fun aTimelyPermanentCommitReportsSuccessEvenWhenTheStorageWriteCrossesTheDeadline() {
        attach()
        beforeWrite = { time = 120001 }
        assertTrue(grant(ConsentChoice.PERMANENT, 73))
        assertEquals(DiagnosticConsent.ALLOWED, service.diagnosticConsent(group))
        assertEquals(listOf(73 to true), results)
        assertTrue(storage.decisions.single().allowed)
        assertTrue(service.checkSelfPermission())
    }

    @Test fun aStaleListActionCannotTurnAutomaticExpiryIntoExplicitRevocationOrRemoveANewGrant() {
        val first = Probe()
        probes[pid] = first
        attach()
        assertTrue(grant(ConsentChoice.CONNECTION, 74))
        val clientUid = uid
        uid = 10002
        val staleToken = requireNotNull(service.accessList().getString("action-$clientUid"))
        first.running = false
        assertFalse(service.applyAccessAction(clientUid, staleToken, false))
        assertEquals(0, stops)
        uid = clientUid
        probes[pid] = Probe()
        attach()
        assertTrue(grant(ConsentChoice.UNTIL_STOP, 75))
        uid = 10002
        val currentToken = requireNotNull(service.accessList().getString("action-$clientUid"))
        assertNotEquals(staleToken, currentToken)
        assertFalse(service.applyAccessAction(clientUid, staleToken, false))
        assertEquals(0, stops)
        assertEquals(2, service.getFlagsForUid(clientUid, 6))
        storageFails = true
        assertTrue(service.applyAccessAction(clientUid, currentToken, false))
        assertFalse(service.applyAccessAction(clientUid, currentToken, false))
        assertEquals(0, storage.writes)
        assertEquals(1, stops)
    }

    @Test fun aReplacementCannotInheritAccessFromCleanupInFlightOrBeRevokedByTheOldDeath() {
        val first = Probe()
        probes[pid] = first
        attach()
        val oldDeath = requireNotNull(death)
        assertTrue(grant(ConsentChoice.CONNECTION, 76))
        launchDaemon()
        val oldDaemon = requireNotNull(child)
        val cleaning = CountDownLatch(1)
        val releaseCleanup = CountDownLatch(1)
        val reattaching = CountDownLatch(1)
        beforeDaemonStop = {
            cleaning.countDown()
            check(releaseCleanup.await(3, TimeUnit.SECONDS))
        }
        val executor = Executors.newFixedThreadPool(2)
        try {
            first.running = false
            val expiry = executor.submit { service.processDied(uid, pid) }
            assertTrue(cleaning.await(3, TimeUnit.SECONDS))
            probes[pid] = Probe()
            val replacement = executor.submit { reattaching.countDown(); attach() }
            assertTrue(reattaching.await(3, TimeUnit.SECONDS))
            releaseCleanup.countDown()
            expiry.get(3, TimeUnit.SECONDS)
            replacement.get(3, TimeUnit.SECONDS)
            assertFalse(oldDaemon.isAlive)
            assertFalse(metadata!!.getBoolean(BIND_APPLICATION_PERMISSION_GRANTED))
            assertTrue(grant(ConsentChoice.CONNECTION, 77))
            launchDaemon()
            oldDeath.binderDied()
            assertTrue(service.checkSelfPermission())
            assertTrue(requireNotNull(child).isAlive)
        } finally {
            releaseCleanup.countDown()
            executor.shutdownNow()
        }
    }

    private fun grant(choice: ConsentChoice, code: Int): Boolean {
        service.requestPermission(code)
        val clientUid = uid
        uid = 10002
        return try { service.chooseAccess(opened.last().first, choice) == ConsentOutcome.ACCEPTED } finally { uid = clientUid }
    }

    private fun launchDaemon() {
        service.addUserService(connection(), daemonOptions())
        attachDaemon()
    }

    private fun attachDaemon() {
        val clientUid = uid
        uid = 10002
        try {
            service.attachUserService(Binder(), Bundle().apply {
                putString(USER_SERVICE_ARG_TOKEN, requireNotNull(childToken))
                putInt("childPid", 333)
            })
        } finally { uid = clientUid }
    }

    private fun connection() = object : IShizukuServiceConnection.Stub() {
        override fun connected(service: IBinder) = Unit
        override fun died() = Unit
    }

    private fun daemonOptions() = Bundle().apply {
        putParcelable(USER_SERVICE_ARG_COMPONENT, android.content.ComponentName("client", "client.Service"))
        putBoolean(USER_SERVICE_ARG_DAEMON, true)
    }
}
