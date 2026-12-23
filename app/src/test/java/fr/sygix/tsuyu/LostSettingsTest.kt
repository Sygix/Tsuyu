/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import fr.sygix.tsuyu.LostSetting.AUTHORIZATIONS
import fr.sygix.tsuyu.LostSetting.SOURCES
import fr.sygix.tsuyu.LostSetting.STARTUP
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class LostSettingsTest {
    private open class Store(content: Preferences) : DataStore<Preferences> {
        private val value = MutableStateFlow(content)
        override val data: Flow<Preferences> = value
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences) = transform(value.value).also { value.value = it }
    }

    private val damaged = preferencesOf(lostKey to true)
    private val reported = mutableListOf<Throwable>()

    private fun lostSettings(authorizations: DataStore<Preferences>, startup: DataStore<Preferences>, sources: DataStore<Preferences>) =
        LostSettings(mapOf(
            AUTHORIZATIONS to LossMarker(authorizations), STARTUP to LossMarker(startup), SOURCES to LossMarker(sources),
        ), reported::add)

    @Test fun onlyTheClearedSettingsStopBeingLost() = runTest {
        val settings = lostSettings(Store(damaged), Store(emptyPreferences()), Store(damaged))
        var lost = emptySet<LostSetting>()
        settings.lost.onEach { lost = it }.launchIn(backgroundScope)
        runCurrent()
        assertEquals(setOf(AUTHORIZATIONS, SOURCES), lost)
        settings.clear(setOf(AUTHORIZATIONS))
        runCurrent()
        assertEquals(setOf(SOURCES), lost)
    }

    @Test fun anUnreadableOrSilentRecordHidesNoOtherLoss() = runTest {
        val unreadable = object : Store(damaged) { override val data = flow<Preferences> { throw IOException("unreadable") } }
        val silent = object : Store(damaged) { override val data = flow<Preferences> { awaitCancellation() } }
        var lost = emptySet<LostSetting>()
        lostSettings(unreadable, silent, Store(damaged)).lost.onEach { lost = it }.launchIn(backgroundScope)
        runCurrent()
        assertEquals(setOf(SOURCES), lost)
        assertEquals(listOf("unreadable"), reported.map { it.message })
    }

    @Test fun aFailedOrLateClearIsBoundedAndClearsTheOthers() = runTest {
        val failing = object : Store(damaged) {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences) = throw IOException("refused")
        }
        val late = object : Store(damaged) {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = awaitCancellation()
        }
        val settings = lostSettings(failing, late, Store(damaged))
        var lost = emptySet<LostSetting>()
        settings.lost.onEach { lost = it }.launchIn(backgroundScope)
        settings.clear(LostSetting.entries.toSet())
        runCurrent()
        assertEquals(setOf(AUTHORIZATIONS, STARTUP), lost)
        assertEquals("refused", reported.first().message)
        assertTrue(reported.last() is TimeoutCancellationException)
    }
}
