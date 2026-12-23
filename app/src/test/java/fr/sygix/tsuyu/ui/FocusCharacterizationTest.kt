/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import android.content.Context
import android.os.Bundle
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.diagnostics.DiagnosticsPresentation
import fr.sygix.tsuyu.diagnostics.DiagnosticsUi
import fr.sygix.tsuyu.diagnostics.DiagnosticsViewModel
import fr.sygix.tsuyu.ipc.ClientDiagnostic
import fr.sygix.tsuyu.ipc.DiagnosticAttachment
import fr.sygix.tsuyu.ipc.DiagnosticConsent
import fr.sygix.tsuyu.ipc.DiagnosticDelivery
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsSnapshot
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.persistence.PersistenceViewModel
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartState
import fr.sygix.tsuyu.start.TestServerStub
import fr.sygix.tsuyu.start.direct
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FocusCharacterizationTest {
    private val store = ViewModelStore()

    @Before fun setMain() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun resetMain() {
        store.clear()
        Dispatchers.resetMain()
    }

    @Test fun homeKeepsAPresentControlAndOtherwiseTakesTheFirstOne() {
        fun focus(wanted: String, phase: Phase = Phase.STOPPED, caller: String? = null, updates: Boolean = true) =
            HomeViewModel.present(StartState(phase), Screen.HOME, wanted, caller, updates).focus
        assertEquals("action-main", focus("action-main"))
        assertEquals("action-discovery", focus("action-discovery"))
        assertEquals("action-language", focus("action-language"))
        assertEquals("action-updates", focus("action-updates"))
        assertEquals("action-main", focus("action-updates", updates = false))
        assertEquals("action-main", focus("action-stop", Phase.RUNNING))
        assertEquals("action-return", focus("action-stop", Phase.RUNNING, caller = "Client"))
        assertEquals("action-cancel", focus("action-main", Phase.AUTHORIZING))
        assertEquals("action-main", focus("unknown"))
    }

    @Test fun persistenceKeepsAPresentControlAndOtherwiseTakesTheFirstOne() {
        fun focus(wanted: String?, enabled: Boolean = true, paused: Boolean = false, phase: Phase = Phase.STOPPED) =
            PersistenceViewModel.present(PersistenceUi(loading = false, enabled = enabled), false, wanted, StartState(phase), paused).focus
        assertEquals("persistence-disable", focus("persistence-disable"))
        assertEquals("persistence-back", focus("persistence-back"))
        assertEquals("persistence-enable", focus("persistence-disable", enabled = false))
        assertEquals("persistence-enable", focus("persistence-renew"))
        assertEquals("persistence-resume-home", focus("persistence-expiry", paused = true))
        assertEquals("persistence-cancel", focus("persistence-back", phase = Phase.AUTHORIZING))
        assertEquals("persistence-enable", focus("unknown"))
        assertEquals("persistence-enable", focus(null))
    }

    @Test fun diagnosticsTakesTheFirstRowForAnUnknownOneAndKeepsItsActions() {
        assertEquals("a", diagnostics("unknown", listOf("a", "b"), listOf("a", "b")))
        assertEquals("c", diagnostics("unknown", listOf("a"), listOf("c", "d")))
        assertEquals(DiagnosticsUi.REFRESH, diagnostics("b", listOf("a", "b", "c"), emptyList()))
        assertEquals(DiagnosticsUi.REFRESH, diagnostics("b", listOf("a", "b"), listOf("c", "d")))
        assertEquals(DiagnosticsUi.REFRESH, diagnostics("unknown", listOf("a"), emptyList()))
        assertEquals("a", diagnostics(null, emptyList(), listOf("a", "b")))
        assertEquals(DiagnosticsUi.REFRESH, diagnostics(null, emptyList(), emptyList()))
        for (action in listOf(DiagnosticsUi.REFRESH, DiagnosticsUi.BACK)) {
            assertEquals("$action, one app removed", action, diagnostics(action, listOf("a", "b"), listOf("b")))
            assertEquals("$action, last app removed", action, diagnostics(action, listOf("a"), emptyList()))
            assertEquals("$action, first app added", action, diagnostics(action, emptyList(), listOf("a")))
        }
    }

    private fun diagnostics(wanted: String?, before: List<String>, after: List<String>): String? {
        var result: String? = null
        runTest {
            var ids = before
            val server = object : TestServerStub() {
                override fun getClientDiagnostics(): ITsuyuDiagnosticsSnapshot {
                    val rows = ids
                    return object : ITsuyuDiagnosticsSnapshot.Stub() {
                        override fun getPage(offset: Int) = Bundle().apply {
                            putInt("total", rows.size)
                            rows.getOrNull(offset)?.let {
                                putBundle("0", ClientDiagnostic(it, it, DiagnosticDelivery.UNKNOWN, DiagnosticAttachment.UNCONFIRMED, DiagnosticConsent.ALLOWED).toBundle())
                            }
                        }
                    }
                }
            }
            val model = DiagnosticsViewModel(MutableStateFlow<ITsuyuServer?>(server), { it }, direct)
            val shown = launch { model.observe() }
            runCurrent()
            assertEquals(before, model.ui.value.apps.map { it.id })
            if (wanted != null) model.focused(wanted)
            ids = after
            model.refresh()
            runCurrent()
            val ui = model.ui.value
            assertEquals(after, ui.apps.map { it.id })
            val visible = if (ui.focus == DiagnosticsUi.BACK && after.isNotEmpty()) after.first() else ui.focus
            assertEquals(visible, DiagnosticsPresentation.from(ui).initialFocus)
            result = ui.focus
            shown.cancelAndJoin()
        }
        return result
    }
}
