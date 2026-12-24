/*
 * Copyright (c) 2021 RikkaW
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: MIT
 * Modified by Sygix from Shizuku-API/server-shared/src/main/java/rikka/shizuku/server/Service.java.
 */

package fr.sygix.tsuyu.server

import android.content.ComponentName
import android.content.Intent
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.os.RemoteException
import android.os.SystemClock
import android.system.Os
import android.util.Log
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ipc.ConsentOutcome
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import moe.shizuku.server.*
import rikka.shizuku.ShizukuApiConstants.*
import rikka.hidden.compat.ActivityManagerApis
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal class ClientService(
    private val managerUid: Int,
    private val access: AccessAuthority,
    private val identities: ClientIdentity,
    private val deadline: Deadline,
    private val stop: () -> Unit,
    private val userServices: UserServices,
    private val uid: () -> Int = Binder::getCallingUid,
    private val pid: () -> Int = Binder::getCallingPid,
    private val securityContext: () -> String = { Class.forName("android.os.SELinux").getMethod("getContext").invoke(null) as String },
    private val onRequestEnded: (String, ConsentOutcome) -> Unit = { _, _ -> },
    private val onAccessChanged: () -> Unit = {},
    private val reportFailure: () -> Unit = {},
    private val elapsed: () -> Long = SystemClock::elapsedRealtime,
    private val showRequest: (String, Int) -> Unit = { token, user ->
        val intent = Intent()
            .setComponent(ComponentName("fr.sygix.tsuyu", "fr.sygix.tsuyu.access.AccessActivity"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("request", token)
        ActivityManagerApis.startActivity(intent, "com.android.shell", user)
    },
    private val stopClient: (String, Int) -> Unit = ActivityManagerApis::forceStopPackage,
    private val observeProcess: (Int, Int) -> ClientProcess? = ProcClientProcess::open,
    private val launchProcess: (Array<out String>, Array<out String>?, String?) -> Process = { command, environment, directory ->
        ProcessBuilder(command.toList()).apply {
            if (directory != null) directory(java.io.File(directory))
            if (environment != null) {
                environment().clear()
                environment.forEach { value ->
                    val index = value.indexOf('=')
                    require(index > 0)
                    environment()[value.substring(0, index)] = value.substring(index + 1)
                }
            }
        }.start()
    },
    private val diagnosticsChanged: () -> Unit = {},
) : IShizukuService.Stub() {
    private val clients = ConcurrentHashMap<Pair<Int, Int>, ClientRecord>()
    private val deaths = ConcurrentHashMap<ClientRecord, IBinder.DeathRecipient>()
    private data class Decision(val group: AccessGroup, val choice: ConsentChoice) {
        fun durable() = when (choice) {
            ConsentChoice.PERMANENT, ConsentChoice.REFUSE -> AccessDecision(group, choice.grantsAccess)
            else -> null
        }
    }
    private data class ListEntry(val group: AccessGroup, val choice: ConsentChoice?, val token: String)
    private val temporary = ConcurrentHashMap<Int, Decision>()
    private val unverifiedConnections = ConcurrentHashMap<Int, AccessGroup>()
    private val actionTokens = ConcurrentHashMap<Int, String>()
    private val livenessChecks = Executors.newSingleThreadScheduledExecutor()
    private val livenessScheduled = AtomicBoolean()
    private val deliveryFailures = ConcurrentHashMap.newKeySet<String>()
    private val processes = RemoteProcesses(launchProcess) { owner ->
        check(uid() == owner.uid) { "Process owner required" }
        lifecycle.withUid(owner.uid) {
            check(shell { allows(owner, decision(owner.uid)) }) { "Permission denied" }
        }
    }
    private val lifecycle = PrivilegeLifecycle()
    private val requests = ConsentRequests(
        identities, deadline, lifecycle, ::live, ::attachedProcessLiveness,
        { decision(it)?.choice }, ::recordDecision, elapsed, showRequest, onRequestEnded, reportFailure,
    )
    private val revocations = ClientRevocations(
        access, identities::resolve, requests::cancel,
        { processes.stop(it) }, userServices::revoke,
        { name, user -> deadline.call { stopClient(name, user) } },
        diagnosticsChanged,
    )

    fun shutdown() {
        livenessChecks.shutdownNow()
        Cleanup.run(clients.values.toList().map { record -> { detach(record) } } + listOf(
            { processes.close() },
            { userServices.close() },
            { requests.close() },
        ))
    }

    private fun detach(record: ClientRecord, verificationLost: Boolean = false) = lifecycle.withUid(record.uid) {
        if (clients.remove(record.uid to record.pid, record)) {
            diagnosticsChanged()
            shell {
                try {
                    Cleanup.run(listOf(
                        { requests.detach(record, verificationLost) },
                        { reconcileTemporary(record.uid, record.group.takeIf { verificationLost }) },
                        { retire(record) },
                    ))
                } catch (failure: Exception) {
                    Log.e("TsuyuServer", "Client disconnect cleanup failed", failure)
                    reportFailure()
                }
            }
        }
    }

    private fun retire(record: ClientRecord) {
        Cleanup.run(listOf(
            { deaths.remove(record)?.let { record.callback.asBinder().unlinkToDeath(it, 0) } },
            { record.process?.close() },
            { processes.stop(record) },
        ))
    }

    fun processDied(uid: Int, pid: Int) {
        lifecycle.withUid(uid) {
            val record = clients[uid to pid] ?: return@withUid
            detachEndedClient(record)
        }
    }

    private fun detachEndedClient(record: ClientRecord) {
        when (processLiveness(record)) {
            ProcessLiveness.EXITED -> detach(record)
            ProcessLiveness.UNVERIFIED -> detach(record, verificationLost = true)
            else -> Unit
        }
    }

    fun identitiesChanged() {
        (temporary.keys + unverifiedConnections.keys).forEach { uid ->
            lifecycle.withUid(uid) {
                shell {
                    unverifiedConnections[uid]?.let { previous ->
                        if (temporaryIdentity(uid) != previous) unverifiedConnections.remove(uid, previous)
                    }
                    reconcileTemporary(uid)
                }
            }
        }
        onAccessChanged()
    }

    private fun scheduleLivenessCheck() {
        if (livenessChecks.isShutdown || !livenessScheduled.compareAndSet(false, true)) return
        livenessChecks.schedule({
            try {
                temporary.values.filter { it.choice == ConsentChoice.CONNECTION }.forEach { grant ->
                    val uid = grant.group.uid
                    lifecycle.tryWithUid(uid) {
                        clients.values.filter { it.uid == uid }.forEach(::detachEndedClient)
                        reconcileTemporary(uid)
                    }
                }
            } finally {
                livenessScheduled.set(false)
                if (temporary.values.any { it.choice == ConsentChoice.CONNECTION }) scheduleLivenessCheck()
            }
        }, CONNECTION_CHECK_MS, TimeUnit.MILLISECONDS)
    }

    private fun processLiveness(record: ClientRecord): ProcessLiveness? =
        if (record.callback.asBinder().isBinderAlive) record.process?.liveness() else ProcessLiveness.EXITED

    private fun attached(record: ClientRecord): Boolean = clients[record.uid to record.pid] === record

    private fun clientPresent(record: ClientRecord): Boolean {
        val liveness = processLiveness(record)
        return liveness == null || liveness == ProcessLiveness.ALIVE
    }

    private fun live(record: ClientRecord): Boolean = attached(record) && clientPresent(record)

    private fun attachedProcessLiveness(record: ClientRecord): ProcessLiveness? =
        if (attached(record)) processLiveness(record) else ProcessLiveness.EXITED

    private fun connectionAvailable(record: ClientRecord): Boolean =
        attachedProcessLiveness(record) == ProcessLiveness.ALIVE

    private fun connectionLiveness(group: AccessGroup): ProcessLiveness {
        var unverified = false
        clients.values.filter { it.group == group }.forEach { record ->
            when (processLiveness(record)) {
                ProcessLiveness.ALIVE -> return ProcessLiveness.ALIVE
                ProcessLiveness.UNVERIFIED -> unverified = true
                else -> Unit
            }
        }
        return if (unverified) ProcessLiveness.UNVERIFIED else ProcessLiveness.EXITED
    }

    private fun temporaryIdentity(uid: Int): AccessGroup? =
        try { identities.resolve(uid) } catch (failure: Exception) {
            Log.w("TsuyuServer", "Temporary access identity unavailable", failure)
            null
        }

    private fun reconcileTemporary(uid: Int, verificationLost: AccessGroup? = null): Decision? {
        val grant = temporary[uid] ?: return null
        val group = temporaryIdentity(uid)
        val liveness = if (grant.choice == ConsentChoice.CONNECTION && grant.group == group) {
            connectionLiveness(grant.group)
        } else null
        if (grant.group == group && (liveness == null || liveness == ProcessLiveness.ALIVE)) return grant
        expireTemporary(grant, liveness == ProcessLiveness.UNVERIFIED || verificationLost == grant.group)
        return null
    }

    private fun expireTemporary(grant: Decision, unverified: Boolean) {
        val uid = grant.group.uid
        temporary.remove(uid, grant)
        if (unverified) unverifiedConnections[uid] = grant.group
        try {
            revocations.expire(grant.group)
        } catch (failure: Exception) {
            Log.e("TsuyuServer", "Temporary access expired; cleanup needs retry", failure)
            reportFailure()
        } finally {
            accessChanged(uid)
        }
    }

    private fun decision(uid: Int): Decision? = lifecycle.withUid(uid) {
        if (revocations.contains(uid)) return@withUid null
        if (temporary.containsKey(uid)) return@withUid reconcileTemporary(uid)
        access.decision(uid)?.let { Decision(it.group, if (it.allowed) ConsentChoice.PERMANENT else ConsentChoice.REFUSE) }
    }

    private fun recordDecision(owner: ClientRecord, group: AccessGroup, choice: ConsentChoice): ConsentOutcome {
        if (decision(owner.uid) != null || revocations.contains(owner.uid)) return ConsentOutcome.EXPIRED
        check(identities.resolve(owner.uid) == group) { "Consent identity changed" }
        when (attachedProcessLiveness(owner)) {
            ProcessLiveness.EXITED -> return ConsentOutcome.EXPIRED
            ProcessLiveness.ALIVE -> Unit
            else -> return ConsentOutcome.OWNER_UNVERIFIED
        }
        when (choice) {
            ConsentChoice.CONNECTION, ConsentChoice.UNTIL_STOP -> {
                temporary[owner.uid] = Decision(group, choice)
                if (choice == ConsentChoice.CONNECTION) scheduleLivenessCheck()
            }
            ConsentChoice.REFUSE, ConsentChoice.PERMANENT -> access.decide(group, choice.grantsAccess)
            ConsentChoice.DISMISS -> error("Dismissal is not a recorded decision")
        }
        unverifiedConnections.remove(owner.uid)
        accessChanged(owner.uid)
        return ConsentOutcome.ACCEPTED
    }

    private fun accessChanged(uid: Int) {
        actionTokens.remove(uid)
        onAccessChanged()
        diagnosticsChanged()
    }
    private fun manager() {
        if (uid() != managerUid) throw SecurityException("Manager identity required")
    }
    private fun client(): ClientRecord {
        val callerUid = uid()
        val callerPid = pid()
        return lifecycle.withUid(callerUid) {
            clients[callerUid to callerPid]?.takeIf(::live) ?: throw SecurityException("Attach first")
        }
    }

    private fun allows(record: ClientRecord, decision: Decision?): Boolean =
        decision?.group == record.group && decision.choice.grantsAccess &&
            if (decision.choice == ConsentChoice.CONNECTION) connectionAvailable(record) else live(record)

    private fun allowed(uidOnly: Boolean = false): ClientRecord = lifecycle.withUid(uid()) {
        val callerUid = uid()
        if (uidOnly && pid() == 0) {
            val candidates = clients.values.filter { it.uid == callerUid && it.api >= API_VERSION && live(it) }
            if (candidates.isEmpty()) throw SecurityException("Attach first")
            val current = shell { decision(callerUid) }
            candidates.firstOrNull { allows(it, current) }
                ?: throw SecurityException("Permission denied")
        } else {
            val record = clients[callerUid to pid()] ?: throw SecurityException("Attach first")
            val current = shell { decision(callerUid) }
            if (!allows(record, current)) throw SecurityException("Permission denied")
            record
        }
    }
    private fun <T> shell(block: () -> T): T {
        val token = Binder.clearCallingIdentity()
        try {
            return block()
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }
    override fun attachApplication(application: IShizukuApplication, args: Bundle) {
        val uid = uid()
        val pid = pid()
        lifecycle.withUid(uid) {
            shell {
                val installation = identities.refresh(uid)
                val group = installation.access
                val name = args.getString(ATTACH_APPLICATION_PACKAGE_NAME)
                require(name in group.members) { "Package does not belong to caller" }
                val record = ClientRecord(
                    uid, pid, installation, args.getInt(ATTACH_APPLICATION_API_VERSION), application, requireNotNull(name),
                    observeProcess(uid, pid),
                )
                val binder = application.asBinder()
                val key = uid to pid
                val previous = clients[key]
                try {
                    val death = IBinder.DeathRecipient { detach(record) }
                    binder.linkToDeath(death, 0)
                    deaths[record] = death
                    val context = securityContext()
                    check(clientPresent(record)) { "Attaching process ended" }
                    val current = decision(uid)?.takeIf { it.group == group }
                    val result = Bundle().apply {
                        putInt(BIND_APPLICATION_SERVER_VERSION, API_VERSION)
                        putInt(BIND_APPLICATION_SERVER_PATCH_VERSION, PATCH_VERSION)
                        putInt(BIND_APPLICATION_SERVER_UID, Os.getuid())
                        putString(BIND_APPLICATION_SERVER_SECONTEXT, context)
                        putBoolean(BIND_APPLICATION_PERMISSION_GRANTED,
                            current?.choice == ConsentChoice.UNTIL_STOP || current?.choice == ConsentChoice.PERMANENT)
                        putBoolean(BIND_APPLICATION_SHOULD_SHOW_REQUEST_PERMISSION_RATIONALE, current?.choice == ConsentChoice.REFUSE)
                    }
                    deadline.call(Deadline.Use.CALLBACK) {
                        check(identities.resolve(uid) == group) { "Attaching identity changed" }
                        check(clientPresent(record)) { "Attaching process ended" }
                        check(!Thread.currentThread().isInterrupted) { "Attachment cancelled" }
                        application.bindApplication(result)
                    }
                    check(clientPresent(record)) { "Attaching process ended" }
                    val replacedProof = previous?.takeIf {
                        current?.choice == ConsentChoice.CONNECTION && record.process == null && it.group == group
                    }?.let(::processLiveness)
                    reconcileTemporary(uid)
                    clients[key] = record
                    reconcileTemporary(uid, group.takeIf {
                        replacedProof == ProcessLiveness.ALIVE || replacedProof == ProcessLiveness.UNVERIFIED
                    })
                    diagnosticsChanged()
                } catch (failure: Exception) {
                    if (clients[key] === record) {
                        if (previous == null) clients.remove(key, record) else clients[key] = previous
                    }
                    try { retire(record) } catch (cleanup: Exception) { failure.addSuppressed(cleanup) }
                    reconcileTemporary(uid)
                    throw IllegalStateException("Attachment failed", failure)
                }
                previous?.let {
                    try {
                        val verificationLost = processLiveness(it) == ProcessLiveness.UNVERIFIED
                        Cleanup.run(listOf({ requests.detach(it, verificationLost) }, { retire(it) }))
                    } catch (failure: Exception) {
                        Log.e("TsuyuServer", "Previous attachment cleanup failed", failure)
                        reportFailure()
                    }
                }
            }
        }
    }
    override fun getVersion(): Int {
        allowed()
        return API_VERSION
    }
    override fun getUid(): Int {
        allowed()
        return Os.getuid()
    }
    override fun getSELinuxContext(): String {
        allowed()
        return shell { securityContext() }
    }
    override fun checkPermission(permission: String): Int {
        allowed()
        return shell { deadline.call { ActivityManagerApis.checkPermission(permission, android.os.Process.myPid(), Os.getuid()) } }
    }
    override fun getSystemProperty(name: String, defaultValue: String?): String {
        allowed()
        return shell {
            Class.forName("android.os.SystemProperties")
                .getMethod("get", String::class.java, String::class.java)
                .invoke(null, name, defaultValue ?: "") as String
        }
    }
    override fun setSystemProperty(name: String, value: String?) {
        allowed()
        shell {
            Class.forName("android.os.SystemProperties")
                .getMethod("set", String::class.java, String::class.java)
                .invoke(null, name, value ?: "")
        }
    }
    override fun checkSelfPermission(): Boolean {
        val caller = uid()
        return lifecycle.withUid(caller) {
            val record = clients[caller to pid()] ?: throw SecurityException("Attach first")
            shell { allows(record, decision(record.uid)) }
        }
    }
    override fun shouldShowRequestPermissionRationale(): Boolean {
        val record = client()
        return shell { decision(record.uid)?.let { it.group == record.group && it.choice == ConsentChoice.REFUSE } == true }
    }
    override fun isHidden(uid: Int): Boolean {
        if (this.uid() != managerUid) client()
        return false
    }
    override fun dispatchPackageChanged(intent: Intent?) {
        manager()
    }
    override fun exit() {
        manager()
        stop()
    }
    override fun getFlagsForUid(uid: Int, mask: Int): Int {
        manager()
        val current = shell { decision(uid)?.choice }
        val flags = when {
            current?.grantsAccess == true -> FLAG_ALLOWED
            current == ConsentChoice.REFUSE -> FLAG_DENIED
            else -> 0
        }
        return flags and mask
    }
    override fun updateFlagsForUid(uid: Int, mask: Int, value: Int) {
        manager()
        require(mask and PERMISSION_MASK == mask)
        if (mask == 0) return
        lifecycle.withUid(uid) {
            val old = getFlagsForUid(uid, PERMISSION_MASK)
            val next = (old and mask.inv()) or (value and mask)
            require(next != PERMISSION_MASK) { "Conflicting permission flags" }
            if (next == old) return@withUid
            if (next and FLAG_ALLOWED != 0) shell {
                check(!revocations.contains(uid)) { "Finish pending revocation in Tsuyu first" }
                access.decide(uid, true)
                unverifiedConnections.remove(uid)
            }
            else {
                revoke(uid)
                if (next == FLAG_DENIED) shell { access.decide(uid, false) }
            }
            accessChanged(uid)
        }
    }
    private fun followGroup(record: ClientRecord) {
        val current = identities.refresh(record.uid)
        val name = record.packageName
        if (current.access.members[name] == record.group.members[name]) record.installation = current
    }
    override fun requestPermission(requestCode: Int) {
        lifecycle.withUid(uid()) {
            val record = client()
            shell {
                followGroup(record)
                reconcileTemporary(record.uid)
            }
            check(!revocations.contains(record.uid)) { "Finish pending revocation in Tsuyu first" }
            requests.enqueue(record, requestCode)
        }
    }
    fun request(token: String): Bundle {
        manager()
        return requests.details(token)
    }
    fun confirm(token: String, allowed: Boolean) {
        manager()
        requests.complete(token, if (allowed) ConsentChoice.PERMANENT else ConsentChoice.REFUSE)
    }
    fun chooseAccess(token: String, choice: ConsentChoice): ConsentOutcome {
        manager()
        return requests.complete(token, choice, notifyOwner = false)
    }
    override fun dispatchPermissionConfirmationResult(requestUid: Int, requestPid: Int, requestCode: Int, data: Bundle) {
        manager()
        requests.confirm(requestUid, requestPid, requestCode, data)
    }
    fun accessList(readOnly: Boolean = false): Bundle {
        manager()
        val entries = shell {
            (access.decidedUids() + temporary.keys + revocations.uids).distinct().mapNotNull { uid ->
                lifecycle.withUid(uid) {
                    val current = try {
                        if (readOnly) inspectDecision(identities.resolve(uid)) else decision(uid)
                    } catch (missing: Exception) {
                        Log.w("TsuyuServer", "Access group could not be resolved", missing)
                        null
                    }
                    val group = current?.group ?: revocations.group(uid)
                    if (group == null) {
                        actionTokens.remove(uid)
                        null
                    } else {
                        ListEntry(group, current?.choice, actionTokens.computeIfAbsent(uid) { UUID.randomUUID().toString() })
                    }
                }
            }
        }
        return Bundle().apply {
            putIntArray("uids", entries.map { it.group.uid }.toIntArray())
            putIntArray("cleanupPending", entries.filter { it.choice == null }.map { it.group.uid }.toIntArray())
            putIntArray("refused", entries.filter { it.choice == ConsentChoice.REFUSE }.map { it.group.uid }.toIntArray())
            putStringArrayList("deliveryFailures", ArrayList(deliveryFailures.sorted()))
            putStringArrayList("unverifiedConnections", ArrayList(unverifiedConnections.values.flatMap { it.members.keys }.distinct().sorted()))
            entries.forEach {
                val uid = it.group.uid
                putString("action-$uid", it.token)
                it.choice?.let { choice -> putInt("choice-$uid", choice.wire) }
                putStringArrayList(uid.toString(), ArrayList(it.group.members.keys))
            }
        }
    }
    private fun inspectDecision(group: AccessGroup): Decision? {
        if (revocations.contains(group.uid)) return null
        temporary[group.uid]?.let { grant ->
            return grant.takeIf {
                it.group == group && (it.choice != ConsentChoice.CONNECTION ||
                    clients.values.any { client -> client.group == group && connectionAvailable(client) })
            }
        }
        return access.inspectDecision(group)?.let {
            Decision(group, if (it.allowed) ConsentChoice.PERMANENT else ConsentChoice.REFUSE)
        }
    }

    fun deliveryResult(packageName: String, delivered: Boolean) {
        if (delivered) deliveryFailures.remove(packageName) else deliveryFailures.add(packageName)
    }
    fun diagnosticAttachments(): List<ClientRecord> =
        clients.values.filter(::live)

    fun diagnosticConsent(group: AccessGroup): DiagnosticConsent {
        if (revocations.contains(group.uid)) return DiagnosticConsent.REVOCATION_PENDING
        return when (inspectDecision(group)?.choice) {
            ConsentChoice.PERMANENT -> DiagnosticConsent.ALLOWED
            ConsentChoice.CONNECTION -> DiagnosticConsent.CONNECTION
            ConsentChoice.UNTIL_STOP -> DiagnosticConsent.UNTIL_STOP
            ConsentChoice.REFUSE -> DiagnosticConsent.REFUSED
            ConsentChoice.DISMISS, null -> DiagnosticConsent.UNDECIDED
        }
    }
    fun revoke(uid: Int) {
        manager()
        lifecycle.withUid(uid) {
            shell { revokeDecision(uid, decision(uid)) }
        }
    }

    private fun revokeDecision(uid: Int, expected: Decision?): Boolean {
        temporary.remove(uid)
        val revoked = try { revocations.revoke(uid, expected?.group, expected?.durable()) }
        catch (failure: Exception) {
            onAccessChanged()
            throw failure
        }
        if (revoked) accessChanged(uid)
        return revoked
    }

    fun applyAccessAction(uid: Int, token: String, reset: Boolean): Boolean {
        manager()
        return lifecycle.withUid(uid) {
            shell {
                val current = decision(uid)
                if (actionTokens[uid] != token) return@shell false
                if (reset) {
                    (current?.choice == ConsentChoice.REFUSE && access.reset(uid, current.group)).also { if (it) accessChanged(uid) }
                } else {
                    if (current?.choice == ConsentChoice.REFUSE) false else revokeDecision(uid, current)
                }
            }
        }
    }

    fun resetRefusal(uid: Int): Boolean {
        manager()
        return lifecycle.withUid(uid) {
            shell { (!revocations.contains(uid) && access.reset(uid)).also { if (it) accessChanged(uid) } }
        }
    }
    fun idle(): Boolean {
        manager()
        return processes.idle && userServices.idle && requests.idle
    }
    override fun newProcess(cmd: Array<out String>, env: Array<out String>?, dir: String?): IRemoteProcess {
        return lifecycle.withUid(uid()) {
            val owner = allowed()
            shell { processes.create(owner, cmd, env, dir) }
        }
    }
    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        try {
            if (code != BINDER_TRANSACTION_transact) return super.onTransact(code, data, reply, flags)
            data.enforceInterface(BINDER_DESCRIPTOR)
            val owner = allowed(flags and IBinder.FLAG_ONEWAY != 0)
            val target = requireNotNull(data.readStrongBinder())
            val targetCode = data.readInt()
            val targetFlags = (if (owner.api >= API_VERSION) data.readInt() else flags) and FORWARDED_FLAGS
            require(targetCode > 0)
            val payload = Parcel.obtain()
            try {
                payload.appendFrom(data, data.dataPosition(), data.dataAvail())
                return shell { target.transact(targetCode, payload, reply, targetFlags) }
            } finally { payload.recycle() }
        } catch (failure: RemoteException) { throw failure }
        catch (failure: RuntimeException) { throw failure }
        catch (failure: Exception) {
            reportFailure()
            throw IllegalStateException("System operation failed; check the service and retry", failure)
        }
    }
    override fun addUserService(conn: IShizukuServiceConnection, args: Bundle): Int = lifecycle.withUid(uid()) {
        val owner = allowed()
        shell { userServices.add(owner.uid, owner.group, owner.api, conn, args) }
    }
    override fun removeUserService(conn: IShizukuServiceConnection?, args: Bundle): Int = lifecycle.withUid(uid()) {
        val owner = allowed()
        shell { userServices.unbind(owner.uid, owner.group, conn, args) }
    }
    override fun attachUserService(binder: IBinder, options: Bundle) {
        manager()
        val token = requireNotNull(options.getString(USER_SERVICE_ARG_TOKEN))
        val group = userServices.pendingOwner(token)
        lifecycle.withUid(group.uid) {
            shell {
                val current = decision(group.uid)
                if (current?.group != group || !current.choice.grantsAccess) throw SecurityException("Permission denied")
                userServices.attach(binder, token, options.getInt("childPid", -1))
            }
        }
    }
    companion object {
        private const val API_VERSION = 13
        private const val PATCH_VERSION = 6
        private const val FLAG_ALLOWED = 2
        private const val FLAG_DENIED = 4
        private const val PERMISSION_MASK = FLAG_ALLOWED or FLAG_DENIED
        private const val CONNECTION_CHECK_MS = 2_000L
        private const val FLAG_CLEAR_BUF = 0x20
        private const val FORWARDED_FLAGS = IBinder.FLAG_ONEWAY or FLAG_CLEAR_BUF
    }
}
