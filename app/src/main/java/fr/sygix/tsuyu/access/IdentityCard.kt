/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.theme.Tone
import fr.sygix.tsuyu.ui.theme.TsuyuColors
import fr.sygix.tsuyu.ui.theme.TsuyuGradients
import fr.sygix.tsuyu.ui.theme.TsuyuShapes
import fr.sygix.tsuyu.ui.theme.TsuyuSpacing
import fr.sygix.tsuyu.ui.theme.TsuyuType
import fr.sygix.tsuyu.ui.theme.illustration

private const val COMPACT_ROWS = 3

@Composable
internal fun IdentityCard(title: String, body: String, apps: List<AccessApp>, tight: Boolean) {
    val shared = apps.size > 1
    val compact = apps.size > 2 || shared && tight
    val note = when {
        apps.size > COMPACT_ROWS -> stringResource(R.string.consent_group_count, apps.size)
        shared -> stringResource(R.string.consent_group)
        else -> null
    }
    Row(Modifier.padding(top = if (tight) 0.dp else TsuyuSpacing.xxl).fillMaxWidth(), Arrangement.SpaceBetween) {
        Column(Modifier.width(440.dp), Arrangement.spacedBy(TsuyuSpacing.m)) {
            Text(title, color = TsuyuColors.text, style = TsuyuType.display)
            Text(body, color = TsuyuColors.muted, style = TsuyuType.bodyL)
            if (compact && note != null) Text(note, color = TsuyuColors.text, style = TsuyuType.bodyM)
        }
        Column(
            Modifier.width(280.dp).heightIn(min = 180.dp).clip(TsuyuShapes.hero)
                .background(if (shared) illustration(Tone.Mint, Tone.Primary) else TsuyuGradients.banner(Tone.Primary))
                .padding(TsuyuSpacing.l),
            Arrangement.spacedBy(TsuyuSpacing.s, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            if (!compact) Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                apps.forEach { app ->
                    Column(Modifier.weight(1f), Arrangement.spacedBy(TsuyuSpacing.xs), Alignment.CenterHorizontally) {
                        Picture(app, if (shared || tight) 60.dp else 85.dp)
                        Names(app, lines = 2, TextAlign.Center)
                    }
                }
            } else apps.take(COMPACT_ROWS).forEach { app ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(TsuyuSpacing.s), Alignment.CenterVertically) {
                    Picture(app, 32.dp)
                    Column { Names(app, lines = 1, TextAlign.Start) }
                }
            }
            if (!compact && note != null) Text(note, color = TsuyuColors.focus, textAlign = TextAlign.Center, style = TsuyuType.bodyM)
        }
    }
}

@Composable
private fun Picture(app: AccessApp, size: Dp) {
    Image(remember(app.icon) { app.icon.asImageBitmap() }, null, Modifier.size(size))
}

@Composable
private fun Names(app: AccessApp, lines: Int, align: TextAlign) {
    Text(
        app.name, color = TsuyuColors.focus, textAlign = align, maxLines = lines, overflow = TextOverflow.Ellipsis,
        style = TsuyuType.bodyL.copy(fontWeight = FontWeight.SemiBold),
    )
    if (app.packageName != app.name) Text(
        app.packageName, color = TsuyuColors.focus, textAlign = align, maxLines = lines, overflow = TextOverflow.Ellipsis, style = TsuyuType.labelM,
    )
}
