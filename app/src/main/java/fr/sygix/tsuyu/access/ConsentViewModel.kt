/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.content.pm.PackageManager
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ipc.ConsentEnd
import fr.sygix.tsuyu.ipc.ConsentOutcome
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.start.tryCall
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ConsentViewModel(
    private val packages: PackageManager,
    private val server: () -> ITsuyuServer?,
    private val token: String,
    private val io: BoundedIo,
    ended: Flow<ConsentEnd> = emptyFlow(),
    serverUpdates: Flow<ITsuyuServer?> = emptyFlow(),
) : ViewModel() {
    private val mutable = MutableStateFlow<ConsentUi>(ConsentUi.Loading)
    val ui = mutable.asStateFlow()
    private var answer: Job? = null

    init {
        viewModelScope.launch { ended.collect { if (it.token == token) fail(failureFor(it.outcome)) } }
        viewModelScope.launch { serverUpdates.drop(1).collect { fail(if (answer?.isActive == true) ConsentFailure.UNCONFIRMED else ConsentFailure.UNAVAILABLE) } }
        viewModelScope.launch {
            bounded(LOOKUP_TIMEOUT_MS, "Request lookup failed") { load() }
                .onSuccess { loaded ->
                    if (loaded is ConsentUi.Failed) fail(loaded.failure)
                    else mutable.compareAndSet(ConsentUi.Loading, loaded)
                }
                .onFailure { fail(ConsentFailure.UNAVAILABLE) }
        }
    }

    fun choose(choice: ConsentChoice) {
        if (answer?.isActive == true || mutable.value !is ConsentUi.Asking) return
        answer = viewModelScope.launch {
            bounded(CONFIRM_TIMEOUT_MS, "Confirmation failed") {
                ConsentOutcome.fromWire(requireNotNull(server()).chooseAccess(token, choice.wire))
            }.onSuccess { outcome ->
                if (outcome == ConsentOutcome.ACCEPTED) mutable.value = ConsentUi.Finished
                else fail(failureFor(outcome, choice))
            }.onFailure { fail(ConsentFailure.UNCONFIRMED) }
        }
    }

    fun back() {
        val current = mutable.value
        if (current == ConsentUi.Finished || current !is ConsentUi.Failed && answer?.isActive == true) return
        viewModelScope.launch {
            withContext(NonCancellable) {
                bounded(CONFIRM_TIMEOUT_MS, "Dismissal failed") { server()?.chooseAccess(token, ConsentChoice.DISMISS.wire) }
            }
        }
        mutable.value = ConsentUi.Finished
    }

    private fun load(): ConsentUi {
        val request = (server() ?: error("Start Tsuyu first")).getRequest(token)
        if (request.containsKey("outcome")) {
            return ConsentUi.Failed(failureFor(ConsentOutcome.fromWire(request.getInt("outcome"))))
        }
        return ConsentUi.Asking(requireNotNull(request.getStringArrayList("packages")).map(packages::accessApp))
    }

    private fun fail(failure: ConsentFailure) {
        val current = mutable.value
        val known = (current as? ConsentUi.Failed)?.failure
        val refined = known == ConsentFailure.EXPIRED && failure == ConsentFailure.OWNER_UNVERIFIED
        if (current != ConsentUi.Finished && (known == null || refined)) mutable.value = ConsentUi.Failed(failure)
    }

    private fun failureFor(outcome: ConsentOutcome, choice: ConsentChoice? = null) = when (outcome) {
        ConsentOutcome.EXPIRED -> ConsentFailure.EXPIRED
        ConsentOutcome.OWNER_UNVERIFIED ->
            if (choice == ConsentChoice.CONNECTION) ConsentFailure.CONNECTION_UNAVAILABLE else ConsentFailure.OWNER_UNVERIFIED
        else -> if (choice == null) ConsentFailure.UNAVAILABLE else ConsentFailure.UNCONFIRMED
    }

    private suspend fun <T> bounded(timeout: Long, failureMessage: String, block: () -> T): Result<T> =
        io.tryCall(timeout, block = block).onFailure { Log.e("Tsuyu", failureMessage, it) }

    private companion object {
        const val LOOKUP_TIMEOUT_MS = 10_000L
        const val CONFIRM_TIMEOUT_MS = 5_000L
    }
}
