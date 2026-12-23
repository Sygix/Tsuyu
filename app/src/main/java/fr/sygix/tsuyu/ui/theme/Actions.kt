/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.IconButtonDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

enum class ActionVariant(
    internal val container: Color,
    internal val content: Color,
    internal val badge: Color,
    internal val onBadge: Color,
) {
    Primary(TsuyuColors.surfaceHigh, TsuyuColors.text, TsuyuColors.primary, TsuyuColors.background),
    Danger(TsuyuColors.surfaceHigh, TsuyuColors.text, TsuyuColors.error, TsuyuColors.background),
    Text(Color.Transparent, TsuyuColors.primary, Color.Transparent, TsuyuColors.primary),
    Hero(TsuyuColors.primary, TsuyuColors.onPrimary, TsuyuColors.onPrimary, TsuyuColors.primary),
}

private val UnderlineGap = 4.dp
private val UnderlineWidth = 2.dp

@Composable
fun ActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ActionVariant = ActionVariant.Primary,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    badgeTone: Tone? = null,
) {
    val source = remember { MutableInteractionSource() }
    val text = variant == ActionVariant.Text
    val focused by source.collectIsFocusedAsState()
    val shadow = if (variant == ActionVariant.Hero) TsuyuColors.primary else Color.Black
    Button(
        onClick, modifier.testTag("action-button").heightIn(min = if (text) 36.dp else 56.dp)
            .then(if (text) Modifier.pressable(focused, enabled) else Modifier.tsuyuFocus(source, TsuyuShapes.pill, shadow, enabled)),
        enabled = enabled,
        shape = ButtonDefaults.shape(TsuyuShapes.pill),
        colors = FlatButtonDefaults.colors(variant.container, variant.content),
        scale = FlatButtonDefaults.scale,
        border = FlatButtonDefaults.border(),
        glow = FlatButtonDefaults.glow,
        contentPadding = if (text) PaddingValues(horizontal = 8.dp, vertical = 6.dp) else PaddingValues(13.5.dp, 9.5.dp, 14.dp, 9.5.dp),
        interactionSource = source,
    ) {
        if (icon != null) {
            Box(Modifier.size(if (text) 18.dp else BadgeSize.Action.box).background(badgeTone?.accent ?: variant.badge, TsuyuShapes.clover4), Alignment.Center) {
                Icon(painterResource(icon), null, Modifier.size(BadgeSize.Action.icon), badgeTone?.onAccent ?: variant.onBadge)
            }
            Spacer(Modifier.width(10.dp))
        }
        Box(Modifier.weight(1f, fill = false).heightIn(min = if (text) 18.dp else BadgeSize.Action.box), Alignment.CenterStart) {
            if (text) UnderlinedLabel(label, focused)
            else Text(label, style = TsuyuType.bodyL.copy(fontWeight = if (variant == ActionVariant.Hero) FontWeight.SemiBold else FontWeight.Medium))
        }
    }
}

@Composable
private fun UnderlinedLabel(label: String, focused: Boolean) {
    val visibility by animateFloatAsState(if (focused) 1f else 0f, TsuyuMotion.focus(), label = "underline")
    var lines by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        label,
        Modifier.drawBehind {
            val shown = lines ?: return@drawBehind
            repeat(shown.lineCount) { line ->
                val y = shown.getLineBaseline(line) + UnderlineGap.toPx()
                drawLine(
                    TsuyuColors.focus, Offset(shown.getLineLeft(line), y), Offset(shown.getLineRight(line), y), UnderlineWidth.toPx(), alpha = visibility,
                )
            }
        },
        color = lerp(TsuyuColors.primary, TsuyuColors.focus, visibility), onTextLayout = { lines = it }, style = TsuyuType.bodyL,
    )
}

@Composable
fun RoundIconButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    IconButton(
        onClick, modifier.testTag("icon-button").size(36.dp).tsuyuFocus(source, TsuyuShapes.pill, enabled = enabled),
        enabled = enabled,
        shape = IconButtonDefaults.shape(TsuyuShapes.pill),
        colors = FlatButtonDefaults.colors(TsuyuColors.surfaceHigh, TsuyuColors.primary),
        scale = FlatButtonDefaults.scale,
        border = FlatButtonDefaults.border(),
        glow = FlatButtonDefaults.glow,
        interactionSource = source,
    ) { Icon(painterResource(icon), description, Modifier.size(20.dp)) }
}

@Composable
fun ActionTile(
    label: String,
    onClick: () -> Unit,
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    note: String? = null,
    tone: Tone = Tone.Primary,
    enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    PlainSurface(onClick, modifier.testTag("action-tile"), enabled, TsuyuShapes.card, SolidColor(TsuyuColors.surfaceHigh), source) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconBadge(icon, tone, shape = TsuyuShapes.cookie9)
            Text(label, Modifier.padding(top = 6.dp), TsuyuColors.text, style = TsuyuType.titleM)
            if (note != null) Text(note, color = TsuyuColors.muted, style = TsuyuType.labelM)
        }
    }
}

fun actionGridColumns(count: Int): Int = when {
    count <= 4 -> count.coerceAtLeast(1)
    count <= 6 -> 3
    else -> 4
}

@Composable
fun <T> ActionGrid(
    items: List<T>,
    modifier: Modifier = Modifier,
    columns: Int = actionGridColumns(items.size),
    itemKey: (T) -> Any? = { it },
    tile: @Composable (item: T, modifier: Modifier) -> Unit,
) {
    Layout({ items.forEach { key(itemKey(it)) { tile(it, Modifier) } } }, modifier.testTag("action-grid")) { tiles, constraints ->
        val gap = TsuyuSpacing.m.roundToPx()
        val cell = (constraints.maxWidth - gap * (columns - 1)) / columns
        val rows = tiles.chunked(columns).map { row ->
            val height = row.maxOf { it.maxIntrinsicHeight(cell) }
            row.map { it.measure(Constraints.fixed(cell, height)) }
        }
        val height = rows.sumOf { it.first().height } + gap * (rows.size - 1).coerceAtLeast(0)
        layout(constraints.maxWidth, constraints.constrainHeight(height)) {
            var top = 0
            rows.forEach { row ->
                row.forEachIndexed { column, tile -> tile.placeRelative(column * (cell + gap), top) }
                top += row.first().height + gap
            }
        }
    }
}

@Composable
internal fun PlainSurface(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    shape: Shape,
    fill: Brush,
    source: MutableInteractionSource,
    content: @Composable BoxScope.() -> Unit,
) {
    val clear = Color.Transparent
    val text = TsuyuColors.text
    Surface(
        onClick, modifier.semantics { role = Role.Button }.tsuyuFocus(source, shape, enabled = enabled).background(fill, shape, if (enabled) 1f else 0.6f), enabled = enabled,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(clear, text, clear, text, clear, text, clear, text),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 1f),
        interactionSource = source,
        content = content,
    )
}
