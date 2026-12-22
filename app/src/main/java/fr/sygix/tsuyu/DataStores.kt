/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences

internal val emptyOnCorruption = ReplaceFileCorruptionHandler { emptyPreferences() }

internal suspend fun <T> DataStore<Preferences>.transact(block: suspend (MutablePreferences) -> T): T {
    var result: Result<T>? = null
    edit { value -> result = Result.success(block(value)) }
    return checkNotNull(result).getOrThrow()
}
