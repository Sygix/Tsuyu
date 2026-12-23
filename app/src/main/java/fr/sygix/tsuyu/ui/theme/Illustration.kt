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
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon

val ActionWidth = 280.dp
private val PanelSide = 380.dp

@Composable
fun IllustratedPage(
    brush: Brush,
    illustration: @Composable BoxScope.() -> Unit,
    modifier: Modifier = Modifier,
    eyebrow: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(modifier.padding(top = 43.dp).fillMaxWidth().heightIn(min = PanelSide), verticalAlignment = if (eyebrow == null) Alignment.CenterVertically else Alignment.Top) {
        Column(Modifier.width(400.dp), Arrangement.spacedBy(TsuyuSpacing.m)) {
            if (eyebrow != null) Box(Modifier.padding(top = 30.dp).height(20.dp)) { eyebrow() }
            content()
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(PanelSide).clip(TsuyuShapes.hero).background(brush), Alignment.Center, content = illustration)
    }
}

@Composable
fun LargeBadge(@DrawableRes icon: Int, tone: Tone, shape: Shape = tone.shape) {
    Box(Modifier.size(190.dp).background(tone.accent, shape), Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(90.dp), tone.onAccent)
    }
}

fun illustration(start: Tone, end: Tone): Brush = Brush.linearGradient(listOf(start.container, end.container))
