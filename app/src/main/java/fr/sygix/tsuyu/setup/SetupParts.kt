/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.theme.TsuyuColors
import fr.sygix.tsuyu.ui.theme.TsuyuShapes
import fr.sygix.tsuyu.ui.theme.TsuyuSpacing
import fr.sygix.tsuyu.ui.theme.TsuyuType
import fr.sygix.tsuyu.ui.theme.largeText

@Composable
internal fun StepProgress(label: String, step: Int, total: Int) {
    Row(Modifier.testTag("step-progress"), Arrangement.spacedBy(TsuyuSpacing.xl), Alignment.CenterVertically) {
        Text(label, color = TsuyuColors.primary, style = TsuyuType.labelL)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(total) { Box(Modifier.size(22.dp, 4.dp).background(if (it < step) TsuyuColors.primary else TsuyuColors.surfaceHighest, TsuyuShapes.pill)) }
        }
    }
}

@Composable
internal fun DialogExample(caption: String, title: String, always: String, allow: String, cancel: String) {
    val gap = if (largeText) TsuyuSpacing.m else TsuyuSpacing.xl
    Column(Modifier.clearAndSetSemantics { }.padding(horizontal = if (largeText) TsuyuSpacing.l else TsuyuSpacing.xxl), Arrangement.spacedBy(gap)) {
        Text(caption, color = TsuyuColors.muted, style = TsuyuType.labelM)
        Column(Modifier.background(TsuyuColors.surfaceHigh, TsuyuShapes.key).padding(TsuyuSpacing.m), Arrangement.spacedBy(gap)) {
            Text(title, Modifier.padding(start = TsuyuSpacing.s, top = TsuyuSpacing.s), TsuyuColors.text, style = TsuyuType.titleM)
            Marked("1") {
                Row(
                    Modifier.fillMaxWidth().background(TsuyuColors.mint.copy(alpha = 0.15f), TsuyuShapes.key)
                        .border(1.5.dp, TsuyuColors.mint, TsuyuShapes.key).padding(TsuyuSpacing.m),
                    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(18.dp).background(TsuyuColors.mint, RoundedCornerShape(TsuyuSpacing.xs)), Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_check), null, Modifier.size(14.dp), TsuyuColors.onMint)
                    }
                    Text(always, color = TsuyuColors.text, style = TsuyuType.labelM)
                }
            }
            Marked("2") {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(TsuyuSpacing.s)) {
                    val button = Modifier.weight(1f).heightIn(min = 48.dp)
                    Box(button.background(TsuyuColors.primary, TsuyuShapes.pill).border(2.dp, TsuyuColors.mint, TsuyuShapes.pill), Alignment.Center) {
                        Text(allow, color = TsuyuColors.onPrimary, style = TsuyuType.labelL)
                    }
                    Box(button.background(TsuyuColors.surfaceHighest, TsuyuShapes.pill), Alignment.Center) {
                        Text(cancel, color = TsuyuColors.muted, style = TsuyuType.labelL)
                    }
                }
            }
        }
    }
}

@Composable
private fun Marked(number: String, content: @Composable () -> Unit) {
    Box {
        content()
        Box(Modifier.offset((-26).dp, (-13).dp).size(28.dp).background(TsuyuColors.mint, TsuyuShapes.pill), Alignment.Center) {
            Text(number, color = TsuyuColors.onMint, style = TsuyuType.titleM)
        }
    }
}
