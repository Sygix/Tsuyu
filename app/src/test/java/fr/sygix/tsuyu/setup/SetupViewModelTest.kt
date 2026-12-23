/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.setup

import androidx.lifecycle.ViewModelStore
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.persistence.ActivationPolicy
import fr.sygix.tsuyu.persistence.FakePersistenceStorage
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.start.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SetupViewModelTest {
    private class Tv(scope: TestScope, authorizedBefore: suspend () -> Boolean) {
        var developer = false
        var debugging = Debugging.DISABLED
        var launches = 0
        var recovered = 0
        var enabled = 0
        var preparationWorks = true
        var startsFail = false
        var answer = CompletableDeferred<Unit>()
        var prepared = CompletableDeferred<Unit>()
        val persistence = MutableStateFlow(PersistenceUi())
        private val server = MutableStateFlow<ITsuyuServer?>(null)
        val coordinator = StartCoordinator(
            object : SystemSettings { override fun read() = developer to debugging },
            object : ServerAccess { override suspend fun alive() = server.value != null },
            object : ServerLauncher {
                override suspend fun launch(progress: (Phase) -> Unit) {
                    launches++
                    progress(Phase.AUTHORIZING)
                    answer.await()
                    progress(Phase.LAUNCHING)
                    server.value = TestServerStub()
                }
            }, direct,
        )
        private val manual = ManualService(coordinator, ActivationPolicy(FakePersistenceStorage()), server, ServerShutdown(direct) { server.value },
            scope.backgroundScope, direct, onPause = {}, onResume = { check(!startsFail) }, report = { if (!startsFail) throw it },
            recovered = { recovered++ })
        val model = SetupViewModel(coordinator, manual, persistence, authorizedBefore) {
            enabled++
            prepared.await()
            persistence.value = PersistenceUi(enabled = preparationWorks, error = !preparationWorks, loading = false)
        }
        val page get() = model.ui.value.page
    }

    private fun setup(authorizedBefore: suspend () -> Boolean = { false }, block: suspend TestScope.(Tv) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            val tv = Tv(this, authorizedBefore)
            store.put("setup", tv.model)
            tv.coordinator.refresh()
            runCurrent()
            block(tv)
        } finally { store.clear(); Dispatchers.resetMain() }
    }

    private fun TestScope.act(tv: Tv, action: SetupAction) { tv.model.act(action); runCurrent() }
    private suspend fun TestScope.returned(tv: Tv) { tv.coordinator.refresh(); runCurrent() }
    private suspend fun TestScope.waiting(tv: Tv) {
        tv.developer = true
        tv.debugging = Debugging.ENABLED
        returned(tv)
        act(tv, SetupAction.BEGIN)
        act(tv, SetupAction.UNDERSTOOD)
        assertEquals(SetupPage.WAITING, tv.page)
    }

    @Test fun aNewTvGoesThroughEveryStepAndEnablesTheRestartOnlyOnRequest() = setup { tv ->
        assertEquals(SetupPage.WELCOME, tv.page)
        act(tv, SetupAction.BEGIN)
        assertEquals(SetupPage.DEVELOPER, tv.page)
        returned(tv)
        assertEquals(SetupPage.DEVELOPER, tv.page)
        tv.developer = true
        returned(tv)
        assertEquals(SetupPage.DEBUGGING to SetupProgress(2, 4), tv.page to tv.model.ui.value.progress)
        tv.debugging = Debugging.ENABLED
        returned(tv)
        assertEquals(SetupPage.HELP to 0, tv.page to tv.launches)
        act(tv, SetupAction.UNDERSTOOD)
        assertEquals(SetupPage.WAITING to 1, tv.page to tv.launches)
        tv.answer.complete(Unit)
        runCurrent()
        assertEquals(SetupPage.READY to 1, tv.page to tv.recovered)
        assertEquals(0, tv.enabled)
        act(tv, SetupAction.ENABLE_RESTART)
        assertEquals(SetupPage.PREPARING_RESTART to 1, tv.page to tv.enabled)
        assertTrue(tv.model.back())
        runCurrent()
        assertEquals(SetupPage.PREPARING_RESTART, tv.page)
        tv.prepared.complete(Unit)
        runCurrent()
        assertEquals(SetupPage.DONE, tv.page)
        assertFalse(tv.model.back())
    }

    @Test fun aKnownTvStartsAsSoonAsDebuggingIsOn() = setup(authorizedBefore = { true }) { tv ->
        tv.developer = true
        returned(tv)
        act(tv, SetupAction.BEGIN)
        assertEquals(SetupPage.DEBUGGING to 0, tv.page to tv.launches)
        tv.debugging = Debugging.ENABLED
        returned(tv)
        assertEquals(1, tv.launches)
        assertTrue(tv.model.ui.value.askedAgain)
    }

    @Test fun cancelAndBackStopTheWaitUntilTheUserAsksAgain() = setup { tv ->
        waiting(tv)
        for (stop in listOf({ tv.model.act(SetupAction.CANCEL) }, { assertTrue(tv.model.back()) })) {
            val launches = tv.launches
            stop()
            runCurrent()
            returned(tv)
            assertEquals(SetupPage.AUTHORIZE_AGAIN to launches, tv.page to tv.launches)
            act(tv, SetupAction.ASK_AGAIN)
            assertEquals(SetupPage.WAITING to launches + 1, tv.page to tv.launches)
        }
        act(tv, SetupAction.ASK_AGAIN)
        assertEquals(SetupPage.WAITING to 4, tv.page to tv.launches)
        assertEquals(0, tv.recovered)
    }

    @Test fun backCancelsAStartRequestedElsewhere() = setup { tv ->
        tv.developer = true
        tv.debugging = Debugging.ENABLED
        returned(tv)
        act(tv, SetupAction.BEGIN)
        assertEquals(SetupPage.HELP, tv.page)
        val elsewhere = launch { tv.coordinator.start() }
        runCurrent()
        assertEquals(SetupPage.WAITING to SetupBack.CANCELS, tv.page to tv.model.ui.value.back)
        assertTrue(tv.model.back())
        runCurrent()
        assertTrue(elsewhere.isCompleted)
        assertEquals(Phase.STOPPED to 1, tv.coordinator.state.value.phase to tv.launches)
    }

    @Test fun showingTheWindowLeavesTheRequestAlone() = setup { tv ->
        waiting(tv)
        act(tv, SetupAction.SHOW_REQUEST)
        assertEquals(SetupPage.WAITING to 1, tv.page to tv.launches)
        tv.answer.complete(Unit)
        runCurrent()
        assertEquals(SetupPage.READY to 1, tv.page to tv.launches)
    }

    @Test fun anUnreadableLedgerCountsAsAFirstAuthorization() = setup(authorizedBefore = { error("Malformed ledger") }) { tv ->
        tv.developer = true
        tv.debugging = Debugging.ENABLED
        returned(tv)
        act(tv, SetupAction.BEGIN)
        assertEquals(SetupPage.HELP to 0, tv.page to tv.launches)
    }

    @Test fun aLedgerThatNeverAnswersDoesNotHoldTheFirstLaunch() = setup(authorizedBefore = { awaitCancellation() }) { tv ->
        tv.developer = true
        tv.debugging = Debugging.ENABLED
        returned(tv)
        act(tv, SetupAction.BEGIN)
        assertEquals(SetupPage.WELCOME, tv.page)
        testScheduler.advanceTimeBy(5_001)
        runCurrent()
        assertEquals(SetupPage.HELP to 0, tv.page to tv.launches)
    }

    @Test fun retryActsWhenTheServiceRunsButItsStartFailed() = setup { tv ->
        tv.developer = true
        tv.debugging = Debugging.ENABLED
        tv.startsFail = true
        val elsewhere = launch { tv.coordinator.start() }
        tv.answer.complete(Unit)
        runCurrent()
        assertTrue(elsewhere.isCompleted)
        act(tv, SetupAction.BEGIN)
        assertEquals(SetupPage.START_FAILED to Phase.RUNNING, tv.page to tv.coordinator.state.value.phase)
        tv.startsFail = false
        act(tv, SetupAction.RETRY)
        assertEquals(SetupPage.READY to 1, tv.page to tv.recovered)
    }

    @Test fun backWalksToTheWelcomeThenLeaves() = setup { tv ->
        waiting(tv)
        val pages = mutableListOf<SetupPage>()
        while (tv.model.back()) { runCurrent(); pages += tv.page }
        assertEquals(listOf(SetupPage.AUTHORIZE_AGAIN, SetupPage.HELP, SetupPage.WELCOME), pages)
        assertEquals(1, tv.launches)
    }

    @Test fun settingsThatCannotOpenAreExplainedAndTheNextReturnResumes() = setup { tv ->
        act(tv, SetupAction.BEGIN)
        tv.model.settingsUnavailable()
        runCurrent()
        assertEquals(SetupPage.SETTINGS_UNAVAILABLE, tv.page)
        returned(tv)
        assertEquals(SetupPage.DEVELOPER, tv.page)
    }

    @Test fun aFailedPreparationKeepsTheServiceAndCanBeRetried() = setup { tv ->
        waiting(tv)
        tv.answer.complete(Unit)
        runCurrent()
        tv.prepared.complete(Unit)
        tv.preparationWorks = false
        act(tv, SetupAction.ENABLE_RESTART)
        assertEquals(SetupPage.RESTART_FAILED to Phase.RUNNING, tv.page to tv.coordinator.state.value.phase)
        tv.preparationWorks = true
        act(tv, SetupAction.RETRY)
        assertEquals(SetupPage.DONE to 2, tv.page to tv.enabled)
    }
}
