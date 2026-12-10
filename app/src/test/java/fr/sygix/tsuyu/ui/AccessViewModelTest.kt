/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.access.AccessViewModel
import fr.sygix.tsuyu.access.AccessRow
import fr.sygix.tsuyu.access.RequestFailure
import fr.sygix.tsuyu.access.RequestStep
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ipc.ConsentEnd
import fr.sygix.tsuyu.ipc.ConsentOutcome
import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.start.TestServerStub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccessViewModelTest {
    @Test fun diagnosticsRecoveryReadsWithoutReconcilingStoredDecisions() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        var reads = 0
        val server = object : TestServerStub() {
            override fun getUid() = 2000
            override fun isReady() = true
            override fun exit() = error("Recovery must not stop the service")
            override fun getAccess() = error("Recovery must use the read-only list")
            override fun getAccessForDiagnosticsRecovery() = android.os.Bundle().apply {
                reads++
                putIntArray("uids", intArrayOf(10001))
                putIntArray("refused", intArrayOf(10001))
                putStringArrayList("10001", arrayListOf("refused.client"))
            }
        }
        val direct = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T = block()
        }
        try {
            val model = AccessViewModel(context, { server }, null, direct, fromDiagnostics = true)
            store.put("recovery", model)
            advanceUntilIdle()
            assertTrue(model.ui.value.rows.single().refused)
            model.refresh()
            advanceUntilIdle()
            assertEquals(2, reads)
            assertFalse(model.ui.value.error)
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    @Test fun refusedRowsFollowAuthorizedOnesAndAFailedResetKeepsTheRowFocused() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        var resets = 0
        var unchanged = false
        val server = object : TestServerStub() {
            override fun getUid() = 2000
            override fun isReady() = true
            override fun exit() = Unit
            var reloadFails = false
            override fun getAccess() = if (reloadFails) error("Service stopped") else android.os.Bundle().apply {
                putIntArray("uids", intArrayOf(10002, 10001))
                putIntArray("refused", intArrayOf(10002))
                putStringArrayList("10001", arrayListOf("zz.authorized"))
                putStringArrayList("10002", arrayListOf("aa.refused"))
            }
            override fun resetRefusal(uid: Int): Boolean {
                assertEquals(10002, uid)
                resets++
                check(resets > 1) { "Storage unavailable" }
                return !unchanged
            }
        }
        val direct = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T = block()
        }
        try {
            val model = AccessViewModel(context, { server }, null, direct)
            store.put("access", model)
            advanceUntilIdle()
            assertEquals(listOf(10001, 10002), model.ui.value.rows.map { it.uid })
            assertEquals(listOf("revoke-10001", "reset-10002", "access-back"), model.ui.value.presentation.controls.map { it.id })
            model.reset(model.ui.value.rows.single { it.uid == 10002 })
            advanceUntilIdle()
            assertEquals(10002, model.ui.value.resetFailed)
            assertEquals("reset-10002", model.ui.value.presentation.focus)
            assertEquals(fr.sygix.tsuyu.R.string.access_reset_error, model.ui.value.presentation.body)
            assertTrue(model.ui.value.rows.single { it.uid == 10002 }.refused)
            model.reset(model.ui.value.rows.single { it.uid == 10002 })
            advanceUntilIdle()
            assertEquals(listOf(10001), model.ui.value.rows.map { it.uid })
            assertNull(model.ui.value.resetFailed)
            assertEquals("revoke-10001", model.ui.value.presentation.focus)
            unchanged = true
            model.refresh()
            advanceUntilIdle()
            model.reset(model.ui.value.rows.single { it.uid == 10002 })
            advanceUntilIdle()
            assertEquals(listOf(10001, 10002), model.ui.value.rows.map { it.uid })
            assertNull(model.ui.value.resetFailed)
        } finally { store.clear(); Dispatchers.resetMain() }
    }
    @Test fun returningToTheAccessListReloadsItButARequestIsNotReloaded() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        var loads = 0
        var requests = 0
        val server = object : TestServerStub() {
            override fun getUid() = 2000
            override fun isReady() = true
            override fun exit() = Unit
            var revokeFails = false
            var revokes = 0
            var reloadFails = false
            override fun getAccess() = if (reloadFails) error("Service stopped") else android.os.Bundle().apply {
                putIntArray("uids", intArrayOf(10001, 10002))
                putStringArrayList("10001", arrayListOf("first"))
                putStringArrayList("10002", arrayListOf("second"))
            }.also { loads++ }
            override fun getRequest(token: String) = android.os.Bundle().apply { putInt("uid", 10001); putStringArrayList("packages", arrayListOf("client")) }.also { requests++ }
            override fun revoke(uid: Int) { revokes++; check(!revokeFails) { "Revocation incomplete" } }
        }
        var gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
        val direct = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T { gate?.await(); return block() }
        }
        try {
            val list = AccessViewModel(context, { server }, null, direct)
            store.put("list", list)
            advanceUntilIdle()
            list.resumed(); advanceUntilIdle()
            assertEquals(1, loads)
            list.focused(10002)
            val shown = list.ui.value.presentation.controls.map { it.id }
            gate = kotlinx.coroutines.CompletableDeferred()
            list.resumed(); runCurrent()
            assertFalse(list.ui.value.loading)
            assertEquals(shown, list.ui.value.presentation.controls.map { it.id })
            gate!!.complete(Unit); gate = null
            advanceUntilIdle()
            assertEquals(2, loads)
            assertEquals(10002, list.ui.value.focus)
            assertEquals("revoke-10002", list.ui.value.presentation.focus)
            gate = kotlinx.coroutines.CompletableDeferred()
            val stale = gate
            list.resumed(); runCurrent()
            gate = null
            list.revoke(list.ui.value.rows.single { it.uid == 10001 }); advanceUntilIdle()
            stale!!.complete(Unit); advanceUntilIdle()
            assertEquals(listOf(10002), list.ui.value.rows.map { it.uid })
            server.reloadFails = true
            list.resumed(); advanceUntilIdle()
            assertTrue(list.ui.value.error)
            server.reloadFails = false
            list.refresh(); advanceUntilIdle()
            server.revokeFails = true
            list.revoke(list.ui.value.rows.single { it.uid == 10002 }); advanceUntilIdle()
            assertEquals(10002, list.ui.value.retryRevoke?.uid)
            val loadsBefore = loads
            list.resumed(); advanceUntilIdle()
            assertEquals(2, server.revokes)
            assertEquals(loadsBefore, loads)
            val request = AccessViewModel(context, { server }, "token", direct)
            store.put("request", request)
            advanceUntilIdle()
            request.resumed(); request.resumed(); advanceUntilIdle()
            assertEquals(1, requests)
        } finally { store.clear(); Dispatchers.resetMain() }
    }
    @Test fun expiredDeadlinesEndLoadingWithAnActionableErrorOnEveryCall() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val server = object : TestServerStub() {
            override fun getUid() = 2000
            override fun isReady() = true
            override fun exit() = Unit
        }
        val expiring = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T =
                kotlinx.coroutines.withTimeout(timeout) { kotlinx.coroutines.awaitCancellation() }
        }
        try {
            val request = AccessViewModel(context, { server }, "token", expiring)
            store.put("request", request)
            advanceUntilIdle()
            assertFalse(request.ui.value.loading)
            assertTrue(request.ui.value.error)
            request.confirm(ConsentChoice.REFUSE)
            advanceUntilIdle()
            assertTrue(request.ui.value.error)
            assertFalse(request.ui.value.finished)
            val list = AccessViewModel(context, { server }, null, expiring)
            store.put("list", list)
            advanceUntilIdle()
            list.revoke(AccessRow(10001, emptyList()))
            advanceUntilIdle()
            assertFalse(list.ui.value.loading)
            assertTrue(list.ui.value.error)
            assertEquals(10001, list.ui.value.retryRevoke?.uid)
        } finally { store.clear(); Dispatchers.resetMain() }
    }
    @Test fun retryFinishesRevocationInsteadOfReloadingAwayTheFailedRow() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        var reads = 0
        val revokes = mutableListOf<Pair<Int, String>>()
        val server = object : TestServerStub() {
            override fun getUid() = 2000
            override fun isReady() = true
            override fun exit() = Unit
            var reloadFails = false
            override fun getAccess() = if (reloadFails) error("Service stopped") else android.os.Bundle().apply {
                reads++
                putIntArray("uids", intArrayOf(10001))
                putStringArrayList("10001", arrayListOf(context.packageName))
                putString("action-10001", "original-action")
            }
            override fun applyAccessAction(uid: Int, token: String, reset: Boolean): Boolean {
                assertFalse(reset)
                revokes += uid to token
                check(revokes.size > 1) { "Cleanup still pending" }
                return true
            }
        }
        val direct = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T = block()
        }
        try {
            val model = AccessViewModel(context, { server }, null, direct)
            store.put("access", model)
            advanceUntilIdle()
            model.revoke(model.ui.value.rows.single())
            advanceUntilIdle()
            assertTrue(model.ui.value.error)
            assertEquals(10001, model.ui.value.retryRevoke?.uid)
            model.refresh()
            advanceUntilIdle()
            assertEquals(listOf(10001 to "original-action", 10001 to "original-action"), revokes)
            assertEquals(1, reads)
            assertTrue(model.ui.value.rows.isEmpty())
            assertFalse(model.ui.value.error)
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    @Test fun backCanLeaveAnUnavailablePermissionRequest() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val direct = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T = block()
        }
        try {
            val model = AccessViewModel(ApplicationProvider.getApplicationContext(), { null }, "pending", direct)
            store.put("access", model)
            advanceUntilIdle()
            assertTrue(model.ui.value.error)
            model.back()
            advanceUntilIdle()
            assertTrue(model.ui.value.finished)
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    @Test fun durationBackRestoresTheFirstScreenAndBackThereDismissesWithoutRefusal() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val sent = mutableListOf<ConsentChoice>()
        val server = object : TestServerStub() {
            override fun getUid() = 2000
            override fun isReady() = true
            override fun exit() = Unit
            override fun getRequest(token: String) = android.os.Bundle().apply {
                putInt("uid", 10001)
                putStringArrayList("packages", arrayListOf("client"))
            }
            override fun chooseAccess(token: String, choice: Int): Int {
                assertEquals("pending", token)
                sent += ConsentChoice.fromWire(choice)
                return ConsentOutcome.ACCEPTED.wire
            }
        }
        val direct = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T = block()
        }
        try {
            val model = AccessViewModel(ApplicationProvider.getApplicationContext(), { server }, "pending", direct)
            store.put("access", model)
            advanceUntilIdle()
            model.chooseDuration()
            assertEquals(RequestStep.DURATION, model.ui.value.step)
            model.back()
            assertEquals("access-choose-duration", model.ui.value.presentation.focus)
            assertTrue(sent.isEmpty())
            model.back()
            advanceUntilIdle()
            assertEquals(listOf(ConsentChoice.DISMISS), sent)
            assertTrue(model.ui.value.finished)
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    @Test fun aLiveListReloadsOnExpiryAndRestoresNextThenPreviousThenReturn() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val revision = kotlinx.coroutines.flow.MutableStateFlow(0L)
        var uids = intArrayOf(10001, 10002, 10003)
        var unverifiedConnections = arrayListOf<String>()
        val server = object : TestServerStub() {
            override fun getUid() = 2000
            override fun isReady() = true
            override fun exit() = Unit
            override fun getAccess() = android.os.Bundle().apply {
                putIntArray("uids", uids)
                uids.forEach { uid -> putStringArrayList(uid.toString(), arrayListOf("client.$uid")) }
                putInt("choice-10002", ConsentChoice.CONNECTION.wire)
                putInt("choice-10003", ConsentChoice.UNTIL_STOP.wire)
                putStringArrayList("unverifiedConnections", unverifiedConnections)
            }
        }
        val direct = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T = block()
        }
        try {
            val model = AccessViewModel(
                ApplicationProvider.getApplicationContext(), { server }, null, direct, accessRevisions = revision,
            )
            store.put("access", model)
            advanceUntilIdle()
            assertEquals(ConsentChoice.CONNECTION, model.ui.value.rows[1].duration)
            assertEquals(ConsentChoice.UNTIL_STOP, model.ui.value.rows[2].duration)
            model.focused(10002)
            uids = intArrayOf(10001, 10003)
            unverifiedConnections = arrayListOf("client.10002")
            revision.value++
            advanceUntilIdle()
            assertEquals("revoke-10003", model.ui.value.presentation.focus)
            assertEquals(listOf("client.10002"), model.ui.value.unverifiedConnections)
            uids = intArrayOf(10001)
            revision.value++
            advanceUntilIdle()
            assertEquals("revoke-10001", model.ui.value.presentation.focus)
            uids = intArrayOf()
            revision.value++
            advanceUntilIdle()
            assertEquals("access-back", model.ui.value.presentation.focus)
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    @Test fun expiryWhileChoosingRemovesEveryAuthorizingControl() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val ended = kotlinx.coroutines.flow.MutableSharedFlow<ConsentEnd>()
        val server = object : TestServerStub() {
            override fun getUid() = 2000
            override fun isReady() = true
            override fun exit() = Unit
            override fun getRequest(token: String) = android.os.Bundle().apply {
                putInt("uid", 10001)
                putStringArrayList("packages", arrayListOf("client"))
            }
            override fun chooseAccess(token: String, choice: Int): Int = error("Expired request tried to consent")
        }
        val direct = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T = block()
        }
        try {
            val model = AccessViewModel(ApplicationProvider.getApplicationContext(), { server }, "pending", direct, ended)
            store.put("access", model)
            advanceUntilIdle()
            model.chooseDuration()
            ended.emit(ConsentEnd("other", ConsentOutcome.EXPIRED))
            runCurrent()
            assertEquals(RequestStep.DURATION, model.ui.value.step)
            ended.emit(ConsentEnd("pending", ConsentOutcome.EXPIRED))
            runCurrent()
            model.confirm(ConsentChoice.PERMANENT)
            advanceUntilIdle()
            assertEquals(RequestFailure.EXPIRED, model.ui.value.requestFailure)
            assertEquals(listOf("access-close"), model.ui.value.presentation.controls.map { it.id })
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    @Test fun verificationLossDuringConfirmationUsesRecoveryInsteadOfExpiry() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val ended = kotlinx.coroutines.flow.MutableSharedFlow<ConsentEnd>()
        val server = object : TestServerStub() {
            override fun getUid() = 2000
            override fun isReady() = true
            override fun exit() = Unit
            override fun getRequest(token: String) = android.os.Bundle().apply {
                if (token == "before-subscription") putInt("outcome", ConsentOutcome.OWNER_UNVERIFIED.wire)
                else {
                    putInt("uid", 10001)
                    putStringArrayList("packages", arrayListOf("client"))
                }
            }
            override fun chooseAccess(token: String, choice: Int) = ConsentOutcome.OWNER_UNVERIFIED.wire
        }
        val direct = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T = block()
        }
        try {
            val choosing = AccessViewModel(ApplicationProvider.getApplicationContext(), { server }, "confirmation", direct, ended)
            val watching = AccessViewModel(ApplicationProvider.getApplicationContext(), { server }, "observation", direct, ended)
            val reopening = AccessViewModel(ApplicationProvider.getApplicationContext(), { server }, "before-subscription", direct, ended)
            store.put("choosing", choosing)
            store.put("watching", watching)
            store.put("reopening", reopening)
            advanceUntilIdle()
            assertEquals(RequestFailure.OWNER_UNVERIFIED, reopening.ui.value.requestFailure)
            assertEquals("access-close", reopening.ui.value.presentation.focus)
            choosing.chooseDuration()
            choosing.confirm(ConsentChoice.CONNECTION)
            advanceUntilIdle()
            assertEquals(RequestFailure.CONNECTION_UNAVAILABLE, choosing.ui.value.requestFailure)
            assertEquals("access-close", choosing.ui.value.presentation.focus)
            assertNull(watching.ui.value.requestFailure)
            ended.emit(ConsentEnd("observation", ConsentOutcome.OWNER_UNVERIFIED))
            advanceUntilIdle()
            assertEquals(RequestFailure.OWNER_UNVERIFIED, watching.ui.value.requestFailure)
            assertEquals(listOf("access-close"), watching.ui.value.presentation.controls.map { it.id })
        } finally { store.clear(); Dispatchers.resetMain() }
    }
}
