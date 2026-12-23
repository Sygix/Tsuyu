/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.DrawerState
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.Icon
import androidx.tv.material3.ModalNavigationDrawer
import androidx.tv.material3.SelectableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.tv.material3.rememberDrawerState
import fr.sygix.tsuyu.R

data class RailEntry<T>(val key: T, val label: String, @DrawableRes val icon: Int)

private const val BRAND_NATIVE = "梅雨"

@Composable
fun <T> Rail(
    entries: List<RailEntry<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    state: DrawerState = rememberDrawerState(DrawerValue.Closed),
    enabled: Boolean = true,
    onFocused: (T?) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val active = remember { FocusRequester() }
    val scrim = animateFloatAsState(if (state.currentValue == DrawerValue.Open) 1f else 0f, TsuyuMotion.navigation(), label = "scrim")
    ModalNavigationDrawer(
        drawerContent = { value ->
            val expanded = value == DrawerValue.Open
            Column(
                Modifier.padding(start = TsuyuSpacing.railStart, top = TsuyuSpacing.safeVertical, bottom = TsuyuSpacing.safeVertical, end = 12.dp)
                    .testTag("rail").width(if (expanded) 200.dp else 60.dp).fillMaxHeight()
                    .background(if (expanded) TsuyuGradients.panel else SolidColor(TsuyuColors.surface), TsuyuShapes.rail)
                    .onFocusChanged { if (!it.hasFocus) onFocused(null) }
                    .focusProperties {
                        onEnter = { if (enabled) active.requestFocus() }
                        onExit = { if (requestedFocusDirection == FocusDirection.Up || requestedFocusDirection == FocusDirection.Down) cancelFocusChange() }
                    }.focusGroup()
                    .padding(start = 8.dp, end = 8.dp, top = 28.5.dp),
                Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.padding(start = 2.5.dp).height(74.5.dp), Arrangement.spacedBy(10.dp), Alignment.Top) {
                    MascotBadge(size = MascotSize.Rail)
                    if (expanded) {
                        Row(Modifier.height(38.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                            Text(stringResource(R.string.app_name), color = TsuyuColors.primary, style = TsuyuType.titleM)
                            Text(BRAND_NATIVE, color = TsuyuColors.muted, style = TsuyuType.labelM)
                        }
                    }
                }
                entries.forEach { entry ->
                    RailItem(
                        entry.label, entry.icon, entry.key == selected, expanded, { onSelect(entry.key) },
                        (if (entry.key == selected) Modifier.focusRequester(active) else Modifier)
                            .onFocusChanged { if (it.isFocused) onFocused(entry.key) },
                        enabled,
                    )
                }
            }
        },
        modifier = modifier,
        drawerState = state,
        scrimBrush = SolidColor(Color.Transparent),
    ) {
        content()
        Canvas(Modifier.fillMaxSize()) { if (scrim.value > 0f) drawRect(TsuyuColors.scrim, alpha = scrim.value) }
    }
}

@Composable
fun RailItem(
    label: String,
    @DrawableRes icon: Int,
    selected: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    val rest = Color.Transparent
    val text = TsuyuColors.text
    val chosen = TsuyuColors.primary
    val onChosen = TsuyuColors.onPrimary
    Surface(
        selected, onClick,
        modifier.testTag("rail-item").alpha(if (enabled) 1f else 0.45f)
            .width(if (expanded) 184.dp else 44.dp).heightIn(min = 44.dp).tsuyuFocus(source, TsuyuShapes.pill, enabled = enabled),
        enabled = enabled,
        shape = SelectableSurfaceDefaults.shape(TsuyuShapes.pill),
        colors = SelectableSurfaceDefaults.colors(
            containerColor = rest, contentColor = text, focusedContainerColor = rest, focusedContentColor = text,
            pressedContainerColor = rest, pressedContentColor = text, selectedContainerColor = chosen, selectedContentColor = onChosen,
            disabledContainerColor = if (selected) chosen else rest, disabledContentColor = if (selected) onChosen else text,
            focusedSelectedContainerColor = chosen, focusedSelectedContentColor = onChosen,
            pressedSelectedContainerColor = chosen, pressedSelectedContentColor = onChosen,
        ),
        scale = SelectableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 1f, focusedSelectedScale = 1f, pressedSelectedScale = 1f),
        interactionSource = source,
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 10.dp, end = if (expanded) 6.dp else 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Icon(painterResource(icon), if (expanded) null else label, Modifier.size(24.dp), if (selected) onChosen else TsuyuColors.muted)
            if (expanded) Text(label, style = TsuyuType.bodyM)
        }
    }
}
