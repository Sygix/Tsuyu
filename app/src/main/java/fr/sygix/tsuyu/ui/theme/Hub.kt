/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text

object HubSizes {
    val hero = 160.dp
    val block = 107.dp
    val apps = 520.dp
    val underHeader = 5.dp
    val underHero = 6.dp
    val underApps = 8.dp
    val mainAction = 180.dp
    val otherAction = 160.dp
}

@Composable
fun NoticePill(text: String, @DrawableRes icon: Int, tone: Tone, modifier: Modifier = Modifier, accent: Color = tone.accent) {
    Row(
        modifier.testTag("notice").background(tone.container, TsuyuShapes.pill).padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(16.dp), accent)
        Text(text, color = tone.onContainer, style = TsuyuType.labelL)
    }
}

@Composable
fun BlockMessage(title: String, message: String, @DrawableRes icon: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.testTag("block-message").fillMaxWidth().background(TsuyuColors.surface, TsuyuShapes.card).padding(horizontal = 20.dp, vertical = 12.dp),
        Arrangement.spacedBy(TsuyuSpacing.l), Alignment.CenterVertically,
    ) {
        IconBadge(icon, Tone.Neutral)
        Column(verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.xs)) {
            Text(title, color = TsuyuColors.text, style = TsuyuType.titleM)
            Text(message, color = TsuyuColors.muted, style = TsuyuType.labelL)
        }
    }
}

@Composable
fun WaitingLine(text: String, tone: Tone, modifier: Modifier = Modifier) {
    Row(modifier.padding(top = 4.dp), Arrangement.spacedBy(TsuyuSpacing.s), Alignment.CenterVertically) {
        LoadingVisual(Modifier.size(24.dp))
        Text(text, color = tone.onContainer, style = TsuyuType.labelL)
    }
}
