/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import android.os.Bundle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import fr.sygix.tsuyu.persistence.FakePersistenceStorage
import fr.sygix.tsuyu.persistence.KeyRefreshOutcome
import fr.sygix.tsuyu.persistence.PersistenceController
import fr.sygix.tsuyu.persistence.StoredPersistence
import fr.sygix.tsuyu.start.Debugging
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.ServerAccess
import fr.sygix.tsuyu.start.ServerLauncher
import fr.sygix.tsuyu.start.StartCoordinator
import fr.sygix.tsuyu.start.SystemSettings
import fr.sygix.tsuyu.start.TestServerStub
import fr.sygix.tsuyu.start.direct
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
class StartupViewModelTest {
    private class Storage : FakePersistenceStorage() {
        var fails = false
        var reads = CompletableDeferred(Unit)
        override suspend fun read(): StoredPersistence { reads.await(); check(!fails); return super.read() }
    }

    private val storage = Storage()
    private val models = ViewModelStore()
    private var running = false
    private var launches = 0
    private var waiting = 0
    private var renewals = 0
    private var expiry = 604_800_000L
    private var removals = 0
    private val answer = CompletableDeferred<Unit>()
    private val server = object : TestServerStub() {
        override fun preparePersistence() = Bundle().apply { putString("uid", "READY"); putString("package", "READY"); putBoolean("schedulable", true) }
        override fun getPersistence() = preparePersistence().apply { putLong("expiry", expiry) }
        override fun disableKeyExpiry(): Bundle { removals++; expiry = 0; return getPersistence() }
    }
    private val coordinator = StartCoordinator(
        object : SystemSettings { override fun read() = true to Debugging.ENABLED },
        object : ServerAccess { override suspend fun alive() = running },
        object : ServerLauncher {
            override suspend fun launch(progress: (Phase) -> Unit) {
                launches++
                waiting++
                try { progress(Phase.AUTHORIZING); answer.await(); running = true } finally { waiting-- }
            }
        }, direct,
    )
    private val controller = PersistenceController(storage, coordinator, { server.takeIf { running } }, direct, renewKey = { awaiting ->
        renewals++
        awaiting()
        awaitCancellation()
    })

    private fun <T : ViewModel> screen(create: (PersistenceController) -> T, test: suspend TestScope.(T) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            controller.refresh()
            test(create(controller).also { models.put("model", it); runCurrent() })
        } finally { models.clear(); Dispatchers.resetMain() }
    }

    @Test fun aDoublePressEnablesOnceAndCancelLeavesNoFailure() = screen(::StartupViewModel) { model ->
        repeat(2) { model.act(StartupAction.ENABLE) }
        runCurrent()
        assertEquals(StartupCard.ASKING, model.ui.value.card)
        model.act(StartupAction.CANCEL)
        runCurrent()
        assertEquals(StartupCard.OFF, model.ui.value.card)
        assertEquals(1 to 0, launches to waiting)
        assertFalse(storage.value.enabled)
    }

    @Test fun aSecondPressBehindAPendingRefreshIsNotQueued() = screen(::StartupViewModel) { model ->
        storage.reads = CompletableDeferred()
        launch { model.watch() }
        runCurrent()
        repeat(2) { model.act(StartupAction.ENABLE) }
        runCurrent()
        storage.reads.complete(Unit)
        answer.complete(Unit)
        runCurrent()
        assertEquals(StartupCard.ON, model.ui.value.card)
        assertEquals(1, launches)
        model.act(StartupAction.DISABLE)
        runCurrent()
        assertEquals(StartupCard.OFF, model.ui.value.card)
    }

    @Test fun askingAgainKeepsOneRequestAndCancelStopsTheLast() = screen(::StartupViewModel) { model ->
        model.act(StartupAction.ENABLE)
        runCurrent()
        repeat(2) { model.act(StartupAction.ASK_AGAIN) }
        runCurrent()
        assertEquals(StartupCard.ASKING, model.ui.value.card)
        assertEquals(1, waiting)
        model.act(StartupAction.ASK_AGAIN)
        runCurrent()
        assertEquals(1, waiting)
        model.act(StartupAction.CANCEL)
        runCurrent()
        assertEquals(StartupCard.OFF, model.ui.value.card)
        assertEquals(0, waiting)
        model.act(StartupAction.ENABLE)
        answer.complete(Unit)
        runCurrent()
        assertEquals(StartupCard.ON, model.ui.value.card)
        assertTrue(storage.value.enabled)
    }

    @Test fun aRenewalRunsOnceAndCancelKeepsItsWarning() {
        running = true
        storage.value = StoredPersistence(enabled = true, keyRefresh = KeyRefreshOutcome.AUTHORIZATION_REQUIRED)
        screen(::StartupViewModel) { model ->
            repeat(2) { model.act(StartupAction.RENEW) }
            runCurrent()
            assertEquals(StartupCard.ASKING, model.ui.value.card)
            assertEquals(1, renewals)
            model.act(StartupAction.CANCEL)
            runCurrent()
            assertEquals(StartupCard.REQUIRED, model.ui.value.card)
            assertEquals(1, renewals)
        }
    }

    @Test fun aFailedReadOffersARefreshThatNeverTurnsStartupOn() = screen(::StartupViewModel) { model ->
        storage.fails = true
        model.watch()
        runCurrent()
        assertEquals(StartupCard.UNREAD, model.ui.value.card)
        assertEquals(StartupAction.REFRESH, model.ui.value.focus)
        storage.fails = false
        model.act(StartupAction.REFRESH)
        runCurrent()
        assertEquals(StartupCard.OFF, model.ui.value.card)
        assertEquals(0, launches)
        assertFalse(storage.value.enabled)
    }

    @Test fun theExpiryIsRemovedOnceAndReadAgainAfterAFailure() {
        running = true
        screen(::ExpiryViewModel) { model ->
            assertEquals(ExpiryCard.CHOOSE, model.ui.value.card)
            storage.reads = CompletableDeferred()
            launch { model.watch() }
            runCurrent()
            repeat(2) { model.act(ExpiryAction.REMOVE) }
            runCurrent()
            storage.reads.complete(Unit)
            runCurrent()
            assertEquals(ExpiryCard.OFF, model.ui.value.card)
            assertEquals(1, removals)
            storage.fails = true
            model.act(ExpiryAction.REFRESH)
            runCurrent()
            assertEquals(ExpiryCard.UNVERIFIED, model.ui.value.card)
            storage.fails = false
            repeat(2) { model.act(ExpiryAction.REFRESH) }
            runCurrent()
            assertEquals(ExpiryCard.OFF, model.ui.value.card)
        }
    }
}
