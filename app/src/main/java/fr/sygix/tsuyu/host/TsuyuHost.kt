/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.host

import android.app.Activity
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.ui.SettingsNavigation
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame

private const val ACTIVITY = "activity"
private const val MISSING = "missing"

@Stable
class TsuyuHost(
    private val activity: Activity,
    val stack: TsuyuBackStack,
    screens: EntryProviderScope<Destination>.(TsuyuHost) -> Unit,
) {
    private val entries: (Destination) -> NavEntry<Destination> =
        entryProvider(fallback = { NavEntry(it, metadata = mapOf(MISSING to true)) {} }) { screens(this@TsuyuHost) }

    fun has(destination: Destination) = MISSING !in entries(destination).metadata

    fun open(destination: Destination) {
        if (!openActivity(destination) && has(destination)) stack.open(destination)
    }

    fun section(section: Section) {
        if (openActivity(section.top)) stack.section(Section.HOME) else if (has(section.top)) stack.section(section)
    }

    fun back() = stack.back()

    fun launch(intent: Intent) = activity.startActivity(intent)

    fun openSettings(developer: Boolean, unavailable: () -> Unit) =
        SettingsNavigation.open({ launch(SettingsNavigation.intent(developer)) }, unavailable)

    fun frame(destination: Destination) = ScreenFrame(
        section = destination.section,
        opener = stack.opener(destination),
        restored = stack.focusOf(destination),
        onTop = { stack.top == destination },
        onFocused = { stack.focused(destination, it) },
        onSection = ::section,
        onBack = ::back,
    )

    @Composable
    fun Display() {
        NavDisplay(
            backStack = stack.path,
            onBack = ::back,
            entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
            entryProvider = entries,
        )
    }

    private fun openActivity(destination: Destination): Boolean {
        val target = entries(destination).metadata[ACTIVITY] as? Class<*> ?: return false
        launch(Intent(activity, target))
        return true
    }
}

inline fun <reified D : Destination> EntryProviderScope<Destination>.legacy(target: Class<out Activity>) =
    entry<D>(metadata = legacyMetadata(target)) {}

@PublishedApi
internal fun legacyMetadata(target: Class<out Activity>): Map<String, Any> = mapOf(ACTIVITY to target)

@Composable
internal inline fun <reified VM : ViewModel> destinationViewModel(crossinline create: (TsuyuGraph) -> VM): VM {
    val context = LocalContext.current.applicationContext
    return viewModel { create(TsuyuGraph.get(context)) }
}
