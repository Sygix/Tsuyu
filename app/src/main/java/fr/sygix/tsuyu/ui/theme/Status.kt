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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R

@Composable
fun HomeMascot(modifier: Modifier = Modifier, tone: Tone = Tone.Primary, motion: Modifier = Modifier) {
    val halo = if (tone == Tone.Neutral) TsuyuColors.primary else tone.accent
    Box(modifier.size(222.dp, 160.dp), Alignment.Center) {
        Box(Modifier.requiredSize(222.dp).alpha(0.18f).background(halo, TsuyuShapes.cookie12))
        MascotBadge(motion, MascotSize.Hero, dimmed = tone == Tone.Night || tone == Tone.Neutral)
        if (tone == Tone.Night) NightSky(Modifier.matchParentSize())
    }
}

@Composable
private fun NightSky(modifier: Modifier) {
    Box(modifier) {
        Icon(painterResource(R.drawable.ic_bedtime), null, Modifier.offset((-14).dp, 30.dp).size(28.dp).alpha(0.9f), TsuyuColors.onNightContainer)
        Icon(painterResource(R.drawable.ic_star), null, Modifier.offset((-24).dp, 85.dp).size(12.dp).alpha(0.6f), TsuyuColors.onNightContainer)
        Icon(painterResource(R.drawable.ic_star), null, Modifier.offset(16.dp, 125.dp).size(9.dp).alpha(0.45f), TsuyuColors.onNightContainer)
        Icon(painterResource(R.drawable.ic_star), null, Modifier.offset(236.dp, 40.dp).size(10.dp).alpha(0.5f), TsuyuColors.onNightContainer)
    }
}

private val LocalHeroTone = staticCompositionLocalOf<Tone?> { null }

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
    val surface = if (tone == Tone.Error) Tone.Neutral else tone
    val start = animateColorAsState(surface.container, TsuyuMotion.state(), label = "hero start")
    val end = animateColorAsState(TsuyuGradients.heroEnd(surface), TsuyuMotion.state(), label = "hero end")
    val shape = if (large) TsuyuShapes.hero else TsuyuShapes.banner
    Surface(modifier.testTag("status-hero"), shape = shape, colors = SurfaceDefaults.colors(Color.Transparent, surface.onContainer)) {
        Row(
            Modifier.fillMaxWidth().drawWithCache {
                val fill = if (surface == Tone.Neutral) TsuyuGradients.panel else TsuyuGradients.hero(start.value, end.value)
                onDrawBehind { drawRect(fill) }
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.weight(1f).padding(horizontal = if (large) 36.dp else 20.dp, vertical = if (large) 14.dp else 16.dp),
                Arrangement.spacedBy(if (large) 6.dp else 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    badge?.invoke()
                    Text(title, Modifier.weight(1f, fill = false), surface.onContainer, style = if (large) TsuyuType.display else TsuyuType.titleL)
                }
                if (message != null) Text(message, color = surface.supporting, style = TsuyuType.bodyM.copy(fontWeight = FontWeight.Normal))
                if (details != null) CompositionLocalProvider(LocalHeroTone provides surface.takeIf { it != Tone.Neutral }) { details() }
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
    @DrawableRes icon: Int = severity.icon,
) {
    val color by animateColorAsState(severity.lineColor(LocalHeroTone.current), TsuyuMotion.state(), label = "status")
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
        StepState.Waiting, StepState.Seen -> Triple(TsuyuColors.surfaceHighest, TsuyuColors.muted, TsuyuColors.text)
    }
    val icon = when (state) {
        StepState.Done, StepState.Seen -> R.drawable.ic_check_circle
        StepState.Failed, StepState.Attention -> R.drawable.ic_error
        StepState.Waiting -> R.drawable.ic_radio_button_unchecked
    }
    val result = stringResource(
        when (state) {
            StepState.Done -> R.string.components_step_done
            StepState.Failed -> R.string.components_step_failed
            StepState.Attention -> R.string.components_step_attention
            StepState.Waiting -> R.string.components_step_waiting
            StepState.Seen -> R.string.components_step_seen
        },
    )
    Surface(
        modifier.testTag("connection-step").fillMaxWidth().heightIn(min = 44.dp).semantics(mergeDescendants = true) { stateDescription = result },
        shape = TsuyuShapes.tile, colors = SurfaceDefaults.colors(container, content),
    ) {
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
