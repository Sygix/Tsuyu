/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text

@Composable
fun InfoPanel(modifier: Modifier = Modifier, tone: Tone? = Tone.Neutral, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.testTag("info-panel").fillMaxWidth()
            .background(tone?.let { TsuyuGradients.hero(it.container, TsuyuGradients.heroEnd(it)) } ?: SolidColor(TsuyuColors.surface), TsuyuShapes.banner)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.m),
        content = content,
    )
}

@Composable
fun InfoPanel(
    title: String,
    @DrawableRes icon: Int,
    badge: Tone,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    body: String? = null,
    tone: Tone = Tone.Neutral,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) = InfoPanel(modifier, tone) {
    Row(horizontalArrangement = Arrangement.spacedBy(TsuyuSpacing.m), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, badge, size = BadgeSize.Banner, shape = TsuyuShapes.cookie12)
        Column(Modifier.weight(1f)) {
            if (eyebrow != null) Text(eyebrow, color = tone.supporting, style = TsuyuType.labelM)
            Text(title, color = tone.onContainer, style = TsuyuType.titleL)
        }
    }
    if (body != null) Text(body, color = tone.supporting, style = TsuyuType.bodyL)
    if (content != null) Column(verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.xs), content = content)
}

@Composable
fun SplitContent(
    modifier: Modifier = Modifier,
    main: @Composable ColumnScope.() -> Unit,
    side: @Composable ColumnScope.() -> Unit,
) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(TsuyuSpacing.xl)) {
        Column(Modifier.weight(25f), Arrangement.spacedBy(TsuyuSpacing.l), content = main)
        Column(Modifier.weight(14f), Arrangement.spacedBy(TsuyuSpacing.m), content = side)
    }
}

@Composable
fun ChoiceRow(label: String, @DrawableRes icon: Int, tone: Tone, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    PlainSurface(onClick, modifier.testTag("choice-row"), true, TsuyuShapes.tile, SolidColor(TsuyuColors.surface), source) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(horizontal = 14.dp, vertical = 16.dp),
            Arrangement.spacedBy(TsuyuSpacing.m), Alignment.CenterVertically,
        ) {
            IconBadge(icon, tone, size = BadgeSize.App, shape = TsuyuShapes.cookie9)
            Text(label, Modifier.weight(1f), TsuyuColors.text, style = TsuyuType.bodyL)
        }
    }
}

@Composable
fun AppHeader(
    name: String,
    note: String,
    tone: Tone,
    modifier: Modifier = Modifier,
    letter: String = name.trim().take(1),
    leading: @Composable () -> Unit = { AppAvatar(letter, tone, size = BadgeSize.Header) },
) {
    Row(
        modifier.testTag("app-header").fillMaxWidth().heightIn(min = 120.dp).background(TsuyuGradients.header(tone), TsuyuShapes.hero)
            .padding(horizontal = 28.dp, vertical = 16.dp),
        Arrangement.spacedBy(23.dp), Alignment.CenterVertically,
    ) {
        leading()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.xs)) {
            Text(name, color = TsuyuColors.text, style = TsuyuType.display)
            Text(note, color = TsuyuColors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TsuyuType.bodyL)
        }
    }
}

@Composable
fun PanelRow(
    title: String,
    note: String,
    @DrawableRes icon: Int,
    tone: Tone,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.testTag("panel-row").fillMaxWidth().background(TsuyuColors.surface, TsuyuShapes.tile).padding(14.dp),
        Arrangement.spacedBy(TsuyuSpacing.m), Alignment.CenterVertically,
    ) {
        IconBadge(icon, tone, shape = TsuyuShapes.cookie9)
        Column(Modifier.weight(1f), Arrangement.spacedBy(TsuyuSpacing.xs)) {
            Text(title, color = TsuyuColors.text, style = TsuyuType.titleM)
            Text(note, color = TsuyuColors.muted, style = TsuyuType.labelM)
        }
        actions()
    }
}

@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    hint: String,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    val keyboard = LocalSoftwareKeyboardController.current
    Column(verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.s)) {
        Text(label, color = TsuyuColors.muted, style = TsuyuType.labelL)
        BasicTextField(
            value, onValueChange,
            modifier.fillMaxWidth().tsuyuFocus(source, TsuyuShapes.card).onPreviewKeyEvent {
                val center = it.key == Key.DirectionCenter
                if (center && it.type == KeyEventType.KeyUp && enabled) keyboard?.show()
                center
            }.semantics { contentDescription = label },
            readOnly = !enabled,
            singleLine = true,
            textStyle = TsuyuType.bodyL.copy(color = TsuyuColors.text),
            cursorBrush = SolidColor(TsuyuColors.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                keyboard?.hide()
                onDone()
            }),
            interactionSource = source,
            decorationBox = { field ->
                Box(Modifier.heightIn(min = 56.dp).background(TsuyuColors.surfaceHigh, TsuyuShapes.card).padding(horizontal = 18.dp, vertical = 14.dp), Alignment.CenterStart) {
                    if (value.isEmpty()) Text(hint, color = TsuyuColors.muted, style = TsuyuType.bodyL)
                    field()
                }
            },
        )
    }
}
