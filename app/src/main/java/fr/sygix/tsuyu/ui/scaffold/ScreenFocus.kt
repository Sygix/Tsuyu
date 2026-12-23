/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.scaffold

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

@JvmInline
value class FocusKey(val id: String)

@Stable
class ScreenFocus internal constructor(private val frame: ScreenFrame) {
    internal val requesters = mutableStateMapOf<FocusKey, FocusRequester>()
    internal var main by mutableStateOf<FocusKey?>(null)
    internal var fallback by mutableStateOf<(FocusKey) -> FocusKey?>({ null })
    var current by mutableStateOf<FocusKey?>(null)
        private set

    internal var requested by mutableStateOf<Request?>(null)
        private set

    internal val target: FocusKey?
        get() = known(requested?.key) ?: (current ?: frame.restored)?.let { known(it) ?: known(fallback(it)) } ?: known(main)

    fun request(key: FocusKey) {
        requested = Request(key)
    }

    internal fun focused(key: FocusKey) {
        requested = null
        current = key
        if (frame.onTop()) frame.onFocused(key)
    }

    private fun known(key: FocusKey?) = key?.takeIf { it in requesters }

    internal class Request(val key: FocusKey)
}

@Composable
fun rememberScreenFocus(frame: ScreenFrame, main: FocusKey?, fallback: (FocusKey) -> FocusKey? = { main }): ScreenFocus {
    val focus = remember { ScreenFocus(frame) }
    SideEffect {
        focus.main = main
        focus.fallback = fallback
    }
    return focus
}

@Composable
fun Modifier.focusKey(focus: ScreenFocus, key: FocusKey, enabled: Boolean = true): Modifier {
    val requester = remember(key) { FocusRequester() }
    if (enabled) DisposableEffect(focus, key) {
        focus.requesters[key] = requester
        onDispose { if (focus.requesters[key] === requester) focus.requesters.remove(key) }
    }
    return focusRequester(requester).onFocusChanged { if (it.hasFocus) focus.focused(key) }
}
