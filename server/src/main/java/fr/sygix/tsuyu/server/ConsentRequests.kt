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
    private val ownerLiveness: (ClientRecord) -> ProcessLiveness?,
    private val current: (Int) -> ConsentChoice?,
    private val decide: (ClientRecord, AccessGroup, ConsentChoice) -> ConsentOutcome,
    private val elapsed: () -> Long,
    private val show: (String, Int) -> Unit,
    private val ended: (String, ConsentOutcome) -> Unit,
    private val failed: () -> Unit,
) : AutoCloseable {
    private data class Decided(val allowed: Boolean)
    private data class Request(
        val token: String,
        val client: ClientRecord,
        val code: Int,
        val expires: Long,
        val group: AccessGroup,
    ) {
        var completing = false
    }
    private val requests = ConcurrentHashMap<String, Request>()
    private val unverifiedUntil = LinkedHashMap<String, Long>()
    private val events = Executors.newSingleThreadScheduledExecutor()

    val idle: Boolean get() = requests.isEmpty()

    fun detach(client: ClientRecord, verificationLost: Boolean = false) {
        requests.values.filter { it.client === client }.forEach { request ->
            val outcome = if (verificationLost && elapsed() < request.expires) {
                ConsentOutcome.OWNER_UNVERIFIED
            } else ConsentOutcome.EXPIRED
            remove(request.token, outcome)
            if (verificationLost) reply(request, granted = false)
            ended(request.token, outcome)
        }
    }

    private fun remove(token: String, outcome: ConsentOutcome) {
        if (outcome == ConsentOutcome.OWNER_UNVERIFIED) synchronized(unverifiedUntil) {
            val now = elapsed()
            unverifiedUntil.entries.removeAll { it.value <= now }
            if (unverifiedUntil.size >= MAX_REMEMBERED_FAILURES) unverifiedUntil.remove(unverifiedUntil.keys.first())
            unverifiedUntil[token] = now + DECISION_TIMEOUT_MS
        }
        requests.remove(token)
    }

    private fun endedOutcome(token: String): ConsentOutcome = synchronized(unverifiedUntil) {
        if (elapsed() < (unverifiedUntil[token] ?: return@synchronized ConsentOutcome.EXPIRED)) {
            ConsentOutcome.OWNER_UNVERIFIED
        } else {
            unverifiedUntil.remove(token)
            ConsentOutcome.EXPIRED
        }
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
                    Decided(choice.grantsAccess && (choice != ConsentChoice.CONNECTION ||
                        ownerLiveness(client) == ProcessLiveness.ALIVE))
                } else synchronized(requests) {
                    requests.values.find { it.client == client && it.code == code && it.group == current } ?: run {
                        check(requests.size < MAX_PENDING) { "Too many pending requests" }
                        check(requests.values.count { it.client.uid == client.uid } < MAX_PER_UID) {
                            "This client already has pending requests"
                        }
                        Request(UUID.randomUUID().toString(), client, code, elapsed() + DECISION_TIMEOUT_MS, current)
                            .also { requests[it.token] = it }
                    }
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
        val owner = requests[token]?.client ?: return lookupFailure(endedOutcome(token))
        return lifecycle.withUid(owner.uid) {
            val request = requests[token] ?: return@withUid lookupFailure(endedOutcome(token))
            val liveness = ownerLiveness(owner)
            val failure = when {
                elapsed() >= request.expires || liveness == ProcessLiveness.EXITED -> ConsentOutcome.EXPIRED
                liveness == ProcessLiveness.UNVERIFIED -> ConsentOutcome.OWNER_UNVERIFIED
                else -> null
            }
            if (failure != null) {
                remove(token, failure)
                reply(request, granted = false)
                return@withUid lookupFailure(failure)
            }
            check(shell { identities.resolve(owner.uid) } == request.group) { "Identity changed" }
            Bundle().apply {
                putInt("uid", owner.uid)
                putStringArrayList("packages", ArrayList(listOf(owner.packageName) + request.group.members.keys.filterNot { it == owner.packageName }))
                putString("token", request.token)
            }
        }
    }

    private fun lookupFailure(outcome: ConsentOutcome) = Bundle().apply { putInt("outcome", outcome.wire) }

    fun complete(token: String, choice: ConsentChoice, notifyOwner: Boolean = true): ConsentOutcome {
        val owner = requests[token]?.client ?: return endedOutcome(token)
        return lifecycle.withUid(owner.uid) {
            val request = requests[token] ?: return@withUid endedOutcome(token)
            if (request.completing) return@withUid ConsentOutcome.EXPIRED
            request.completing = true
            val targets = mutableListOf(request)
            var decisionTime = elapsed()
            var outcome = ConsentOutcome.EXPIRED
            try {
                if (choice == ConsentChoice.DISMISS) {
                    outcome = if (decisionTime < request.expires && ownerLiveness(owner) == ProcessLiveness.UNVERIFIED) {
                        ConsentOutcome.OWNER_UNVERIFIED
                    } else ConsentOutcome.ACCEPTED
                } else if (decisionTime < request.expires) {
                    outcome = when (ownerLiveness(owner)) {
                        ProcessLiveness.EXITED -> ConsentOutcome.EXPIRED
                        ProcessLiveness.ALIVE -> shell {
                            check(identities.resolve(owner.uid) == request.group) { "Consent identity changed" }
                            decisionTime = elapsed()
                            if (decisionTime < request.expires) decide(owner, request.group, choice) else ConsentOutcome.EXPIRED
                        }
                        else -> ConsentOutcome.OWNER_UNVERIFIED
                    }
                    if (outcome == ConsentOutcome.ACCEPTED) {
                        requests.values.filterTo(targets) { it !== request && it.group == request.group && !it.completing }
                    }
                }
            } catch (failure: Exception) {
                outcome = ConsentOutcome.FAILED
                Log.e("TsuyuServer", "Consent commit failed", failure)
                failed()
            }
            val granted = outcome == ConsentOutcome.ACCEPTED && choice.grantsAccess
            targets.forEach { target ->
                val timely = decisionTime < target.expires
                val liveness = ownerLiveness(target.client)
                val allowed = granted && timely && (liveness == ProcessLiveness.ALIVE ||
                    liveness == null && choice != ConsentChoice.CONNECTION)
                val reason = when {
                    target === request && outcome != ConsentOutcome.ACCEPTED -> outcome
                    target !== request && timely && liveness == ProcessLiveness.UNVERIFIED -> ConsentOutcome.OWNER_UNVERIFIED
                    else -> ConsentOutcome.EXPIRED
                }
                remove(target.token, reason)
                reply(target, allowed)
                if (notifyOwner || target.token != token) ended(target.token, reason)
            }
            outcome
        }
    }

    private fun reply(request: Request, granted: Boolean) {
        if (!request.client.callback.asBinder().isBinderAlive) return
        try { respond(request.client, request.code, granted) }
        catch (failure: Exception) {
            Log.e("TsuyuServer", "Permission callback failed", failure)
            failed()
        }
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
        private const val MAX_REMEMBERED_FAILURES = 64
        private const val MAX_PER_UID = 2
        private const val DECISION_TIMEOUT_MS = 120_000L
        private const val PER_USER_RANGE = 100_000
    }
}
