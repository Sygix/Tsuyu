/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.scaffold

import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import fr.sygix.tsuyu.ui.theme.TsuyuSpacing

internal class RevealingScroll(private val scrollable: ScrollableState, val outline: Float, private val reveal: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val free = containerSize - size
        if (free < 2 * outline) return super.calculateScrollDistance(offset, size, containerSize)
        val margin = minOf(reveal, free / 2)
        val accepted = if (scrollable.isScrollInProgress) margin else outline
        return when {
            offset < accepted -> offset - margin
            offset > free - accepted -> offset - (free - margin)
            else -> 0f
        }
    }
}

@Composable
internal fun rememberRevealingScroll(scrollable: ScrollableState): RevealingScroll {
    val density = LocalDensity.current
    return remember(scrollable, density) {
        with(density) { RevealingScroll(scrollable, TsuyuSpacing.xs.toPx(), (TsuyuSpacing.l + TsuyuSpacing.xxl).toPx()) }
    }
}
