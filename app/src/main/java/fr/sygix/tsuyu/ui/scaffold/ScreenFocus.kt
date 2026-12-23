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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned

@JvmInline
value class FocusKey(val id: String)

@Stable
class ScreenFocus internal constructor(private val frame: ScreenFrame) {
    internal val requesters = mutableStateMapOf<FocusKey, FocusRequester>()
    internal var main by mutableStateOf<FocusKey?>(null)
    internal var fallback by mutableStateOf<(FocusKey) -> FocusKey?>({ null })
    internal var viewport: LayoutCoordinates? = null
    private val blocks = mutableMapOf<FocusKey, LayoutCoordinates>()
    private var restored by mutableStateOf(frame.restored)
    var current by mutableStateOf<FocusKey?>(null)
        private set
    internal var requested by mutableStateOf<Request?>(null)
        private set

    internal val target: FocusKey?
        get() = known(requested?.key) ?: (current ?: restored)?.let { known(it) ?: known(fallback(it)) } ?: known(main)

    fun request(key: FocusKey) {
        requested = Request(key)
    }

    internal fun focused(key: FocusKey) {
        requested = null
        current = key
        if (frame.onTop()) frame.onFocused(key)
    }

    internal fun enter(key: FocusKey) {
        requesters[key]?.requestFocus(FocusDirection.Enter)
    }

    internal fun forget() {
        requested = null
        restored = null
        current = null
    }

    internal fun hidden(below: Boolean): Float {
        val visible = viewport?.takeIf { it.isAttached } ?: return 0f
        val block = blocks[current]?.takeIf { it.isAttached && it.size.height > visible.size.height } ?: return 0f
        val bounds = visible.localBoundingBoxOf(block, clipBounds = false)
        return if (below) bounds.bottom - visible.size.height else -bounds.top
    }

    internal fun register(key: FocusKey, requester: FocusRequester) {
        requesters[key] = requester
    }

    internal fun forget(key: FocusKey, requester: FocusRequester) {
        if (requesters[key] === requester) {
            requesters.remove(key)
            blocks.remove(key)
        }
    }

    internal fun placed(key: FocusKey, coordinates: LayoutCoordinates) {
        blocks[key] = coordinates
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
        focus.register(key, requester)
        onDispose { focus.forget(key, requester) }
    }
    return onGloballyPositioned { focus.placed(key, it) }.focusRequester(requester).onFocusChanged { if (it.hasFocus) focus.focused(key) }
}
