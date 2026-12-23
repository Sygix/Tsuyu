/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import kotlinx.coroutines.flow.MutableStateFlow

internal class MemoryCatalog(
    vararg documents: Pair<CatalogRepository, CatalogDocument?>,
) : CatalogStorage {
    private val saved = linkedMapOf(*documents)
    override val catalogs = MutableStateFlow(snapshots())

    override suspend fun beginRefresh(repository: CatalogRepository) = 1L
    override suspend fun replace(repository: CatalogRepository, token: Long, text: String, updatedAt: Long): Boolean {
        put(repository, CatalogDocument(text, CatalogFeed.parse(text)))
        return true
    }
    override suspend fun add(repository: CatalogRepository, text: String, updatedAt: Long): AddCatalogResult {
        put(repository, CatalogDocument(text, CatalogFeed.parse(text)))
        return AddCatalogResult.ADDED
    }
    override suspend fun remove(repository: CatalogRepository) = drop(repository)

    fun drop(repository: CatalogRepository) {
        saved.remove(repository)
        catalogs.value = snapshots()
    }

    fun put(repository: CatalogRepository, document: CatalogDocument?) {
        saved[repository] = document
        catalogs.value = snapshots()
    }

    private fun snapshots() = saved.map { (repository, document) ->
        SavedCatalog(repository, document?.let { CatalogSnapshot(it.apps, SAVED_AT) })
    }

    companion object {
        const val SAVED_AT = 100L
    }
}

internal val official = CatalogRepository.official
internal val community = CatalogRepository.parse("sample/list")!!

internal fun document(vararg ids: String, site: String = "example.org"): CatalogDocument {
    val records = ids.joinToString(",") {
        val category = if (it == "two") "personalization" else "tools"
        """{"packageName":"org.example.$it","name":"App $it","summary":"An app for Android TV.","url":"https://$site/$it","category":"$category"}"""
    }
    val text = """{"schemaVersion":1,"apps":[$records]}"""
    return CatalogDocument(text, CatalogFeed.parse(text))
}

internal fun CatalogRepository.entry(id: String) = "${this.id}/org.example.$id"
