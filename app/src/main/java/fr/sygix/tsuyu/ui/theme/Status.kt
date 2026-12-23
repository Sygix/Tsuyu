/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R

@Composable
fun HomeMascot(modifier: Modifier = Modifier, tone: Tone = Tone.Primary) {
    Box(modifier.size(222.dp, 160.dp), Alignment.Center) {
        Box(Modifier.requiredSize(222.dp).alpha(0.18f).background(tone.accent, TsuyuShapes.cookie12))
        MascotBadge(size = MascotSize.Hero, dimmed = tone == Tone.Night)
    }
}

@Composable
fun StatusHero(
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    tone: Tone = Tone.Primary,
    large: Boolean = false,
    badge: (@Composable () -> Unit)? = null,
    art: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    details: (@Composable ColumnScope.() -> Unit)? = null,
) {
    require(tone != Tone.Error) { "A hero never takes the error tone" }
    val start by animateColorAsState(tone.container, TsuyuMotion.state(), label = "hero start")
    val end by animateColorAsState(TsuyuGradients.heroEnd(tone), TsuyuMotion.state(), label = "hero end")
    val shape = if (large) TsuyuShapes.hero else TsuyuShapes.banner
    Surface(modifier.testTag("status-hero"), shape = shape, colors = SurfaceDefaults.colors(Color.Transparent, tone.onContainer)) {
        Row(
            Modifier.fillMaxWidth().background(TsuyuGradients.hero(start, end)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.weight(1f).padding(horizontal = if (large) 36.dp else 20.dp, vertical = 16.dp),
                Arrangement.spacedBy(if (large) 8.dp else 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    badge?.invoke()
                    Text(title, Modifier.weight(1f, fill = false), tone.onContainer, style = if (large) TsuyuType.display else TsuyuType.titleL)
                }
                if (message != null) Text(message, color = tone.supporting, style = TsuyuType.bodyM.copy(fontWeight = FontWeight.Normal))
                details?.invoke(this)
                if (actions != null) Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(TsuyuSpacing.m), content = actions)
            }
            if (art != null) Box(Modifier.padding(end = 28.dp), Alignment.Center) { art() }
        }
    }
}

@Composable
fun StatusLine(
    text: String,
    severity: Severity,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int = when (severity) {
        Severity.None -> R.drawable.ic_info
        Severity.Attention -> R.drawable.ic_warning
        Severity.Failure -> R.drawable.ic_error
    },
) {
    val color by animateColorAsState(severity.tone?.accent ?: TsuyuColors.muted, TsuyuMotion.state(), label = "status")
    Row(modifier.testTag("status-line"), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), color)
        Text(text, Modifier.weight(1f, fill = false), color, style = TsuyuType.bodyM)
    }
}

enum class StepState { Done, Failed, Attention, Waiting, Seen }

@Composable
fun ConnectionStep(text: String, state: StepState, modifier: Modifier = Modifier) {
    val (container, accent, content) = when (state) {
        StepState.Done -> Triple(Color(0xFF0A3D33), TsuyuColors.mint, TsuyuColors.onMintContainer)
        StepState.Failed -> Triple(TsuyuColors.errorContainer, TsuyuColors.onErrorContainer, TsuyuColors.onErrorContainer)
        StepState.Attention -> Triple(TsuyuColors.sunContainer, TsuyuColors.onSunContainer, TsuyuColors.onSunContainer)
        StepState.Waiting, StepState.Seen -> Triple(TsuyuColors.surfaceHigh, TsuyuColors.muted, TsuyuColors.muted)
    }
    val icon = when (state) {
        StepState.Done -> R.drawable.ic_check_circle
        StepState.Failed, StepState.Attention -> R.drawable.ic_error
        StepState.Seen -> R.drawable.ic_check
        StepState.Waiting -> R.drawable.ic_radio_button_unchecked
    }
    Surface(modifier.testTag("connection-step").fillMaxWidth().heightIn(min = 44.dp), shape = TsuyuShapes.tile, colors = SurfaceDefaults.colors(container, content)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(painterResource(icon), null, Modifier.size(22.dp), accent)
            Text(text, style = TsuyuType.bodyM.copy(fontWeight = if (state == StepState.Failed) FontWeight.Medium else FontWeight.Normal))
        }
    }
}

@Composable
fun SectionTitle(
    text: String,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(modifier.testTag("section-title"), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), TsuyuColors.primary)
        Text(text, color = TsuyuColors.text, style = TsuyuType.bodyL)
        if (trailing != null) {
            Spacer(Modifier.weight(1f))
            trailing()
        }
    }
}
