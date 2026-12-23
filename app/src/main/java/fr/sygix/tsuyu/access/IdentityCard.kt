/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.graphics.Bitmap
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import fr.sygix.tsuyu.ui.theme.Tone
import fr.sygix.tsuyu.ui.theme.TsuyuColors
import fr.sygix.tsuyu.ui.theme.TsuyuGradients
import fr.sygix.tsuyu.ui.theme.TsuyuShapes
import fr.sygix.tsuyu.ui.theme.TsuyuSpacing
import fr.sygix.tsuyu.ui.theme.TsuyuType
import fr.sygix.tsuyu.ui.theme.illustration

@Composable
internal fun IdentityCard(title: String, body: String, apps: List<Pair<String, Bitmap>>, group: String?) {
    Row(Modifier.padding(top = TsuyuSpacing.xxl).fillMaxWidth(), Arrangement.SpaceBetween) {
        Column(Modifier.width(440.dp), Arrangement.spacedBy(TsuyuSpacing.m)) {
            Text(title, color = TsuyuColors.text, style = TsuyuType.display)
            Text(body, color = TsuyuColors.muted, style = TsuyuType.bodyL)
        }
        Column(
            Modifier.width(280.dp).heightIn(min = 180.dp).clip(TsuyuShapes.hero)
                .background(if (group == null) TsuyuGradients.banner(Tone.Primary) else illustration(Tone.Mint, Tone.Primary))
                .padding(TsuyuSpacing.l),
            Arrangement.spacedBy(TsuyuSpacing.s, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            val icon = if (apps.size == 1) 85.dp else 60.dp
            apps.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                    row.forEach { (name, picture) ->
                        Column(Modifier.weight(1f), Arrangement.spacedBy(TsuyuSpacing.xs), Alignment.CenterHorizontally) {
                            Image(remember(picture) { picture.asImageBitmap() }, null, Modifier.size(icon))
                            Text(name, color = TsuyuColors.focus, textAlign = TextAlign.Center, style = TsuyuType.bodyL.copy(fontWeight = FontWeight.SemiBold))
                        }
                    }
                }
            }
            if (group != null) Text(group, color = TsuyuColors.focus, textAlign = TextAlign.Center, style = TsuyuType.bodyM)
        }
    }
}
