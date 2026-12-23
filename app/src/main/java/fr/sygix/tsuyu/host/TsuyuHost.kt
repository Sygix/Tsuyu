/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.host

import android.app.Activity
import android.content.Intent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.ui.platform.LocalContext
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.ui.scaffold.Section
import fr.sygix.tsuyu.ui.SettingsNavigation
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.theme.TsuyuMotion

private const val MISSING = "missing"
private const val SLIDE_FRACTION = 12

@Stable
class TsuyuHost(
    private val activity: Activity,
    val stack: TsuyuBackStack,
    screens: EntryProviderScope<Destination>.(TsuyuHost) -> Unit,
) {
    private val entries: (Destination) -> NavEntry<Destination> =
        entryProvider(fallback = { NavEntry(it, metadata = mapOf(MISSING to true)) {} }) { screens(this@TsuyuHost) }

    val models get() = ViewModelProvider(activity as ComponentActivity)

    fun has(destination: Destination) = MISSING !in entries(destination).metadata

    fun open(destination: Destination) {
        if (has(destination)) stack.open(destination)
    }

    fun section(section: Section) {
        if (has(section.top)) stack.section(section)
    }

    fun back() = stack.back()

    fun launch(intent: Intent) = activity.startActivity(intent)

    fun openSettings(developer: Boolean, unavailable: () -> Unit) =
        SettingsNavigation.open({ launch(SettingsNavigation.intent(developer)) }, unavailable)

    fun frame(destination: Destination) = ScreenFrame(
        section = destination.section,
        back = stack.opener(destination)?.backLabel,
        restored = stack.focusOf(destination),
        onTop = { stack.top == destination },
        onFocused = { stack.focused(destination, it) },
        onSection = ::section,
        onBack = ::back,
    )

    @Composable
    fun CloseWhen(closed: Boolean, destination: Destination) {
        if (closed && stack.top == destination) LaunchedEffect(Unit) { back() }
    }

    @Composable
    fun Display() {
        NavDisplay(
            backStack = stack.path,
            onBack = ::back,
            entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
            transitionSpec = { stack.lastMove.transition() },
            popTransitionSpec = { stack.lastMove.transition() },
            predictivePopTransitionSpec = { Move.BACK.transition() },
            entryProvider = entries,
        )
    }
}

private fun Move?.transition(): ContentTransform {
    val enter = fadeIn(TsuyuMotion.navigation())
    val exit = fadeOut(TsuyuMotion.navigation())
    if (this != Move.OPEN && this != Move.BACK) return enter togetherWith exit
    val side = if (this == Move.OPEN) 1 else -1
    return slideInHorizontally(TsuyuMotion.navigation()) { side * it / SLIDE_FRACTION } + enter togetherWith
        slideOutHorizontally(TsuyuMotion.navigation()) { -side * it / SLIDE_FRACTION } + exit
}

@Composable
internal inline fun <reified VM : ViewModel> destinationViewModel(crossinline create: (TsuyuGraph) -> VM): VM {
    val context = LocalContext.current.applicationContext
    return viewModel { create(TsuyuGraph.get(context)) }
}

@Composable
internal fun WhileShown(state: Lifecycle.State, block: suspend () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, state) { lifecycle.repeatOnLifecycle(state) { block() } }
}
