/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.scaffold

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.NavigationEventInput

internal class ContentBack : NavigationEventInput(), NavigationEventDispatcherOwner {
    var handled by mutableStateOf(false)
        private set
    override val navigationEventDispatcher = NavigationEventDispatcher().also { it.addInput(this) }

    fun press() = dispatchOnBackCompleted()

    override fun onHasEnabledHandlersChanged(hasEnabledHandlers: Boolean) {
        handled = hasEnabledHandlers
    }
}
