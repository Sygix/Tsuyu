/*
 * Copyright (c) 2021 RikkaW
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: MIT
 * Modified by Sygix from Shizuku-API/server-shared/src/main/java/rikka/shizuku/server/Service.java.
 */

package fr.sygix.tsuyu.server

import android.os.Binder
import android.os.Bundle
import android.util.Log
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ipc.ConsentOutcome
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import rikka.shizuku.ShizukuApiConstants.REQUEST_PERMISSION_REPLY_ALLOWED

internal class ConsentRequests(
    private val identities: ClientIdentity,
    private val deadline: Deadline,
    private val lifecycle: PrivilegeLifecycle,
    private val live: (ClientRecord) -> Boolean,
    private val connectionAvailable: (ClientRecord) -> Boolean,
    private val current: (Int) -> ConsentChoice?,
    private val decide: (ClientRecord, AccessGroup, ConsentChoice) -> Boolean,
    private val elapsed: () -> Long,
    private val show: (String, Int) -> Unit,
    private val ended: (String) -> Unit,
    private val failed: () -> Unit,
) : AutoCloseable {
    private data class Decided(val allowed: Boolean)
    private data class Request(
        val token: String,
        val client: ClientRecord,
        val code: Int,
        val expires: Long,
        val group: AccessGroup,
    )
    private val requests = ConcurrentHashMap<String, Request>()
    private val events = Executors.newSingleThreadScheduledExecutor()

    val idle: Boolean get() = requests.isEmpty()

    fun detach(client: ClientRecord) {
        requests.values.filter { it.client == client }.forEach { requests.remove(it.token); ended(it.token) }
    }

    fun cancel(uid: Int) {
        requests.values.filter { it.client.uid == uid }.forEach { complete(it.token, ConsentChoice.DISMISS) }
    }

    fun enqueue(client: ClientRecord, code: Int) {
        val request = lifecycle.withUid(client.uid) {
            shell {
                val current = identities.resolve(client.uid)
                check(live(client) && current == client.group) {
                    "Client identity changed; reopen the application"
                }
                val choice = this.current(client.uid)
                if (choice != null) {
                    Decided(choice.grantsAccess && (choice != ConsentChoice.CONNECTION || connectionAvailable(client)))
                } else synchronized(requests) {
                    check(requests.size < MAX_PENDING) { "Too many pending requests" }
                    check(requests.values.count { it.client.uid == client.uid } < MAX_PER_UID) {
                        "This client already has pending requests"
                    }
                    check(requests.values.none { it.client == client && it.code == code }) { "Request already pending" }
                    Request(UUID.randomUUID().toString(), client, code, elapsed() + DECISION_TIMEOUT_MS, current)
                        .also { requests[it.token] = it }
                }
            }
        }
        if (request is Decided) {
            respond(client, code, request.allowed)
            return
        }
        request as Request
        events.schedule({ complete(request.token, ConsentChoice.DISMISS) }, DECISION_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        try { shell { deadline.call { show(request.token, client.uid / PER_USER_RANGE) } } }
        catch (failure: Exception) {
            complete(request.token, ConsentChoice.DISMISS)
            throw IllegalStateException("Open Tsuyu and retry permission", failure)
        }
    }

    fun details(token: String): Bundle {
        val owner = requests[token]?.client ?: error("Request expired")
        return lifecycle.withUid(owner.uid) {
            val request = requests[token] ?: error("Request expired")
            check(live(owner) && elapsed() < request.expires) { "Request expired" }
            check(shell { identities.resolve(owner.uid) } == request.group) { "Identity changed" }
            Bundle().apply {
                putInt("uid", owner.uid)
                putStringArrayList("packages", ArrayList(listOf(owner.packageName) + request.group.members.keys.filterNot { it == owner.packageName }))
                putString("token", request.token)
            }
        }
    }

    fun complete(token: String, choice: ConsentChoice, notifyOwner: Boolean = true): ConsentOutcome {
        val owner = requests[token]?.client ?: return ConsentOutcome.EXPIRED
        var outcome = ConsentOutcome.EXPIRED
        val completed = lifecycle.withUid(owner.uid) {
            val request = requests.remove(token) ?: return@withUid emptyList<Pair<Request, Boolean>>()
            val targets = mutableListOf(request)
            var decisionTime = elapsed()
            try {
                if (choice == ConsentChoice.DISMISS) {
                    outcome = ConsentOutcome.ACCEPTED
                } else if (live(owner) && decisionTime < request.expires) shell {
                    check(identities.resolve(owner.uid) == request.group) { "Consent identity changed" }
                    decisionTime = elapsed()
                    outcome = when {
                        decisionTime >= request.expires -> ConsentOutcome.EXPIRED
                        !connectionAvailable(owner) -> ConsentOutcome.OWNER_UNVERIFIED
                        decide(owner, request.group, choice) -> ConsentOutcome.ACCEPTED
                        else -> ConsentOutcome.EXPIRED
                    }
                    if (outcome == ConsentOutcome.ACCEPTED) synchronized(requests) {
                        requests.values.filter { it.group == request.group }.toList().forEach { pending ->
                            if (requests.remove(pending.token, pending)) targets.add(pending)
                        }
                    }
                }
            } catch (failure: Exception) {
                outcome = ConsentOutcome.FAILED
                Log.e("TsuyuServer", "Consent commit failed", failure)
                failed()
            }
            val granted = outcome == ConsentOutcome.ACCEPTED && choice.grantsAccess
            targets.map {
                it to (granted && decisionTime < it.expires &&
                    (choice != ConsentChoice.CONNECTION || connectionAvailable(it.client)))
            }
        }
        completed.forEach { (request, granted) ->
            if (notifyOwner || request.token != token) ended(request.token)
            if (lifecycle.withUid(request.client.uid) { live(request.client) }) {
                try { respond(request.client, request.code, granted) }
                catch (failure: Exception) {
                    Log.e("TsuyuServer", "Permission callback failed", failure)
                    failed()
                }
            }
        }
        return outcome
    }

    fun confirm(uid: Int, pid: Int, code: Int, data: Bundle) {
        val request = requests.values.singleOrNull { it.client.uid == uid && it.client.pid == pid && it.code == code }
            ?: error("No unique pending request")
        val choice = if (data.getBoolean(REQUEST_PERMISSION_REPLY_ALLOWED)) ConsentChoice.PERMANENT else ConsentChoice.REFUSE
        complete(request.token, choice)
    }

    private fun respond(client: ClientRecord, code: Int, granted: Boolean) {
        deadline.call(Deadline.Use.CALLBACK) {
            client.callback.dispatchRequestPermissionResult(code, Bundle().apply {
                putBoolean(REQUEST_PERMISSION_REPLY_ALLOWED, granted)
            })
        }
    }

    override fun close() { events.shutdownNow() }

    private fun <T> shell(block: () -> T): T {
        val token = Binder.clearCallingIdentity()
        try { return block() } finally { Binder.restoreCallingIdentity(token) }
    }

    companion object {
        private const val MAX_PENDING = 8
        private const val MAX_PER_UID = 2
        private const val DECISION_TIMEOUT_MS = 120_000L
        private const val PER_USER_RANGE = 100_000
    }
}
