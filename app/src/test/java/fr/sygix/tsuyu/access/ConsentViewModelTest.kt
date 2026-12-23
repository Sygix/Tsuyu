/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ipc.ConsentEnd
import fr.sygix.tsuyu.ipc.ConsentOutcome
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.start.TestServerStub
import fr.sygix.tsuyu.start.direct
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConsentViewModelTest {
    private fun consent(server: () -> ITsuyuServer?, token: String, io: BoundedIo, ended: Flow<ConsentEnd> = emptyFlow()) =
        ConsentViewModel(ApplicationProvider.getApplicationContext<android.content.Context>().packageManager, server, token, io, ended)

    @Test fun backCanLeaveAnUnavailablePermissionRequest() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            val model = consent({ null }, "pending", direct)
            store.put("access", model)
            advanceUntilIdle()
            assertEquals(ConsentUi.Failed(ConsentFailure.UNAVAILABLE), model.ui.value)
            model.back()
            advanceUntilIdle()
            assertEquals(ConsentUi.Finished, model.ui.value)
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    @Test fun backLeavesARequestAtOnceAndDismissesItOnceUnlessItsScreenIsFinished() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        class Case(
            val name: String,
            val dismissals: Int = 1,
            val loading: Boolean = false,
            val unreadable: Boolean = false,
            val answer: (() -> ConsentOutcome)? = null,
        )
        val cases = listOf(
            Case("loading", loading = true),
            Case("undecided"),
            Case("load failed", unreadable = true),
            Case("answer failed", answer = { error("Connection lost") }),
            Case("already refused", dismissals = 0, answer = { ConsentOutcome.ACCEPTED }),
        )
        val stores = mutableListOf<ViewModelStore>()
        try {
            for (case in cases) {
                var dismissals = 0
                val server = object : TestServerStub() {
                    override fun getRequest(token: String) = android.os.Bundle().apply {
                        check(!case.unreadable) { "Identity changed" }
                        putInt("uid", 10001)
                        putStringArrayList("packages", arrayListOf("client"))
                    }
                    override fun chooseAccess(token: String, choice: Int): Int {
                        assertEquals(case.name, "pending", token)
                        if (choice != ConsentChoice.DISMISS.wire) return requireNotNull(case.answer)().wire
                        dismissals++
                        error("Server error")
                    }
                }
                var held = case.loading
                val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
                val io = object : BoundedIo() {
                    override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T =
                        kotlinx.coroutines.withTimeout(timeout) {
                            if (held) gate.await()
                            block()
                        }
                }
                val store = ViewModelStore().also { stores += it }
                val model = consent({ server }, "pending", io)
                store.put("access", model)
                runCurrent()
                assertEquals(case.name, case.loading, model.ui.value == ConsentUi.Loading)
                if (case.answer != null) model.choose(ConsentChoice.REFUSE)
                runCurrent()
                held = true
                model.back()
                assertEquals(case.name, ConsentUi.Finished, model.ui.value)
                model.back()
                store.clear()
                gate.complete(Unit)
                advanceUntilIdle()
                assertEquals(case.name, case.dismissals, dismissals)
                assertEquals(case.name, ConsentUi.Finished, model.ui.value)
            }
        } finally { stores.forEach { it.clear() }; Dispatchers.resetMain() }
    }

    @Test fun backWaitsForAnAnswerInFlightAndKeepsItsOutcome() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val stores = mutableListOf<ViewModelStore>()
        try {
            for ((outcome, end) in listOf(
                ConsentOutcome.ACCEPTED to ConsentUi.Finished,
                ConsentOutcome.EXPIRED to ConsentUi.Failed(ConsentFailure.EXPIRED),
            )) {
                val sent = mutableListOf<ConsentChoice>()
                val server = object : TestServerStub() {
                    override fun getRequest(token: String) = android.os.Bundle().apply {
                        putInt("uid", 10001)
                        putStringArrayList("packages", arrayListOf("client"))
                    }
                    override fun chooseAccess(token: String, choice: Int): Int {
                        sent += ConsentChoice.fromWire(choice)
                        return outcome.wire
                    }
                }
                val reply = kotlinx.coroutines.CompletableDeferred<Unit>()
                val io = object : BoundedIo() {
                    override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T =
                        kotlinx.coroutines.withTimeout(timeout) { block().also { if (sent.isNotEmpty()) reply.await() } }
                }
                val model = consent({ server }, "pending", io)
                stores += ViewModelStore().apply { put("access", model) }
                runCurrent()
                model.choose(ConsentChoice.REFUSE)
                runCurrent()
                model.back()
                runCurrent()
                assertTrue("$outcome", model.ui.value is ConsentUi.Asking)
                assertEquals("$outcome", listOf(ConsentChoice.REFUSE), sent)
                reply.complete(Unit)
                advanceUntilIdle()
                assertEquals("$outcome", end, model.ui.value)
                assertEquals("$outcome", listOf(ConsentChoice.REFUSE), sent)
            }
        } finally { stores.forEach { it.clear() }; Dispatchers.resetMain() }
    }

    @Test fun aRequestThatCannotBeReadInTimeOnlyOffersToClose() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val sent = mutableListOf<Int>()
        val server = object : TestServerStub() {
            override fun chooseAccess(token: String, choice: Int) = ConsentOutcome.ACCEPTED.wire.also { sent += choice }
        }
        val expiring = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T =
                kotlinx.coroutines.withTimeout(timeout) { kotlinx.coroutines.awaitCancellation() }
        }
        try {
            val model = consent({ server }, "pending", expiring)
            store.put("access", model)
            runCurrent()
            assertEquals(ConsentUi.Loading, model.ui.value)
            advanceUntilIdle()
            model.choose(ConsentChoice.PERMANENT)
            advanceUntilIdle()
            assertEquals(ConsentUi.Failed(ConsentFailure.UNAVAILABLE), model.ui.value)
            assertTrue(sent.isEmpty())
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    @Test fun anAnswerThatIsNotConfirmedSendsToTheApplicationsListWhateverHappened() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val stores = mutableListOf<ViewModelStore>()
        val sent = mutableListOf<Int>()
        class Case(val name: String, val outcome: ConsentOutcome, val answered: Boolean = false, val restarted: Boolean = false)
        try {
            for (case in listOf(
                Case("timeout", ConsentOutcome.ACCEPTED),
                Case("failed commit", ConsentOutcome.FAILED, answered = true),
                Case("service replaced", ConsentOutcome.ACCEPTED, restarted = true),
            )) {
                sent.clear()
                val server = object : TestServerStub() {
                    override fun getRequest(token: String) = android.os.Bundle().apply {
                        putInt("uid", 10001)
                        putStringArrayList("packages", arrayListOf("client"))
                    }
                    override fun chooseAccess(token: String, choice: Int) = case.outcome.wire.also { sent += choice }
                }
                val io = object : BoundedIo() {
                    override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T =
                        kotlinx.coroutines.withTimeout(timeout) {
                            block().also { if (sent.isNotEmpty() && !case.answered) kotlinx.coroutines.awaitCancellation() }
                        }
                }
                val updates = kotlinx.coroutines.flow.MutableStateFlow<ITsuyuServer?>(server)
                val model = ConsentViewModel(
                    ApplicationProvider.getApplicationContext<android.content.Context>().packageManager, { server }, "pending", io, serverUpdates = updates,
                )
                stores += ViewModelStore().apply { put("access", model) }
                runCurrent()
                model.choose(ConsentChoice.PERMANENT)
                runCurrent()
                if (case.restarted) {
                    updates.value = null
                    runCurrent()
                    assertEquals(case.name, ConsentUi.Failed(ConsentFailure.UNCONFIRMED), model.ui.value)
                }
                advanceUntilIdle()
                assertEquals(case.name, ConsentUi.Failed(ConsentFailure.UNCONFIRMED), model.ui.value)
                assertEquals(case.name, listOf(ConsentChoice.PERMANENT.wire), sent)
            }
        } finally { stores.forEach { it.clear() }; Dispatchers.resetMain() }
    }

    @Test fun eachTileSendsItsOwnChoiceAndEndsTheRequest() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val sent = mutableListOf<Int>()
        val server = object : TestServerStub() {
            override fun getRequest(token: String) = android.os.Bundle().apply {
                putInt("uid", 10001)
                putStringArrayList("packages", arrayListOf("client", "member"))
            }
            override fun chooseAccess(token: String, choice: Int) = ConsentOutcome.ACCEPTED.wire.also { sent += choice }
        }
        try {
            for (tile in ConsentTile.entries) {
                val model = consent({ server }, "pending", direct)
                store.put(tile.name, model)
                advanceUntilIdle()
                assertEquals(listOf("client", "member"), (model.ui.value as ConsentUi.Asking).apps.map { it.name })
                model.choose(tile.choice)
                advanceUntilIdle()
                assertEquals(ConsentUi.Finished, model.ui.value)
            }
            assertEquals(listOf(4, 2, 3, 1), sent)
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    @Test fun expiryWhileChoosingRemovesEveryAuthorizingControl() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val ended = kotlinx.coroutines.flow.MutableSharedFlow<ConsentEnd>()
        val server = object : TestServerStub() {
            override fun getRequest(token: String) = android.os.Bundle().apply {
                putInt("uid", 10001)
                putStringArrayList("packages", arrayListOf("client"))
            }
            override fun chooseAccess(token: String, choice: Int): Int = error("Expired request tried to consent")
        }
        try {
            val model = consent({ server }, "pending", direct, ended)
            store.put("access", model)
            advanceUntilIdle()
            ended.emit(ConsentEnd("other", ConsentOutcome.EXPIRED))
            runCurrent()
            assertTrue(model.ui.value is ConsentUi.Asking)
            ended.emit(ConsentEnd("pending", ConsentOutcome.EXPIRED))
            runCurrent()
            model.choose(ConsentChoice.PERMANENT)
            advanceUntilIdle()
            assertEquals(ConsentUi.Failed(ConsentFailure.EXPIRED), model.ui.value)
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    @Test fun verificationLossDuringConfirmationUsesRecoveryInsteadOfExpiry() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val ended = kotlinx.coroutines.flow.MutableSharedFlow<ConsentEnd>()
        val server = object : TestServerStub() {
            override fun getRequest(token: String) = android.os.Bundle().apply {
                if (token == "before-subscription") putInt("outcome", ConsentOutcome.OWNER_UNVERIFIED.wire)
                else {
                    putInt("uid", 10001)
                    putStringArrayList("packages", arrayListOf("client"))
                }
            }
            override fun chooseAccess(token: String, choice: Int) = ConsentOutcome.OWNER_UNVERIFIED.wire
        }
        try {
            val choosing = consent({ server }, "confirmation", direct, ended)
            val watching = consent({ server }, "observation", direct, ended)
            val reopening = consent({ server }, "before-subscription", direct, ended)
            store.put("choosing", choosing)
            store.put("watching", watching)
            store.put("reopening", reopening)
            advanceUntilIdle()
            assertEquals(ConsentUi.Failed(ConsentFailure.OWNER_UNVERIFIED), reopening.ui.value)
            choosing.choose(ConsentChoice.CONNECTION)
            advanceUntilIdle()
            assertEquals(ConsentUi.Failed(ConsentFailure.CONNECTION_UNAVAILABLE), choosing.ui.value)
            assertTrue(watching.ui.value is ConsentUi.Asking)
            ended.emit(ConsentEnd("observation", ConsentOutcome.OWNER_UNVERIFIED))
            advanceUntilIdle()
            assertEquals(ConsentUi.Failed(ConsentFailure.OWNER_UNVERIFIED), watching.ui.value)
        } finally { store.clear(); Dispatchers.resetMain() }
    }
}
