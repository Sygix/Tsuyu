/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text

@Composable
fun ConfirmPanel(title: String, message: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit) {
    Column(
        modifier.width(480.dp).background(TsuyuGradients.panel, TsuyuShapes.hero).padding(horizontal = 40.dp, vertical = 24.dp),
        Arrangement.spacedBy(TsuyuSpacing.l), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(100.dp), Alignment.Center) { MascotBadge() }
        Text(title, color = TsuyuColors.text, style = TsuyuType.headline)
        Text(message, color = TsuyuColors.muted, textAlign = TextAlign.Center, style = TsuyuType.bodyM)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(TsuyuSpacing.xl), content = actions)
    }
}
