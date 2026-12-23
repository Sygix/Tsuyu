/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.view.KeyEvent
import android.view.ViewTreeObserver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalView
import fr.sygix.tsuyu.ui.theme.ConfirmKeys
import fr.sygix.tsuyu.ui.theme.TsuyuMotion

internal class PressGate(private val now: () -> Long) {
    private var drawn = false
    private var focused = false
    private var readableSince: Long? = null
    private var accepted = false

    val open get() = readBefore(now())

    fun onDrawn() {
        drawn = true
        update()
    }

    fun onWindowFocus(focused: Boolean) {
        this.focused = focused
        update()
    }

    fun accepts(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.repeatCount == 0) {
                accepted = readBefore(event.downTime)
                if (!accepted && readableSince != null) readableSince = now()
            }
            return accepted
        }
        return (accepted && !event.isCanceled).also { accepted = false }
    }

    private fun update() {
        if (!drawn || !focused) {
            readableSince = null
            accepted = false
        } else if (readableSince == null) readableSince = now()
    }

    private fun readBefore(time: Long) = readableSince?.let { time > it + TsuyuMotion.READING_MILLIS } ?: false
}

@Composable
internal fun rememberPressGate(now: () -> Long): PressGate {
    val view = LocalView.current
    val gate = remember { PressGate(now) }
    DisposableEffect(view) {
        val listener = ViewTreeObserver.OnWindowFocusChangeListener(gate::onWindowFocus)
        gate.onWindowFocus(view.hasWindowFocus())
        view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        onDispose { view.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
    }
    LaunchedEffect(gate) {
        withFrameNanos { }
        gate.onDrawn()
    }
    return gate
}

internal fun Modifier.pressesThrough(gate: PressGate) =
    onPreviewKeyEvent { it.key in ConfirmKeys && !gate.accepts(it.nativeKeyEvent) }
