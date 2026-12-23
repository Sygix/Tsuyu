/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withTimeout

internal enum class LostSetting { AUTHORIZATIONS, STARTUP, SOURCES }

internal class LossMarker(private val data: DataStore<Preferences>) {
    val lost: Flow<Boolean> = data.data.map { it[lostKey] == true }
    suspend fun clear() { data.edit { it[lostKey] = false } }
}

internal class LostSettings(private val markers: Map<LostSetting, LossMarker>, private val report: (Throwable) -> Unit) {
    val lost: Flow<Set<LostSetting>> = combine(markers.map { (setting, marker) ->
        marker.lost.onStart { emit(false) }.catch { report(it); emit(false) }.map { lost -> setting.takeIf { lost } }
    }) { it.filterNotNull().toSet() }.distinctUntilChanged()

    suspend fun clear(settings: Set<LostSetting>) = settings.forEach { setting ->
        attempt { withTimeout(CLEAR_TIMEOUT_MS) { markers.getValue(setting).clear() } }.onFailure(report)
    }

    private companion object { const val CLEAR_TIMEOUT_MS = 5_000L }
}
