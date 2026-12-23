/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.view.KeyEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PressGateTest {
    private var time = 1_000L
    private val gate = PressGate { time }

    private fun press(down: Long = time) = gate.accepts(KeyEvent(down, down, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0)) and
        gate.accepts(KeyEvent(down, down, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0))

    @Test fun nothingPassesUntilTheGridIsDrawnInAFocusedWindow() {
        gate.onWindowFocus(true)
        time += 5_000
        assertFalse(press())
        gate.onWindowFocus(false)
        gate.onDrawn()
        time += 5_000
        assertFalse(press())
        gate.onWindowFocus(true)
        assertFalse(press(time + 600))
        assertTrue(press(time + 601))
    }

    @Test fun aRepeatedFocusEventDoesNotRestartTheDelay() {
        gate.onDrawn()
        gate.onWindowFocus(true)
        time += 601
        gate.onWindowFocus(true)
        assertTrue(press())
    }

    @Test fun aBurstOfPressesNeverPassesUntilItPauses() {
        gate.onDrawn()
        gate.onWindowFocus(true)
        repeat(20) {
            time += 300
            assertFalse(press())
        }
        time += 601
        assertTrue(press())
    }

    @Test fun aCancelledReleaseIsRefused() {
        gate.onDrawn()
        gate.onWindowFocus(true)
        time += 601
        assertTrue(gate.accepts(KeyEvent(time, time, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0)))
        assertFalse(gate.accepts(KeyEvent(time, time, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0, 0, 0, 0, KeyEvent.FLAG_CANCELED)))
    }

    @Test fun aPressCutByAFocusLossIsForgotten() {
        gate.onDrawn()
        gate.onWindowFocus(true)
        time += 601
        assertTrue(gate.accepts(KeyEvent(time, time, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0)))
        gate.onWindowFocus(false)
        gate.onWindowFocus(true)
        assertFalse(gate.accepts(KeyEvent(time, time, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0)))
    }
}
