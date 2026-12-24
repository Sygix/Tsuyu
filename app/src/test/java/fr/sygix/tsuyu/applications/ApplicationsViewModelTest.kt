/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.clients.ClientFeed
import fr.sygix.tsuyu.clients.ClientSnapshotReader
import fr.sygix.tsuyu.clients.ClientsServer
import fr.sygix.tsuyu.clients.ClientsState
import fr.sygix.tsuyu.clients.InstalledApp
import fr.sygix.tsuyu.clients.packageChanges
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.start.direct
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ApplicationsViewModelTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val server = ClientsServer("a", "b", "c").apply { listOf("a", "b", "c").forEach { decide(it, ConsentChoice.PERMANENT) } }
    private val servers = MutableStateFlow<ITsuyuServer?>(server)
    private val clients = MutableStateFlow<ClientsState>(ClientsState.Loading)
    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 8)

    @Before fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun reset() = Dispatchers.resetMain()

    private fun feed(io: BoundedIo = direct, changes: Flow<Unit> = this.changes) =
        ClientFeed(clients, servers, changes, ClientSnapshotReader(server.apps::get)::read, io)
    private fun list(io: BoundedIo = direct) = ApplicationsViewModel(feed(io))
    private fun detail(name: String, io: BoundedIo = direct) =
        ApplicationDetailViewModel(server.uid(name), feed(io), { servers.value }, io)
    private fun TestScope.show(watch: suspend () -> Unit) = backgroundScope.launch { watch() }.also { runCurrent() }
    private val ApplicationsViewModel.content get() = ui.value as ApplicationsUi.Content
    private val ApplicationDetailViewModel.page get() = ui.value as ApplicationDetailUi.Page

    @Test fun severalPagesOpenedFromTheListOrFromHomeShareOneSnapshot() = runTest {
        val list = list()
        var shown = show(list.feed::watch)
        listOf("a", "b").forEach { name ->
            list.opened(server.uid(name))
            shown.cancelAndJoin()
            val page = detail(name)
            shown = show(page.feed::watch)
            assertEquals(listOf(name), page.page.names)
            shown.cancelAndJoin()
            shown = show(list.feed::watch)
            assertEquals(ApplicationsFocus.Row(server.uid(name)), list.content.focus)
        }
        shown.cancelAndJoin()
        val fromHome = detail("c")
        show(fromHome.feed::watch)
        assertEquals(listOf("c"), fromHome.page.names)
        assertEquals(1, server.reads)
    }

    @Test fun aPageOpenedWithoutASnapshotReadsItOnce() = runTest {
        val page = detail("a")
        show(page.feed::watch)
        assertEquals(listOf("a"), page.page.names)
        assertEquals(1, server.reads)
    }

    @Test fun enteringTheListAndComingBackToAPageLeftOpenReadAgain() = runTest {
        show(list().feed::watch).cancelAndJoin()
        show(list().feed::watch).cancelAndJoin()
        assertEquals(2, server.reads)
        val page = detail("a")
        show(page.feed::watch).cancelAndJoin()
        assertEquals(2, server.reads)
        show(page.feed::watch)
        assertEquals(3, server.reads)
    }

    @Test fun packageAndLiveChangesUpdateRowsWithoutALoadingState() = runTest {
        val list = list()
        val states = mutableListOf<ApplicationsUi>()
        show(list.feed::watch)
        list.focused(ApplicationsFocus.Row(server.uid("b")))
        backgroundScope.launch { list.ui.collect(states::add) }
        server.apps["0-new"] = InstalledApp(1, "0-new")
        server.decide("0-new", ConsentChoice.PERMANENT)
        changes.tryEmit(Unit)
        runCurrent()
        assertEquals(listOf("0-new", "a", "b", "c"), list.content.rows.flatMap { it.names })
        assertEquals(ApplicationsFocus.Row(server.uid("b")), list.content.focus)
        val next = server.uid("c")
        server.apps.remove("b")
        server.observer!!.changed()
        runCurrent()
        assertEquals(ApplicationsFocus.Row(next), list.content.focus)
        assertTrue(states.all { it is ApplicationsUi.Content })
    }

    @Test fun changesArrivingDuringAReadAreMergedIntoOneMore() = runTest {
        val gate = CompletableDeferred<Unit>()
        val io = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T {
                val reads = server.reads
                val value = block()
                if (reads == 0 && server.reads == 1) gate.await()
                return value
            }
        }
        show(list(io).feed::watch)
        repeat(5) { changes.tryEmit(Unit); runCurrent() }
        assertEquals(1, server.reads)
        gate.complete(Unit)
        runCurrent()
        assertEquals(2, server.reads)
    }

    @Test fun aPageClosesWhenItsAppIsGone() = runTest {
        val page = detail("a")
        show(page.feed::watch)
        server.apps.remove("a")
        changes.tryEmit(Unit)
        runCurrent()
        assertEquals(ApplicationDetailUi.Closed, page.ui.value)
    }

    @Test fun packageBroadcastsAreFollowedOnlyWhileAScreenWatches() = runTest {
        val before = shadowOf(application).registeredReceivers.size
        val list = ApplicationsViewModel(feed(changes = packageChanges(application)))
        val shown = show(list.feed::watch)
        assertEquals(before + 1, shadowOf(application).registeredReceivers.size)
        listOf(
            Intent(Intent.ACTION_PACKAGE_ADDED) to 2,
            Intent(Intent.ACTION_PACKAGE_REMOVED).putExtra(Intent.EXTRA_REPLACING, true) to 2,
            Intent(Intent.ACTION_PACKAGE_REPLACED) to 3,
            Intent(Intent.ACTION_PACKAGE_REMOVED) to 4,
            Intent(Intent.ACTION_PACKAGE_CHANGED) to 5,
        ).forEach { (intent, reads) ->
            application.sendBroadcast(intent.setData(Uri.parse("package:a")))
            shadowOf(Looper.getMainLooper()).idle()
            runCurrent()
            assertEquals(intent.action, reads, server.reads)
        }
        shown.cancelAndJoin()
        assertEquals(before, shadowOf(application).registeredReceivers.size)
        assertNull(server.observer)
    }

    @Test fun aFailedReadHidesOldRowsUntilARetrySucceeds() = runTest {
        val list = list()
        show(list.feed::watch)
        server.failing = true
        list.feed.refresh()
        runCurrent()
        assertEquals(ApplicationsUi.Message(ApplicationsMessage.UNAVAILABLE), list.ui.value)
        server.failing = false
        list.feed.refresh()
        runCurrent()
        assertEquals(3, list.content.rows.size)
    }

    @Test fun aStoppedServiceDropsItsEvidenceAndANewOneIsReadAgain() = runTest {
        val list = list()
        show(list.feed::watch)
        servers.value = null
        runCurrent()
        assertEquals(ApplicationsUi.Message(ApplicationsMessage.STOPPED), list.ui.value)
        assertNull(server.observer)
        servers.value = server
        runCurrent()
        assertEquals(3, list.content.rows.size)
        assertNotNull(server.observer)
    }

    @Test fun aDelayedSnapshotOfAReplacedServiceIsNeverShown() = runTest {
        val gate = CompletableDeferred<Unit>()
        val io = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T {
                val reads = server.reads
                val value = block()
                if (reads == 0 && server.reads == 1) gate.await()
                return value
            }
        }
        val list = list(io)
        show(list.feed::watch)
        assertEquals(ApplicationsUi.Message(ApplicationsMessage.LOADING), list.ui.value)
        servers.value = ClientsServer("b").apply { decide("b", ConsentChoice.PERMANENT) }
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf("b"), list.content.rows.flatMap { it.names })
        assertNull(server.observer)
    }

    @Test fun aRefusedWatchHidesOldRowsAndReadsNothingUntilARetry() = runTest {
        val list = list()
        show(list.feed::watch).cancelAndJoin()
        server.rejectingWatch = true
        show(list.feed::watch)
        assertEquals(ApplicationsUi.Message(ApplicationsMessage.UNAVAILABLE), list.ui.value)
        assertEquals(1, server.reads)
        server.rejectingWatch = false
        list.feed.refresh()
        runCurrent()
        assertEquals(3, list.content.rows.size)
        assertEquals(2, server.reads)
        assertNotNull(server.observer)
    }

    @Test fun aWatchWithoutAnswerReadsNothingEvenWhenTheServiceRegisteredIt() = runTest {
        var silent = true
        val list = list(object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T {
                val value = block()
                return if (silent) withTimeout(timeout) { awaitCancellation() } else value
            }
        })
        show(list.feed::watch)
        advanceTimeBy(4_001)
        assertNotNull(server.observer)
        assertEquals(ApplicationsUi.Message(ApplicationsMessage.UNAVAILABLE), list.ui.value)
        assertEquals(0, server.reads)
        silent = false
        list.feed.refresh()
        runCurrent()
        assertEquals(3, list.content.rows.size)
        assertEquals(1, server.reads)
    }

    @Test fun removingAccessClosesThePageAndMovesTheListToTheNextRow() = runTest {
        val list = list()
        var shown = show(list.feed::watch)
        val next = ApplicationsFocus.Row(server.uid("b"))
        list.opened(server.uid("a"))
        shown.cancelAndJoin()
        val page = detail("a")
        shown = show(page.feed::watch)
        page.act(ApplicationAction.REVOKE)
        runCurrent()
        assertEquals(Triple(server.uid("a"), "token-${server.uid("a")}", false), server.actions.single())
        assertEquals(ApplicationDetailUi.Closed, page.ui.value)
        shown.cancelAndJoin()
        show(list.feed::watch)
        assertEquals(next, list.content.focus)
        assertEquals(1, list.content.groups.getValue(ApplicationsFilter.OTHER).size)
    }

    @Test fun anUnfinishedRemovalStaysOnThePageAndCanBeFinished() = runTest {
        val page = detail("a")
        show(page.feed::watch)
        server.act = { _, _ -> server.decide("a", null); error("Cleanup incomplete") }
        page.act(ApplicationAction.REVOKE)
        runCurrent()
        assertEquals(ConnectionCard.REVOKE_INCOMPLETE, page.page.card)
        assertEquals(ApplicationAction.FINISH_REVOKE, page.page.focus)
        server.act = { uid, _ -> server.decisions.removeAll { it.uid == uid } }
        page.act(ApplicationAction.FINISH_REVOKE)
        runCurrent()
        assertEquals(ApplicationDetailUi.Closed, page.ui.value)
    }

    @Test fun aRefusalIsResetOnceAndAFailureKeepsItWithItsAction() = runTest {
        server.decide("a", ConsentChoice.REFUSE)
        val page = detail("a")
        show(page.feed::watch)
        server.act = { _, _ -> error("Storage unavailable") }
        page.act(ApplicationAction.RESET)
        runCurrent()
        assertEquals(R.string.applications_step_reset_failed, page.page.steps.last().text)
        assertEquals(ApplicationAction.RESET, page.page.focus)
        server.act = { uid, reset -> assertTrue(reset); server.decisions.removeAll { it.uid == uid } }
        page.act(ApplicationAction.RESET)
        runCurrent()
        assertEquals(ConnectionCard.NOT_ASKED, page.page.card)
        assertFalse(page.page.refreshing)
    }

    @Test fun aPageThatTakesOverBeforeTheListStopsReadsAnInterruptedSnapshotAgain() = runTest {
        val gated = GatedIo()
        val list = list(gated)
        val listShown = show(list.feed::watch)
        list.opened(server.uid("a"))
        server.decide("a", ConsentChoice.REFUSE)
        gated.holding = true
        changes.tryEmit(Unit)
        runCurrent()
        val page = detail("a")
        gated.holding = false
        show(page.feed::watch)
        server.decide("a", ConsentChoice.UNTIL_STOP)
        val reads = server.reads
        listShown.cancelAndJoin()
        runCurrent()
        assertEquals(reads + 1, server.reads)
        assertEquals(R.string.applications_status_until_stop, page.page.access.text)
        assertFalse((clients.value as ClientsState.Ready).outdated)
    }

    @Test fun aRetryNeverComesBackToRemovingAccess() = runTest {
        val page = detail("a")
        show(page.feed::watch)
        page.focused(ApplicationAction.REVOKE)
        server.failing = true
        page.refresh()
        runCurrent()
        assertEquals(ApplicationDetailUi.Message(ApplicationsMessage.UNAVAILABLE), page.ui.value)
        server.failing = false
        page.refresh()
        runCurrent()
        assertEquals(ApplicationAction.REFRESH, page.page.focus)
    }

    @Test fun aRejectedChangeIsReportedAndTheCurrentAccessIsReadAgain() = runTest {
        listOf(
            Triple(ConsentChoice.PERMANENT, ApplicationAction.REVOKE, R.string.applications_step_revoke_failed),
            Triple(ConsentChoice.REFUSE, ApplicationAction.RESET, R.string.applications_step_reset_failed),
        ).forEach { (choice, action, message) ->
            server.decide("a", choice)
            val page = detail("a")
            val shown = show { page.feed.watch() }
            page.refresh()
            runCurrent()
            val reads = server.reads
            server.act = { _, _ -> false }
            page.act(action)
            runCurrent()
            assertEquals(message, page.page.steps.last().text)
            assertTrue(server.reads > reads)
            shown.cancelAndJoin()
        }
    }

    @Test fun aRemovalWithoutAnswerEndsAtItsDeadlineAndCanBeRetried() = runTest {
        val gated = GatedIo()
        val page = detail("a", gated)
        show(page.feed::watch)
        gated.holding = true
        page.act(ApplicationAction.REVOKE)
        advanceTimeBy(59_999)
        runCurrent()
        assertEquals(R.string.applications_step_revoking, page.page.steps.last().text)
        gated.holding = false
        advanceTimeBy(2)
        runCurrent()
        assertEquals(R.string.applications_step_revoke_failed, page.page.steps.last().text)
        page.act(ApplicationAction.REVOKE)
        runCurrent()
        assertEquals(ApplicationDetailUi.Closed, page.ui.value)
    }

    @Test fun aChosenChipSurvivesAFailedRead() = runTest {
        val list = list()
        show(list.feed::watch)
        list.select(ApplicationsFilter.OTHER)
        server.failing = true
        list.feed.refresh()
        runCurrent()
        assertEquals(ApplicationsUi.Message(ApplicationsMessage.UNAVAILABLE), list.ui.value)
        server.failing = false
        list.feed.refresh()
        runCurrent()
        assertEquals(ApplicationsFilter.OTHER, list.content.filter)
    }

    private class GatedIo : BoundedIo() {
        var holding = false
        override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T =
            if (holding) withTimeout(timeout) { awaitCancellation() } else block()
    }
}
