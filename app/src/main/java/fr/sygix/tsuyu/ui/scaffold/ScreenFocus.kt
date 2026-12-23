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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

@JvmInline
value class FocusKey(val id: String)

@Stable
class ScreenFocus internal constructor(private val frame: ScreenFrame) {
    internal val requesters = mutableStateMapOf<FocusKey, FocusRequester>()
    internal var main by mutableStateOf<FocusKey?>(null)
    internal var fallback by mutableStateOf<(FocusKey) -> FocusKey?>({ null })
    internal var viewport: LayoutCoordinates? = null
    private val blocks = mutableMapOf<FocusKey, LayoutCoordinates>()
    private val order = mutableMapOf<FocusKey, Int>()
    private val guarded = mutableSetOf<FocusKey>()
    private var registered = 0
    private var opened = false
    private var lost by mutableStateOf(false)
    private var placing = false
    private var restored by mutableStateOf(frame.restored)
    private var place by mutableStateOf<FocusKey?>(null)
    var current by mutableStateOf<FocusKey?>(null)
        private set
    internal var requested by mutableStateOf<Request?>(null)
        private set

    internal val restRequester = FocusRequester()
    internal var resting by mutableStateOf(false)
        private set

    internal val target: FocusKey? get() = candidates().firstOrNull()

    fun request(key: FocusKey) {
        requested = Request(key)
    }

    internal fun focused(key: FocusKey) {
        if (!placing) choose(key)
    }

    internal fun chosen() {
        current?.let(::choose)
    }

    internal fun settle() {
        if (!enter()) rest()
    }

    internal fun rest() {
        resting = true
        if (!restRequester.requestFocus()) resting = false
    }

    internal fun restChanged(focused: Boolean) {
        if (!focused) resting = false
    }

    private fun enter(): Boolean {
        val entered = candidates().toList().firstOrNull(::place) ?: return false
        current = entered
        opened = true
        val asked = entered == requested?.key
        if (asked) requested = null
        if (asked || entered == restored || restored == null && place == null) {
            restored = null
            place = entered
            lost = false
        }
        return true
    }

    private fun place(key: FocusKey): Boolean {
        placing = true
        try { return requesters[key]?.requestFocus(FocusDirection.Enter) == true } finally { placing = false }
    }

    private fun choose(key: FocusKey) {
        requested = null
        restored = null
        place = key
        lost = false
        opened = true
        current = key
        if (frame.onTop()) frame.onFocused(key)
    }

    internal fun forget() {
        requested = null
        restored = null
        place = null
        lost = false
        opened = false
        current = null
    }

    internal fun hidden(below: Boolean): Float {
        val height = viewport?.size?.height ?: return 0f
        val block = current?.let(::bounds)?.takeIf { it.height > height } ?: return 0f
        return if (below) block.bottom - height else -block.top
    }

    internal fun roomBelowFirst(): Float {
        val height = viewport?.size?.height ?: return 0f
        val block = current?.let(::bounds) ?: return 0f
        val first = requesters.keys.none { key -> bounds(key)?.let { it.bottom <= block.top } == true }
        return if (first) height - block.bottom else 0f
    }

    private fun bounds(key: FocusKey): Rect? {
        val visible = viewport?.takeIf { it.isAttached } ?: return null
        return blocks[key]?.takeIf { it.isAttached }?.let { visible.localBoundingBoxOf(it, clipBounds = false) }
    }

    internal fun register(key: FocusKey, requester: FocusRequester, returns: Boolean = true) {
        if (returns) guarded -= key else guarded += key
        requesters[key] = requester
        order[key] = registered++
    }

    internal fun forget(key: FocusKey, requester: FocusRequester) {
        if (requesters[key] === requester) {
            requesters.remove(key)
            blocks.remove(key)
            order.remove(key)
            if (key in guarded && key == place) lost = true
        }
    }

    internal fun placed(key: FocusKey, coordinates: LayoutCoordinates) {
        blocks[key] = coordinates
    }

    private fun candidates() = sequence {
        yield(requested?.key)
        (restored ?: place)?.let {
            yield(if (restored == null && !lost) it else it.returning())
            yield(fallback(it)?.returning())
        }
        yield(if (restored == null && !opened) main else main?.returning())
        yield(current?.returning())
        yieldAll(requesters.keys.sortedWith(compareBy({ it in guarded }, { position(it).y }, { position(it).x }, { order[it] })))
    }.filterNotNull().filter { it in requesters }.distinct()

    private fun FocusKey.returning() = takeIf { it !in guarded }

    private fun position(key: FocusKey) = blocks[key]?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Infinite

    internal class Request(val key: FocusKey)
}

@Composable
fun rememberScreenFocus(frame: ScreenFrame, main: FocusKey?, fallback: (FocusKey) -> FocusKey? = { main }): ScreenFocus {
    val focus = remember {
        ScreenFocus(frame).also {
            it.main = main
            it.fallback = fallback
        }
    }
    SideEffect {
        focus.main = main
        focus.fallback = fallback
    }
    return focus
}

@Composable
fun Modifier.focusKey(focus: ScreenFocus, key: FocusKey, enabled: Boolean = true, returns: Boolean = true): Modifier {
    val requester = remember(key) { FocusRequester() }
    if (enabled) DisposableEffect(focus, key, returns) {
        focus.register(key, requester, returns)
        onDispose { focus.forget(key, requester) }
    }
    return onGloballyPositioned { focus.placed(key, it) }.focusRequester(requester).onFocusChanged { if (it.hasFocus) focus.focused(key) }
}
