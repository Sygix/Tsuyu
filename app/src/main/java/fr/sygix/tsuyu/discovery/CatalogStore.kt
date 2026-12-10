/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.core.MutablePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

private val Context.catalogData by preferencesDataStore("discovery")
internal const val maxCommunitySources = 8

internal data class CatalogSnapshot(val apps: List<CatalogApp>, val updatedAt: Long)
internal data class SavedCatalog(val repository: CatalogRepository, val snapshot: CatalogSnapshot?)
internal enum class AddCatalogResult { ADDED, DUPLICATE, LIMIT }

internal interface CatalogStorage {
    val catalogs: Flow<List<SavedCatalog>>
    suspend fun read(): List<SavedCatalog> = catalogs.first()
    suspend fun beginRefresh(repository: CatalogRepository): Long?
    suspend fun replace(repository: CatalogRepository, token: Long, text: String, updatedAt: Long): Boolean
    suspend fun add(repository: CatalogRepository, text: String, updatedAt: Long): AddCatalogResult
    suspend fun remove(repository: CatalogRepository)
}

internal class CatalogStore(private val data: DataStore<Preferences>) : CatalogStorage {
    constructor(context: Context) : this(context.applicationContext.catalogData)
    private val community = stringPreferencesKey("community")
    private val sequence = longPreferencesKey("refresh_sequence")

    override val catalogs: Flow<List<SavedCatalog>> = data.data.map { saved ->
        val added = saved.repositories().asSequence().mapNotNull(CatalogRepository::parse)
            .filter { it != CatalogRepository.official }.distinct().take(maxCommunitySources).toList()
        (listOf(CatalogRepository.official) + added).map { repository ->
            Triple(repository, saved[feedKey(repository)], saved[dateKey(repository)])
        }
    }.distinctUntilChanged().map { stored ->
        stored.map { (repository, text, timestamp) ->
            SavedCatalog(repository, if (text != null && timestamp != null) CatalogSnapshot(CatalogFeed.parse(text), timestamp) else null)
        }
    }.flowOn(Dispatchers.Default)

    override suspend fun beginRefresh(repository: CatalogRepository): Long? {
        var token: Long? = null
        data.edit { saved ->
            if (!saved.contains(repository)) return@edit
            val next = (saved[sequence] ?: 0L) + 1
            saved[sequence] = next
            saved[requestKey(repository)] = next
            token = next
        }
        return token
    }

    override suspend fun replace(repository: CatalogRepository, token: Long, text: String, updatedAt: Long): Boolean {
        var replaced = false
        data.edit { saved ->
            if (!saved.contains(repository) || saved[requestKey(repository)] != token) return@edit
            saved.save(repository, text, updatedAt)
            replaced = true
        }
        return replaced
    }

    override suspend fun add(repository: CatalogRepository, text: String, updatedAt: Long): AddCatalogResult {
        var result = AddCatalogResult.DUPLICATE
        data.edit { saved ->
            if (saved.contains(repository)) return@edit
            val added = saved.repositories()
            if (added.size >= maxCommunitySources) {
                result = AddCatalogResult.LIMIT
                return@edit
            }
            saved[community] = (added + repository.id).joinToString("\n")
            saved.save(repository, text, updatedAt)
            result = AddCatalogResult.ADDED
        }
        return result
    }

    override suspend fun remove(repository: CatalogRepository) {
        if (repository == CatalogRepository.official) return
        data.edit { saved ->
            saved[community] = saved.repositories().filterNot { it == repository.id }.joinToString("\n")
            saved.remove(feedKey(repository))
            saved.remove(dateKey(repository))
            saved.remove(requestKey(repository))
        }
    }

    private fun Preferences.repositories() = get(community).orEmpty().lines().filter(String::isNotEmpty)
    private fun Preferences.contains(repository: CatalogRepository) =
        repository == CatalogRepository.official || repository.id in repositories()

    private fun MutablePreferences.save(repository: CatalogRepository, text: String, updatedAt: Long) {
        this[feedKey(repository)] = text
        this[dateKey(repository)] = updatedAt
    }

    private fun feedKey(repository: CatalogRepository) = stringPreferencesKey("${repository.id}:feed")
    private fun dateKey(repository: CatalogRepository) = longPreferencesKey("${repository.id}:date")
    private fun requestKey(repository: CatalogRepository) = longPreferencesKey("${repository.id}:request")
}
