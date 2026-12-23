/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import androidx.annotation.StringRes
import fr.sygix.tsuyu.R

@get:StringRes
internal val CatalogCategory.label: Int
    get() = when (this) {
        CatalogCategory.TOOLS -> R.string.discovery_category_tools
        CatalogCategory.PERSONALIZATION -> R.string.discovery_category_personalization
    }

@get:StringRes
internal val CatalogProblem.message: Int
    get() = when (this) {
        CatalogProblem.NETWORK -> R.string.discovery_network
        CatalogProblem.TIMEOUT -> R.string.discovery_timeout
        CatalogProblem.RATE_LIMIT -> R.string.discovery_rate_limit
        CatalogProblem.NOT_PUBLIC -> R.string.discovery_not_public
        CatalogProblem.RESPONSE -> R.string.discovery_response
        CatalogProblem.FEED -> R.string.discovery_feed
        CatalogProblem.STORAGE -> R.string.discovery_storage
    }

internal sealed interface DiscoverFocus {
    data class Entry(val id: String) : DiscoverFocus
    data class Chip(val category: CatalogCategory?) : DiscoverFocus
    data object Retry : DiscoverFocus
    data object Sources : DiscoverFocus
}

internal data class CategoryChip(val category: CatalogCategory?, val count: Int) {
    @get:StringRes
    val label get() = category?.label ?: R.string.discovery_category_all
}

internal data class SourceFailure(
    val repository: CatalogRepository,
    val problem: CatalogProblem,
    val savedAt: Long?,
    val retrying: Boolean,
)

internal sealed interface DiscoverUi {
    val focus: DiscoverFocus?

    data class Loading(override val focus: DiscoverFocus? = null) : DiscoverUi
    data class Empty(val problem: CatalogProblem?, override val focus: DiscoverFocus? = null) : DiscoverUi
    data class Content(
        val chips: List<CategoryChip>,
        val category: CatalogCategory?,
        val entries: List<CatalogEntry>,
        val failure: SourceFailure?,
        override val focus: DiscoverFocus,
    ) : DiscoverUi {
        val total get() = chips.first().count
    }
}

internal enum class DetailAction { IDENTITY, OPEN, QR }

internal data class Identity(val repository: CatalogRepository, val page: String)

internal val CatalogEntry.identity get() = Identity(repository, app.page.toASCIIString())

internal sealed interface DiscoverDetailUi {
    data object Loading : DiscoverDetailUi
    data object Gone : DiscoverDetailUi
    data class Page(
        val entry: CatalogEntry,
        val identityReachable: Boolean,
        val openFailed: Boolean,
    ) : DiscoverDetailUi
}

internal sealed interface SourcesFocus {
    data class Refresh(val repository: CatalogRepository) : SourcesFocus
    data class Remove(val repository: CatalogRepository) : SourcesFocus
    data object Add : SourcesFocus
    data object Retry : SourcesFocus
}

internal sealed interface SourcesUi {
    data object Loading : SourcesUi
    data object Unavailable : SourcesUi
    data class Content(val sources: List<CatalogSource>, val focus: SourcesFocus) : SourcesUi
}

internal enum class AddSourceControl { INPUT, CONFIRM }

internal data class AddSourceUi(
    val input: String = "",
    val checking: Boolean = false,
    @param:StringRes val error: Int? = null,
    val focus: AddSourceControl = AddSourceControl.INPUT,
    val refusals: Int = 0,
    val added: Boolean = false,
)
