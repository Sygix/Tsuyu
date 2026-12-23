/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.host

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.serialization.saved

class SavedPath(owner: SavedStateRegistryOwner) {
    private val path by owner.saved(NavBackStackSerializer(Destination.serializer()), key = "path") { NavBackStack<Destination>(Home) }
    private val focused by owner.saved<MutableMap<String, String>>(key = "focused") { mutableMapOf() }

    fun stack(leave: () -> Unit) = TsuyuBackStack(path, focused, leave)
}

@Composable
fun HomeExit(stack: TsuyuBackStack) {
    LifecycleResumeEffect(stack) {
        stack.homeShown = true
        onPauseOrDispose { stack.homeShown = false }
    }
    BackHandler(enabled = stack.top == Home, onBack = stack::back)
}
