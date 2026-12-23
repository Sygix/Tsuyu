/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon

val ActionWidth = 280.dp
private const val LARGE_TEXT = 1.1f
private val PanelSide = 380.dp

val largeText: Boolean
    @Composable get() = LocalDensity.current.fontScale > LARGE_TEXT

@Composable
fun IllustratedPage(
    brush: Brush,
    illustration: @Composable BoxScope.() -> Unit,
    modifier: Modifier = Modifier,
    eyebrow: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val large = largeText
    Row(modifier.padding(top = if (large) 0.dp else 43.dp).fillMaxWidth().heightIn(min = PanelSide), verticalAlignment = if (eyebrow == null) Alignment.CenterVertically else Alignment.Top) {
        Column(Modifier.width(if (large) 490.dp else 400.dp), Arrangement.spacedBy(if (large) TsuyuSpacing.s else TsuyuSpacing.m)) {
            if (eyebrow != null) Box(Modifier.padding(top = if (large) 0.dp else 30.dp).heightIn(min = 20.dp)) { eyebrow() }
            content()
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(if (large) ActionWidth else PanelSide, PanelSide).clip(TsuyuShapes.hero).background(brush), Alignment.Center, content = illustration)
    }
}

@Composable
fun LargeBadge(@DrawableRes icon: Int, tone: Tone, shape: Shape = tone.shape) {
    Box(Modifier.size(190.dp).background(tone.accent, shape), Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(90.dp), tone.onAccent)
    }
}

fun illustration(start: Tone, end: Tone): Brush = Brush.linearGradient(listOf(start.container, end.container))
