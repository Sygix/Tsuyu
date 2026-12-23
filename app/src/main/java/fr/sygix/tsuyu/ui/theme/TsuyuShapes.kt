/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object TsuyuShapes {
    val rail = RoundedCornerShape(30.dp)
    val hero = RoundedCornerShape(28.dp)
    val banner = RoundedCornerShape(24.dp)
    val tile = RoundedCornerShape(22.dp)
    val card = RoundedCornerShape(20.dp)
    val key = RoundedCornerShape(10.dp)
    val pill = CircleShape

    val clover4 = polar(4, 0.16f)
    val cookie6 = polar(6, 0.10f)
    val cookie9 = polar(9, 0.07f)
    val cookie12 = polar(12, 0.06f)

    private fun polar(lobes: Int, amplitude: Float): Shape = GenericShape { size, _ ->
        val scale = min(size.width, size.height) / 2 / (1 + amplitude)
        repeat(OUTLINE_POINTS) { index ->
            val angle = 2 * PI.toFloat() * index / OUTLINE_POINTS
            val radius = scale * (1 + amplitude * cos(lobes * angle))
            val x = size.width / 2 + radius * sin(angle)
            val y = size.height / 2 - radius * cos(angle)
            if (index == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    private const val OUTLINE_POINTS = 180
}
