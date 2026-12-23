/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

enum class MascotMove(internal val millis: Int, internal val waves: Int, internal val turn: Float, internal val lift: Dp) {
    FallAsleep(TsuyuMotion.MASCOT_REACTION_MILLIS, 1, 10f, 6.dp),
    Rejoice(TsuyuMotion.MASCOT_REACTION_MILLIS, 3, 6f, (-10).dp),
    Tilt(TsuyuMotion.MASCOT_GESTURE_MILLIS, 1, 5f, 0.dp),
}

class MascotCue(val move: MascotMove)

@Stable
class MascotMotion(private var played: MascotCue? = null) {
    private val progress = Animatable(0f)
    private var move by mutableStateOf(MascotMove.Tilt)
    val moving get() = progress.isRunning

    val modifier = Modifier.graphicsLayer {
        val wave = sin(progress.value * move.waves * PI).toFloat()
        rotationZ = move.turn * wave
        translationY = move.lift.toPx() * abs(wave)
    }

    internal suspend fun run(cue: MascotCue?, resumed: Boolean, asleep: Boolean, rest: () -> Long) {
        progress.snapTo(0f)
        val known = cue === played
        played = cue
        if (!resumed || currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) return
        if (cue != null && !known) play(cue.move)
        while (!asleep) {
            delay(rest())
            play(MascotMove.Tilt)
        }
    }

    private suspend fun play(next: MascotMove) {
        move = next
        progress.snapTo(0f)
        progress.animateTo(1f, tween(next.millis, easing = LinearEasing))
        progress.snapTo(0f)
    }
}

@Composable
fun rememberMascotMotion(
    cue: MascotCue?,
    resumed: Boolean,
    asleep: Boolean,
    rest: () -> Long = { TsuyuMotion.mascotRestMillis.random() },
): MascotMotion {
    val motion = remember { MascotMotion(cue) }
    LaunchedEffect(cue, resumed, asleep) { motion.run(cue, resumed, asleep, rest) }
    return motion
}
