/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.SelectableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R

@Composable
fun Tile(
    label: String,
    state: String,
    onClick: () -> Unit,
    @DrawableRes icon: Int,
    tone: Tone,
    modifier: Modifier = Modifier,
    severity: Severity = Severity.None,
    enabled: Boolean = true,
    badgeTone: Tone = tone,
    large: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val shape = if (large) TsuyuShapes.banner else TsuyuShapes.tile
    PlainSurface(onClick, modifier.testTag("tile"), enabled, shape, TsuyuGradients.tile(tone), source) {
        val badge = if (large) BadgeSize.Hub else BadgeSize.Tile
        val inset = if (large) Modifier.padding(20.dp) else Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        IconBadge(icon, badgeTone, inset.align(Alignment.TopStart), badge)
        Column(
            inset.align(Alignment.BottomStart).padding(top = badge.box + if (large) 12.dp else 3.dp),
            Arrangement.spacedBy(if (large) 3.dp else 1.dp),
        ) {
            Text(label, color = tone.onContainer, style = if (large) TsuyuType.titleM else TsuyuType.bodyM)
            StateText(state, severity, tone.supporting)
        }
    }
}

@Composable
private fun StateText(state: String, severity: Severity, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (severity != Severity.None) Icon(painterResource(severity.icon), null, Modifier.size(16.dp), severity.iconColor)
        Text(state, color = color, style = TsuyuType.labelM)
    }
}

@Composable
fun AppCard(
    name: String,
    state: String,
    onClick: () -> Unit,
    tone: Tone,
    modifier: Modifier = Modifier,
    severity: Severity = Severity.None,
) {
    val source = remember { MutableInteractionSource() }
    val clear = Color.Transparent
    val text = TsuyuColors.text
    Card(
        onClick, modifier.testTag("app-card").semantics { role = Role.Button }.tsuyuFocus(source, TsuyuShapes.card).background(TsuyuGradients.card(tone), TsuyuShapes.card),
        shape = CardDefaults.shape(TsuyuShapes.card),
        colors = CardDefaults.colors(clear, text, clear, text, clear, text),
        scale = CardDefaults.scale(focusedScale = 1f, pressedScale = 1f),
        border = CardDefaults.border(Border.None, Border.None, Border.None),
        glow = CardDefaults.glow(Glow.None, Glow.None, Glow.None),
        interactionSource = source,
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            AppAvatar(name, tone)
            Text(name, Modifier.padding(top = 3.dp), TsuyuColors.text, style = TsuyuType.bodyL)
            StateText(state, severity, TsuyuColors.muted)
        }
    }
}

@Composable
fun AppRow(
    name: String,
    state: String,
    onClick: () -> Unit,
    tone: Tone,
    modifier: Modifier = Modifier,
    severity: Severity = Severity.None,
    leading: @Composable () -> Unit = { AppAvatar(name, tone) },
) {
    val source = remember { MutableInteractionSource() }
    PlainSurface(
        onClick, modifier.testTag("app-row").fillMaxWidth().heightIn(min = 64.dp), true, TsuyuShapes.pill, TsuyuGradients.row(tone), source,
    ) {
        Row(
            Modifier.align(Alignment.CenterStart).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            leading()
            Column(Modifier.weight(1f)) {
                Text(name, style = TsuyuType.titleM)
                StateText(state, severity, TsuyuColors.muted)
            }
            Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(24.dp), TsuyuColors.muted)
        }
    }
}

@Composable
fun FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
) {
    val source = remember { MutableInteractionSource() }
    val rest = TsuyuColors.surfaceHigh
    val text = TsuyuColors.text
    val chosen = TsuyuColors.lilac
    val onChosen = TsuyuColors.onLilac
    Surface(
        selected, onClick, modifier.testTag("filter-chip").heightIn(min = 29.dp).tsuyuFocus(source, TsuyuShapes.pill),
        shape = SelectableSurfaceDefaults.shape(TsuyuShapes.pill),
        colors = SelectableSurfaceDefaults.colors(
            containerColor = rest, contentColor = text, focusedContainerColor = rest, focusedContentColor = text,
            pressedContainerColor = rest, pressedContentColor = text, selectedContainerColor = chosen, selectedContentColor = onChosen,
            focusedSelectedContainerColor = chosen, focusedSelectedContentColor = onChosen,
            pressedSelectedContainerColor = chosen, pressedSelectedContentColor = onChosen,
        ),
        scale = SelectableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 1f, focusedSelectedScale = 1f, pressedSelectedScale = 1f),
        interactionSource = source,
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 5.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
            Text(label, style = TsuyuType.labelL)
            if (count != null) Text("$count", color = if (selected) onChosen else TsuyuColors.muted, style = TsuyuType.labelL)
        }
    }
}

private class FanItem(val icon: Int, val tone: Tone, val top: Int)

private val Fan = listOf(
    FanItem(R.drawable.ic_tune, Tone.Lilac, 3), FanItem(R.drawable.ic_keyboard, Tone.Mint, 20),
    FanItem(R.drawable.ic_cast, Tone.Primary, 0), FanItem(R.drawable.ic_wallpaper, Tone.Sun, 20),
)

@Composable
fun DiscoverBanner(title: String, note: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    PlainSurface(onClick, modifier.testTag("discover-banner"), true, TsuyuShapes.banner, TsuyuGradients.banner(Tone.Peach), source) {
        Row(
            Modifier.align(Alignment.CenterStart).fillMaxWidth().padding(start = 19.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            IconBadge(R.drawable.ic_explore, Tone.Peach, size = BadgeSize.Banner)
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Text(title, color = Tone.Peach.onContainer, style = TsuyuType.bodyL)
                Text(note, color = Tone.Peach.supporting, style = TsuyuType.labelM)
            }
            Box(Modifier.size(width = 170.dp, height = 70.dp)) {
                Fan.forEachIndexed { index, item ->
                    Box(
                        Modifier.offset(x = (40 * index).dp - 3.dp, y = item.top.dp - 3.dp).size(54.dp)
                            .background(Tone.Peach.container, item.tone.shape),
                        Alignment.Center,
                    ) {
                        Box(Modifier.size(48.dp).background(item.tone.accent, item.tone.shape), Alignment.Center) {
                            Icon(painterResource(item.icon), null, Modifier.size(22.dp), item.tone.onAccent)
                        }
                    }
                }
            }
        }
    }
}
