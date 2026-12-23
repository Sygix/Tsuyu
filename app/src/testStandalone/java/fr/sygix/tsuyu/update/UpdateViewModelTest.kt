/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import androidx.lifecycle.ViewModelStore
import fr.sygix.tsuyu.start.direct
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateViewModelTest {
    private val release = Release("v0.2.0", "0.2.0", 200099, false, "https://example.org/tsuyu.apk", 4, "b".repeat(64), "https://example.org/v0.2.0")
    private val storage = object : UpdateStorage {
        var saved = UpdateSaved(releases = listOf(release), result = UpdateController.AVAILABLE, checkedAt = 1)
        override suspend fun read() = saved
        override suspend fun update(transform: (UpdateSaved) -> UpdateSaved) = transform(saved).also { saved = it }
    }
    private val directory = kotlin.io.path.createTempDirectory().toFile()
    private val files = object : UpdateFiles {
        override fun file(release: Release) = File(directory, "u.apk")
        override fun download(release: Release, target: File, cancelled: () -> Boolean): UpdateCause? { target.writeBytes(ByteArray(4)); return null }
        override fun verify(release: Release, file: File, installed: Long): UpdateCause? = null
        override fun clean(keep: File?) = Unit
    }
    private var ready = false
    private var running = true
    private val installs = mutableListOf<Release>()
    private val host = object : UpdateHost {
        override val installed = 100099L
        override val installedVersion = "0.1.0"
        override fun boot() = 1
        override fun foreground() = true
        override fun online() = true
        override suspend fun running() = running
        override suspend fun prepared() = ready
        override suspend fun idle() = true
        override suspend fun install(file: File, release: Release, permit: suspend (suspend () -> Boolean) -> Boolean): UpdateCause? =
            if (permit { installs += release; true }) null else UpdateCause.SERVICE
        override fun schedule(auto: Boolean) = Unit
        override fun recheck(delayMs: Long) = Unit
    }

    @Test fun unpreparedUpdateOpensPreparationAndContinuesOnlyAfterAReadyOutcome() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        val work = CoroutineScope(StandardTestDispatcher(testScheduler))
        try {
            val updates = UpdateController(storage, { Fetch.Found(listOf(release)) }, files, host, { 10L }, direct)
            updates.load()
            val model = UpdateViewModel(updates, MutableStateFlow(true), { host.prepared() }, work)
            store.put("updates", model)
            val opened = async { model.preparation.first() }
            model.act(UpdateAction.INSTALL)
            advanceUntilIdle()
            opened.await()
            assertTrue(installs.isEmpty())
            model.resumed()
            advanceUntilIdle()
            assertTrue(installs.isEmpty())
            assertEquals(UpdateAction.INSTALL, model.ui.value.actions.first())
            model.act(UpdateAction.AUTO)
            advanceUntilIdle()
            assertFalse(storage.saved.auto)
            ready = true
            model.resumed()
            advanceUntilIdle()
            assertTrue(storage.saved.auto)
            model.act(UpdateAction.INSTALL)
            advanceUntilIdle()
            assertEquals(listOf(release), installs)
            model.act(UpdateAction.AUTO)
            advanceUntilIdle()
            assertFalse(storage.saved.auto)
        } finally { store.clear(); work.cancel(); Dispatchers.resetMain() }
    }

    @Test fun aBlockedAutomaticUpdateIsCheckedAgainOnReturn() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val store = ViewModelStore()
        try {
            storage.saved = storage.saved.copy(auto = true)
            val updates = UpdateController(storage, { Fetch.Found(listOf(release)) }, files, host, { 10L }, direct)
            updates.load()
            running = false
            updates.automatic()
            val connected = MutableStateFlow(false)
            val model = UpdateViewModel(updates, connected, { host.prepared() }, backgroundScope, refresh = { connected.value = running })
            store.put("updates", model)
            suspend fun returned(): UpdateCard { model.watch(); advanceUntilIdle(); return model.ui.value.card }
            assertEquals(UpdateCard.NEEDS_SERVICE, returned())
            running = true
            assertEquals(UpdateCard.NEEDS_STARTUP, returned())
            assertEquals(listOf(UpdateAction.OPEN_STARTUP, UpdateAction.CHECK), model.ui.value.actions)
            ready = true
            assertEquals(UpdateCard.AVAILABLE, returned())
            assertEquals(listOf(UpdateAction.INSTALL, UpdateAction.CHECK), model.ui.value.actions)
            assertEquals(UpdateController.AVAILABLE, storage.saved.result)
            assertTrue(storage.saved.auto)
            assertTrue(installs.isEmpty())
            storage.saved = storage.saved.copy(result = "NETWORK")
            returned()
            assertEquals("NETWORK", storage.saved.result)
        } finally { store.clear(); Dispatchers.resetMain() }
    }
}
