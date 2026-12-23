/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.home

import androidx.lifecycle.ViewModelStore
import fr.sygix.tsuyu.LostSetting
import fr.sygix.tsuyu.start.Debugging
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.persistence.StoredPersistence
import fr.sygix.tsuyu.setup.SetupAction
import fr.sygix.tsuyu.setup.SetupViewModel
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.ui.theme.MascotMove
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeViewModelTest {
    private fun home(test: suspend TestScope.(HomeFixture, HomeViewModel) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            val fixture = HomeFixture(backgroundScope)
            val model = fixture.home().also { store.put("home", it) }
            model.resume()
            runCurrent()
            test(fixture, model)
        } finally {
            store.clear()
            Dispatchers.resetMain()
        }
    }

    @Test fun startingReportsTheRecoveryOnlyOnceItIsVerified() = home { fixture, model ->
        fixture.answered = false
        model.act(HeroAction.START)
        runCurrent()
        assertEquals(HomeHero.WAITING_FOR_ANDROID, model.ui.value.hero)
        assertEquals(0, fixture.recovered)
        fixture.answered = true
        model.act(HeroAction.ASK_AGAIN)
        runCurrent()
        assertEquals(2, fixture.launches)
        assertEquals(1, fixture.recovered)
        assertEquals(Phase.RUNNING, fixture.coordinator.state.value.phase)
    }

    @Test fun theMascotReactsToAStartOnlyOnceItEnds() = home { fixture, model ->
        fixture.answered = false
        model.act(HeroAction.START)
        runCurrent()
        assertEquals(HomeHero.WAITING_FOR_ANDROID, model.ui.value.hero)
        assertNull(model.ui.value.cue)
        fixture.answer.complete(Unit)
        runCurrent()
        assertEquals(HomeHero.RUNNING, model.ui.value.hero)
        val cue = model.ui.value.cue
        assertEquals(MascotMove.Rejoice, cue?.move)
        model.caller("Client")
        runCurrent()
        assertSame(cue, model.ui.value.cue)
    }

    @Test fun cancellingEndsEvenAWaitStartedElsewhere() = home { fixture, model ->
        fixture.answered = false
        val automatic = backgroundScope.launch { fixture.coordinator.start() }
        runCurrent()
        assertEquals(HomeHero.WAITING_FOR_ANDROID, model.ui.value.hero)
        model.act(HeroAction.CANCEL)
        runCurrent()
        assertTrue(automatic.isCompleted)
        assertEquals(HomeHero.STOPPED, model.ui.value.hero)
    }

    @Test fun leavingCancelsOnlyAStartAskedFromHome() = home { fixture, model ->
        fixture.answered = false
        val automatic = backgroundScope.launch { fixture.coordinator.start() }
        runCurrent()
        model.cancelPending()
        runCurrent()
        assertFalse(automatic.isCompleted)
        model.act(HeroAction.ASK_AGAIN)
        runCurrent()
        model.cancelPending()
        runCurrent()
        assertEquals(HomeHero.STOPPED, model.ui.value.hero)
    }

    @Test fun startWithoutDebuggingOpensTheSettingsAndGoesOnAfterwards() = home { fixture, model ->
        askForDebugging(fixture, model)
        fixture.debugging = Debugging.ENABLED
        model.resume()
        runCurrent()
        assertEquals(1, fixture.launches)
    }

    @Test fun comingBackWithoutDebuggingForgetsTheStart() = home { fixture, model ->
        askForDebugging(fixture, model)
        model.resume()
        runCurrent()
        fixture.debugging = Debugging.ENABLED
        model.resume()
        runCurrent()
        assertEquals(HomeHero.STOPPED, model.ui.value.hero)
        assertEquals(0, fixture.launches)
    }

    @Test fun aSecondReturnOrACancelBeforeTheCheckEndsNeverStarts() = home { fixture, model ->
        askForDebugging(fixture, model)
        model.resume()
        fixture.debugging = Debugging.ENABLED
        model.cancelPending()
        model.resume()
        runCurrent()
        assertEquals(HomeHero.STOPPED, model.ui.value.hero)
        assertEquals(0, fixture.launches)
    }

    private suspend fun TestScope.askForDebugging(fixture: HomeFixture, model: HomeViewModel) {
        fixture.debugging = Debugging.DISABLED
        model.resume()
        runCurrent()
        assertEquals(HomeHero.NO_DEBUGGING, model.ui.value.hero)
        model.act(HeroAction.START)
        assertFalse(model.openSettings.first())
    }

    @Test fun onlyAConfirmedStopReachesTheService() = home { fixture, model ->
        fixture.server.value = fixture.live
        model.resume()
        model.askToStop()
        runCurrent()
        assertTrue(model.ui.value.confirmingStop)
        model.keepRunning()
        model.stop()
        runCurrent()
        assertFalse(model.ui.value.confirmingStop)
        assertEquals(0, fixture.stopped)
        model.askToStop()
        model.stop()
        runCurrent()
        assertEquals(1, fixture.stopped)
    }

    @Test fun leavingForgetsExactlyTheNoticesThatWereShown() = home { fixture, model ->
        fixture.updates.value = HomeUpdates(installed = "0.9.0")
        model.left()
        fixture.lost.value = setOf(LostSetting.SOURCES)
        runCurrent()
        model.shown(model.ui.value.notice!!)
        fixture.lost.value += LostSetting.STARTUP
        model.left()
        model.left()
        assertEquals(listOf(setOf(LostSetting.SOURCES)), fixture.clearedLosses)
        assertEquals(0, fixture.clearedUpdates)
        fixture.lost.value = emptySet()
        runCurrent()
        model.shown(model.ui.value.notice!!)
        model.left()
        assertEquals(1, fixture.clearedLosses.size)
        assertEquals(1, fixture.clearedUpdates)
    }

    @Test fun comingBackFromAnAppDoesNotReadTheListAgain() = home { fixture, model ->
        fixture.server.value = fixture.live
        backgroundScope.launch { model.watch() }.also { runCurrent() }.cancel()
        runCurrent()
        assertEquals(1, fixture.reads)
        model.opened()
        backgroundScope.launch { model.watch() }.also { runCurrent() }.cancel()
        runCurrent()
        assertEquals(1, fixture.reads)
        backgroundScope.launch { model.watch() }
        runCurrent()
        assertEquals(2, fixture.reads)
    }

    @Test fun theAssistantEndsTheFirstLaunchForGood() = home { fixture, _ ->
        val record = MutableStateFlow(StoredPersistence())
        val model = fixture.home(record)
        val setup = SetupViewModel(fixture.coordinator, fixture.manual, MutableStateFlow(PersistenceUi()), { false }, {
            fixture.storage.value = record.value
            fixture.storage.recovered()
            record.value = fixture.storage.value
        }, {})
        runCurrent()
        assertEquals(HomeHero.CONFIGURE, model.ui.value.hero)
        setup.act(SetupAction.BEGIN)
        runCurrent()
        setup.act(SetupAction.UNDERSTOOD)
        runCurrent()
        assertEquals(1, fixture.launches)
        assertEquals(HomeHero.RUNNING, model.ui.value.hero)
        fixture.server.value = null
        model.died()
        runCurrent()
        assertEquals(HomeHero.STOPPED, model.ui.value.hero)
    }

    @Test fun checkingTheStateReadsAnUnreadableStartupRecordAgain() = home { fixture, _ ->
        var readable = false
        val model = fixture.home(saved = { if (readable) StoredPersistence(enabled = true) else throw IOException("unreadable") })
        model.resume()
        runCurrent()
        assertEquals(HomeHero.CHECKING, model.ui.value.hero)
        assertEquals(HeroAction.REFRESH, model.ui.value.action)
        readable = true
        model.act(HeroAction.REFRESH)
        runCurrent()
        assertEquals(HomeHero.STOPPED, model.ui.value.hero)
    }
}
