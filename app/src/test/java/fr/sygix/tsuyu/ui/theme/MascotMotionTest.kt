/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MascotMotionTest {
    private class Scale(override val scaleFactor: Float) : MotionDurationScale

    private var cue by mutableStateOf<MascotCue?>(null)
    private var resumed by mutableStateOf(true)
    private var asleep by mutableStateOf(false)
    private lateinit var motion: MascotMotion

    private fun mascot(scale: Float = 1f, test: ComposeUiTest.() -> Unit) = runComposeUiTest(Scale(scale)) {
        mainClock.autoAdvance = false
        setContent { motion = rememberMascotMotion(cue, resumed, asleep) { REST } }
        mainClock.advanceTimeByFrame()
        test()
    }
    private fun ComposeUiTest.change(update: () -> Unit) {
        runOnUiThread(update)
        Snapshot.sendApplyNotifications()
        mainClock.advanceTimeBy(100)
    }
    private fun ComposeUiTest.assertStill(millis: Long) = repeat((millis / STEP).toInt()) {
        mainClock.advanceTimeBy(STEP)
        assertFalse(motion.moving)
    }

    @Test fun eachReactionIsPlayedOnceWithinASecond() = mascot {
        for (move in listOf(MascotMove.FallAsleep, MascotMove.Rejoice)) {
            change {
                cue = MascotCue(move)
                asleep = move == MascotMove.FallAsleep
            }
            assertTrue("$move", motion.moving)
            mainClock.advanceTimeBy(1_000)
            assertFalse("$move", motion.moving)
            change { resumed = false }
            change { resumed = true }
            assertFalse("$move again", motion.moving)
        }
    }

    @Test fun aGestureComesOnlyAfterTheRestAndRequestsNoFrameBefore() = mascot {
        assertStill(REST - 480)
        mainClock.autoAdvance = true
        val still = mainClock.currentTime
        waitForIdle()
        assertTrue(mainClock.currentTime - still < STEP)
        mainClock.autoAdvance = false
        mainClock.advanceTimeBy(800)
        assertTrue(motion.moving)
        mainClock.advanceTimeBy(1_000)
        assertFalse(motion.moving)
    }

    @Test fun noGestureWhilePaused() = mascot { change { asleep = true }; assertStill(2 * REST) }

    @Test fun noGestureWhileHomeIsHidden() = mascot { change { resumed = false }; assertStill(2 * REST) }

    @Test fun nothingMovesWithoutSystemAnimations() = mascot(scale = 0f) {
        change { cue = MascotCue(MascotMove.Rejoice) }
        assertStill(2 * REST)
    }

    private companion object {
        const val REST = 20_000L
        const val STEP = 160L
    }
}
