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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

@Composable
fun SettingTiles(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 155.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(TsuyuSpacing.l), content = content)
}

@Composable
fun SettingRows(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(TsuyuSpacing.s), content = content)
}

@Composable
fun SideActions(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 13.dp), Arrangement.spacedBy(TsuyuSpacing.m), content = content)
}

@Composable
fun StatusPanel(title: String, message: String, @DrawableRes icon: Int?, badge: Tone, tone: Tone = Tone.Neutral) {
    if (icon != null) return InfoPanel(title, icon, badge, body = message, tone = tone)
    InfoPanel {
        Row(horizontalArrangement = Arrangement.spacedBy(TsuyuSpacing.m), verticalAlignment = Alignment.CenterVertically) {
            LoadingVisual()
            Text(title, color = TsuyuColors.text, style = TsuyuType.titleL)
        }
        Text(message, color = TsuyuColors.muted, style = TsuyuType.bodyL)
    }
}

@Composable
fun SettingRow(
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    @DrawableRes leading: Int? = null,
    leadingColor: Color = TsuyuColors.muted,
) {
    val content: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(horizontal = 20.dp, vertical = 10.dp),
            Arrangement.spacedBy(TsuyuSpacing.m), Alignment.CenterVertically,
        ) {
            if (leading != null) Icon(painterResource(leading), null, Modifier.size(20.dp), leadingColor)
            Text(label, Modifier.weight(1f), TsuyuColors.text, style = TsuyuType.bodyL)
            if (value != null) Text(value, Modifier.widthIn(max = 240.dp), TsuyuColors.muted, textAlign = TextAlign.End, style = TsuyuType.bodyM)
        }
    }
    val source = remember { MutableInteractionSource() }
    if (onClick != null) {
        PlainSurface(onClick, modifier.fillMaxWidth(), true, TsuyuShapes.pill, SolidColor(TsuyuColors.surface), source) { content() }
    } else {
        Box(modifier.background(TsuyuColors.surface, TsuyuShapes.pill).semantics(mergeDescendants = true) {}) { content() }
    }
}

@Composable
fun RowNote(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(horizontal = TsuyuSpacing.xl), TsuyuColors.muted, style = TsuyuType.bodyM)
}

@Composable
fun QrNote(content: String, label: String, modifier: Modifier = Modifier, dispatcher: CoroutineDispatcher = Dispatchers.Default) {
    Row(
        modifier.fillMaxWidth().background(TsuyuColors.surfaceHigh, TsuyuShapes.card).padding(TsuyuSpacing.m),
        Arrangement.spacedBy(TsuyuSpacing.l), Alignment.CenterVertically,
    ) {
        QrImage(content, content, size = 80.dp, dispatcher = dispatcher)
        Text(label, color = TsuyuColors.text, style = TsuyuType.titleM)
    }
}

@Composable
fun QrPage(
    content: String,
    modifier: Modifier = Modifier,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    details: @Composable ColumnScope.() -> Unit,
) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(40.dp), Alignment.CenterVertically) {
        QrCard(content, content, modifier, dispatcher)
        Column(Modifier.weight(1f), Arrangement.spacedBy(TsuyuSpacing.m), content = details)
    }
}

@Composable
fun AboutPanel(eyebrow: String, name: String, author: String, address: String) {
    InfoPanel(Modifier.testTag("about").semantics(mergeDescendants = true) {}, tone = null) {
        Text(eyebrow, color = TsuyuColors.muted, style = TsuyuType.bodyM)
        Signature(name, author, address)
    }
}

@Composable
fun Signature(name: String, author: String, address: String? = null, mascot: MascotSize = MascotSize.Card) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        MascotBadge(size = mascot)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, color = TsuyuColors.text, style = TsuyuType.titleM)
            Text(author, color = TsuyuColors.text, style = TsuyuType.bodyM)
            if (address != null) Text(address, color = TsuyuColors.primary, style = TsuyuType.bodyM)
        }
    }
}
