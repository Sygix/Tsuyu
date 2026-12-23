/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R

enum class HintKey(@DrawableRes internal val icon: Int) {
    Left(R.drawable.ic_chevron_left),
    Right(R.drawable.ic_chevron_right),
    Vertical(R.drawable.ic_swap_vert),
    Horizontal(R.drawable.ic_swap_horiz),
    Center(R.drawable.ic_radio_button_checked),
    Back(R.drawable.ic_undo),
}

data class Hint(val key: HintKey, val label: String)

@Composable
fun HintBar(hints: List<Hint>, modifier: Modifier = Modifier) {
    Row(modifier.testTag("hint-bar"), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
        hints.forEach { hint ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(23.dp, 18.dp).background(TsuyuColors.surfaceHighest, TsuyuShapes.key), Alignment.Center) {
                    Icon(painterResource(hint.key.icon), null, Modifier.size(14.dp), TsuyuColors.text)
                }
                Text(hint.label, color = TsuyuColors.muted, style = TsuyuType.supportingAid)
            }
        }
    }
}
