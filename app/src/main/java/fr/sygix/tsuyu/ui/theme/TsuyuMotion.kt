/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween

object TsuyuMotion {
    const val FOCUS_MILLIS = 150
    const val STATE_MILLIS = 300
    const val NAVIGATION_MILLIS = 250
    const val MASCOT_REACTION_MILLIS = 900
    const val MASCOT_GESTURE_MILLIS = 600
    const val READING_MILLIS = 600
    const val LOADING_TURN_MILLIS = 1_200
    val mascotRestMillis = 20_000L..40_000L
    val easing: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    fun <T> focus(): FiniteAnimationSpec<T> = tween(FOCUS_MILLIS, easing = easing)
    fun <T> state(): FiniteAnimationSpec<T> = tween(STATE_MILLIS, easing = easing)
    fun <T> navigation(): FiniteAnimationSpec<T> = tween(NAVIGATION_MILLIS, easing = easing)
}
