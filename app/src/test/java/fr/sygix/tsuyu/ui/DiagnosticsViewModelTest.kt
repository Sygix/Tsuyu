/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import android.os.Bundle
import fr.sygix.tsuyu.diagnostics.DiagnosticAction
import fr.sygix.tsuyu.diagnostics.DiagnosticsEvent
import fr.sygix.tsuyu.diagnostics.DiagnosticsStatus
import fr.sygix.tsuyu.diagnostics.DiagnosticsPresentation
import fr.sygix.tsuyu.diagnostics.DiagnosticsUi
import fr.sygix.tsuyu.diagnostics.DiagnosticsViewModel
import fr.sygix.tsuyu.diagnostics.DiagnosticsWatch
import fr.sygix.tsuyu.ipc.ClientDiagnostic
import fr.sygix.tsuyu.ipc.DiagnosticAttachment
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.DiagnosticDelivery
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsObserver
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsSnapshot
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.start.TestServerStub
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DiagnosticsViewModelTest {
    private val direct = object : BoundedIo() {
        override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T = block()
    }

    @Test fun liveChangesDropRemovedDetailsAndRestoreNextThenPreviousRow() = runTest {
        val service = Service("a", "b", "c")
        val source = MutableStateFlow<ITsuyuServer?>(service)
        val model = DiagnosticsViewModel(source, { it }, direct)
        val shown = backgroundScope.launch { model.observe() }
        runCurrent()
        assertEquals("a", model.ui.value.focus)
        model.open("b")
        assertEquals("b", model.ui.value.selected?.id)
        assertEquals(DiagnosticsUi.RECOVERY, model.ui.value.focus)
        service.apps = listOf(app("a"), app("c"))
        service.observer?.changed()
        runCurrent()
        assertNull(model.ui.value.selected)
        assertEquals("c", model.ui.value.focus)
        model.focused("c")
        service.apps = listOf(app("a"))
        model.refresh()
        runCurrent()
        assertEquals("a", model.ui.value.focus)
        shown.cancelAndJoin()
        assertNull(service.observer)
    }

    @Test fun startAccessAndLeavingAreEventsWhileDetailsCloseFirst() = runTest {
        val model = DiagnosticsViewModel(MutableStateFlow(Service("a")), { it }, direct)
        val events = mutableListOf<DiagnosticsEvent>()
        backgroundScope.launch { model.events.collect(events::add) }
        backgroundScope.launch { model.observe() }
        runCurrent()
        model.act(DiagnosticAction.OPEN, "a")
        assertEquals("a", model.ui.value.selected?.id)
        model.act(DiagnosticAction.ACCESS); runCurrent()
        assertEquals(listOf(DiagnosticsEvent.ACCESS), events)
        model.act(DiagnosticAction.BACK); runCurrent()
        assertNull(model.ui.value.selected)
        assertEquals(listOf(DiagnosticsEvent.ACCESS), events)
        model.act(DiagnosticAction.REFRESH)
        assertTrue(model.ui.value.refreshing)
        model.act(DiagnosticAction.BACK)
        model.act(DiagnosticAction.START); runCurrent()
        assertEquals(listOf(DiagnosticsEvent.ACCESS, DiagnosticsEvent.CLOSE, DiagnosticsEvent.START_RECOVERY), events)
    }

    @Test fun snapshotsDoNotSurviveFailureDeathOrReturnFromAnotherScreen() = runTest {
        val service = Service("a")
        val source = MutableStateFlow<ITsuyuServer?>(service)
        val model = DiagnosticsViewModel(source, { it }, direct)
        var shown = backgroundScope.launch { model.observe() }
        runCurrent()
        assertEquals(listOf("a"), model.ui.value.apps.map { it.id })
        model.open("a")
        service.fail = true
        model.refresh()
        runCurrent()
        assertEquals(DiagnosticsStatus.UNAVAILABLE, model.ui.value.status)
        assertTrue(model.ui.value.apps.isEmpty())
        assertFalse(model.back())
        service.fail = false
        source.value = null
        runCurrent()
        assertEquals(DiagnosticsStatus.STOPPED, model.ui.value.status)
        assertFalse(model.back())
        assertNull(service.observer)

        val replacement = Service("b")
        source.value = replacement
        runCurrent()
        assertEquals(listOf("b"), model.ui.value.apps.map { it.id })
        model.open("b")
        model.focused(DiagnosticsUi.RECOVERY)
        shown.cancelAndJoin()
        replacement.apps = listOf(app("b", DiagnosticConsent.UNDECIDED))
        shown = backgroundScope.launch { model.observe() }
        runCurrent()
        assertEquals("b", model.ui.value.selected?.id)
        assertEquals(DiagnosticsUi.BACK, model.ui.value.focus)
        assertTrue(model.back())
        assertEquals("b", model.ui.value.focus)
        shown.cancelAndJoin()
    }

    @Test fun delayedSnapshotCannotPublishAfterServiceReplacement() = runTest {
        val previous = Service("outdated")
        val replacement = Service("current")
        val source = MutableStateFlow<ITsuyuServer?>(previous)
        val delayed = CompletableDeferred<Unit>()
        var calls = 0
        val io = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T {
                val value = block()
                if (++calls == 2) withTimeout(timeout) { delayed.await() }
                return value
            }
        }
        val model = DiagnosticsViewModel(source, { it }, io)
        val shown = backgroundScope.launch { model.observe() }
        runCurrent()
        assertEquals(DiagnosticsStatus.LOADING, model.ui.value.status)
        source.value = replacement
        runCurrent()
        delayed.complete(Unit)
        runCurrent()
        assertEquals(listOf("current"), model.ui.value.apps.map { it.id })
        assertNull(previous.observer)
        shown.cancelAndJoin()
    }

    @Test fun refusedWatchHidesEvidenceAndRefreshRetriesWithFocusOnTheRemainingApp() = runTest {
        val service = Service("a", "removed", "z")
        val source = MutableStateFlow<ITsuyuServer?>(service)
        val model = DiagnosticsViewModel(source, { it }, direct)
        var shown = backgroundScope.launch { model.observe() }
        runCurrent()
        model.open("removed")
        shown.cancelAndJoin()

        service.rejectWatch = true
        shown = backgroundScope.launch { model.observe() }
        runCurrent()
        assertEquals(DiagnosticsStatus.UNAVAILABLE, model.ui.value.status)
        assertEquals(DiagnosticsUi.REFRESH, DiagnosticsPresentation.from(model.ui.value).initialFocus)
        assertNull(model.ui.value.selected)
        assertTrue(model.ui.value.apps.isEmpty())
        assertEquals(1, service.reads)

        service.apps = listOf(app("a"), app("z"))
        service.rejectWatch = false
        model.refresh()
        runCurrent()
        assertEquals(listOf("a", "z"), model.ui.value.apps.map { it.id })
        assertNull(model.ui.value.selected)
        assertEquals("z", model.ui.value.focus)
        assertNotNull(service.observer)
        shown.cancelAndJoin()
    }

    @Test fun timedOutWatchDoesNotReadEvenIfRemoteRegistrationAlreadySucceeded() = runTest {
        val service = Service("old")
        var calls = 0
        val io = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T {
                val value = block()
                if (++calls == 1) withTimeout(timeout) { CompletableDeferred<Unit>().await() }
                return value
            }
        }
        val model = DiagnosticsViewModel(MutableStateFlow<ITsuyuServer?>(service), { it }, io)
        val shown = backgroundScope.launch { model.observe() }
        advanceTimeBy(2_001)
        assertEquals(DiagnosticsStatus.UNAVAILABLE, model.ui.value.status)
        assertEquals(0, service.reads)
        service.apps = listOf(app("new"))
        model.refresh()
        runCurrent()
        assertEquals(DiagnosticsStatus.READY, model.ui.value.status)
        assertEquals("new", model.ui.value.focus)
        assertEquals(1, service.reads)
        shown.cancelAndJoin()
    }

    @Test fun uninstallDuringTheSameBinderReadHidesOldRowsAndDiscardsTheOvertakenResult() = runTest {
        val service = Service("removed")
        val source = MutableStateFlow<ITsuyuServer?>(service)
        val outdated = CompletableDeferred<Unit>()
        val fresh = CompletableDeferred<Unit>()
        var calls = 0
        val io = object : BoundedIo() {
            override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T {
                val value = block()
                when (++calls) {
                    3 -> outdated.await()
                    4 -> fresh.await()
                }
                return value
            }
        }
        val model = DiagnosticsViewModel(source, { it }, io)
        val shown = backgroundScope.launch { model.observe() }
        runCurrent()
        model.open("removed")
        model.refresh()
        runCurrent()
        service.apps = emptyList()
        service.observer?.changed()
        runCurrent()
        assertEquals(DiagnosticsStatus.LOADING, model.ui.value.status)
        assertNull(model.ui.value.selected)
        assertTrue(model.ui.value.apps.isEmpty())

        outdated.complete(Unit)
        runCurrent()
        assertEquals(DiagnosticsStatus.LOADING, model.ui.value.status)
        assertTrue(model.ui.value.apps.isEmpty())
        fresh.complete(Unit)
        runCurrent()
        assertEquals(DiagnosticsStatus.READY, model.ui.value.status)
        assertTrue(model.ui.value.apps.isEmpty())
        assertNull(model.ui.value.selected)
        shown.cancelAndJoin()
    }

    @Test fun aRegistrationThatFinishesAfterUnregisterDoesNotKeepAClosedScreenWatching() {
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val registered = AtomicBoolean()
        val service = object : TestServerStub() {
            override fun getUid() = 2000
            override fun isReady() = true
            override fun exit() = Unit
            override fun watchClientDiagnostics(observer: ITsuyuDiagnosticsObserver, watch: Boolean) {
                if (watch) {
                    started.countDown()
                    check(finish.await(3, TimeUnit.SECONDS))
                }
                registered.set(watch)
            }
        }
        val observer = object : ITsuyuDiagnosticsObserver.Stub() { override fun changed() = Unit }
        val watch = DiagnosticsWatch(service, observer)
        val executor = Executors.newSingleThreadExecutor()
        try {
            val registration = executor.submit(watch::register)
            assertTrue(started.await(3, TimeUnit.SECONDS))
            watch.close()
            watch.unregister()
            finish.countDown()
            registration.get(3, TimeUnit.SECONDS)
            assertFalse(registered.get())
        } finally {
            finish.countDown()
            executor.shutdownNow()
        }
    }

    private class Service(vararg names: String) : TestServerStub() {
        var apps = names.map { app(it) }
        var fail = false
        var rejectWatch = false
        var reads = 0
        var observer: ITsuyuDiagnosticsObserver? = null
        override fun getUid() = 2000
        override fun isReady() = true
        override fun exit() = error("Diagnostics must not stop the service")
        override fun watchClientDiagnostics(observer: ITsuyuDiagnosticsObserver, watch: Boolean) {
            check(!watch || !rejectWatch) { "Observer refused" }
            this.observer = observer.takeIf { watch }
        }
        override fun getClientDiagnostics(): ITsuyuDiagnosticsSnapshot {
            reads++
            check(!fail) { "Snapshot expired" }
            val rows = apps
            return object : ITsuyuDiagnosticsSnapshot.Stub() {
                override fun getPage(offset: Int) = Bundle().apply {
                    putInt("total", rows.size)
                    rows.getOrNull(offset)?.let { putBundle("0", it.toBundle()) }
                }
            }
        }
    }

    companion object {
        private fun app(id: String, consent: DiagnosticConsent = DiagnosticConsent.REFUSED) =
            ClientDiagnostic(id, id, DiagnosticDelivery.UNKNOWN, DiagnosticAttachment.UNCONFIRMED, consent)
    }
}
