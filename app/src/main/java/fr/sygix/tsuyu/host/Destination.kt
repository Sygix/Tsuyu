/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.host

import androidx.annotation.StringRes
import androidx.navigation3.runtime.NavKey
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.scaffold.Section
import kotlinx.serialization.Serializable

val Section.top: Destination
    get() = when (this) {
        Section.HOME -> Home
        Section.APPLICATIONS -> ApplicationsList
        Section.DISCOVER -> DiscoverList
        Section.SETTINGS -> SettingsOverview
        Section.HELP -> HelpOverview
    }

@get:StringRes
val Destination.backLabel: Int
    get() = when (this) {
        Home, Setup -> R.string.hint_back_home
        ApplicationsList, DiscoverList -> R.string.hint_back_list
        is ApplicationDetail, is DiscoverDetail, is DiscoverQr -> R.string.hint_back_entry
        DiscoverSources, DiscoverAddSource -> R.string.hint_back_sources
        SettingsOverview, SettingsExpiry, SettingsLanguage -> R.string.hint_back_settings
        SettingsDetails, SettingsAuthor -> R.string.hint_back_details
        SettingsBoot -> R.string.hint_back_boot
        SettingsUpdates -> R.string.hint_back_updates
        HelpOverview -> R.string.hint_back_help
        Troubleshooting, is ProblemPage -> R.string.hint_back_troubleshooting
    }

@Serializable
sealed interface Destination : NavKey {
    val section: Section
}

@Serializable
data object Home : Destination {
    override val section get() = Section.HOME
}

@Serializable
data object Setup : Destination {
    override val section get() = Section.HOME
}

@Serializable
data object ApplicationsList : Destination {
    override val section get() = Section.APPLICATIONS
}

@Serializable
data class ApplicationDetail(val uid: Int) : Destination {
    override val section get() = Section.APPLICATIONS
}

@Serializable
data object DiscoverList : Destination {
    override val section get() = Section.DISCOVER
}

@Serializable
data class DiscoverDetail(val entry: String) : Destination {
    override val section get() = Section.DISCOVER
}

@Serializable
data object DiscoverSources : Destination {
    override val section get() = Section.DISCOVER
}

@Serializable
data class DiscoverQr(val entry: String) : Destination {
    override val section get() = Section.DISCOVER
}

@Serializable
data object DiscoverAddSource : Destination {
    override val section get() = Section.DISCOVER
}

@Serializable
data object SettingsOverview : Destination {
    override val section get() = Section.SETTINGS
}

@Serializable
data object SettingsDetails : Destination {
    override val section get() = Section.SETTINGS
}

@Serializable
data object SettingsAuthor : Destination {
    override val section get() = Section.SETTINGS
}

@Serializable
data object SettingsBoot : Destination {
    override val section get() = Section.SETTINGS
}

@Serializable
data object SettingsExpiry : Destination {
    override val section get() = Section.SETTINGS
}

@Serializable
data object SettingsUpdates : Destination {
    override val section get() = Section.SETTINGS
}

@Serializable
data object SettingsLanguage : Destination {
    override val section get() = Section.SETTINGS
}

@Serializable
data object HelpOverview : Destination {
    override val section get() = Section.HELP
}

@Serializable
data object Troubleshooting : Destination {
    override val section get() = Section.HELP
}

@Serializable
enum class Problem { SETTINGS_UNAVAILABLE, DEBUGGING_MISSING, NOT_RECOGNIZED, REFUSED, TIMEOUT, BUSY, START_UNCONFIRMED, APP_NOT_CONNECTED }

@Serializable
data class ProblemPage(val problem: Problem) : Destination {
    override val section get() = Section.HELP
}
