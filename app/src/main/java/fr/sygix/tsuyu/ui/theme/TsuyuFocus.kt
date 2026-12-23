/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import android.graphics.Paint
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp

private val OutlineWidth = 2.5.dp
private val ShadowRadius = 20.dp
private val ShadowOffset = 8.dp
private const val SHADOW_ALPHA = 0.45f
internal val ConfirmKeys = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.ButtonA)

@Composable
fun Modifier.tsuyuFocus(interactionSource: InteractionSource, shape: Shape, shadowColor: Color = Color.Black, enabled: Boolean = true): Modifier {
    val focused by interactionSource.collectIsFocusedAsState()
    val visibility = animateFloatAsState(if (focused) 1f else 0f, TsuyuMotion.focus(), label = "focus")
    return pressable(focused, enabled).drawWithCache {
        val width = OutlineWidth.toPx()
        val outline = shape.createOutline(size, layoutDirection, this)
        val surface = Path().apply { addOutline(outline) }
        val ring = Path().apply { addOutline(outline.grownBy(width / 2)) }
        val stroke = Stroke(width)
        val shadow = Paint().apply { color = Color.Transparent.toArgb() }
        onDrawWithContent {
            val alpha = visibility.value
            if (alpha > 0f) {
                shadow.setShadowLayer(ShadowRadius.toPx(), 0f, ShadowOffset.toPx(), shadowColor.copy(alpha = SHADOW_ALPHA * alpha).toArgb())
                clipPath(surface, ClipOp.Difference) {
                    drawIntoCanvas { it.nativeCanvas.drawPath(surface.asAndroidPath(), shadow) }
                }
            }
            drawContent()
            if (alpha > 0f) drawPath(ring, TsuyuColors.focus, alpha, stroke)
        }
    }
}

@Composable
internal fun Modifier.pressable(focused: Boolean, enabled: Boolean) = focusProperties { canFocus = enabled || focused }.wholePressOnly(enabled)

@Composable
private fun Modifier.wholePressOnly(enabled: Boolean): Modifier {
    val pressed = remember { mutableSetOf<Key>() }
    return onFocusChanged { if (!it.isFocused) pressed.clear() }.onPreviewKeyEvent { event ->
        if (event.key !in ConfirmKeys) return@onPreviewKeyEvent false
        when (event.type) {
            KeyEventType.KeyDown -> {
                if (event.nativeKeyEvent.repeatCount == 0 && enabled) pressed += event.key
                event.key !in pressed
            }
            else -> !pressed.remove(event.key) || event.nativeKeyEvent.isCanceled
        }
    }
}

private fun Outline.grownBy(margin: Float): Outline = when (this) {
    is Outline.Rectangle -> Outline.Rectangle(rect.inflate(margin))
    is Outline.Rounded -> Outline.Rounded(
        RoundRect(
            roundRect.left - margin, roundRect.top - margin, roundRect.right + margin, roundRect.bottom + margin,
            CornerRadius(roundRect.topLeftCornerRadius.x + margin),
        ),
    )
    is Outline.Generic -> this
}
