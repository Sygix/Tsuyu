/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R

@Composable
fun ScreenMessage(
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    visual: @Composable () -> Unit = { MascotBadge() },
    action: (@Composable () -> Unit)? = null,
) {
    Column(modifier.testTag("screen-message").fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        visual()
        Text(title, Modifier.padding(top = 12.dp), TsuyuColors.text, textAlign = TextAlign.Center, style = TsuyuType.titleL)
        if (message != null) {
            Text(message, Modifier.widthIn(max = 600.dp), TsuyuColors.muted, textAlign = TextAlign.Center, style = TsuyuType.bodyL)
        }
        if (action != null) Box(Modifier.padding(top = 47.dp).widthIn(min = 200.dp), propagateMinConstraints = true) { action() }
    }
}

@Composable
fun LoadingVisual(modifier: Modifier = Modifier) {
    val turn by rememberInfiniteTransition(label = "loading").animateFloat(
        0f, 360f, infiniteRepeatable(tween(TsuyuMotion.LOADING_TURN_MILLIS, easing = LinearEasing)), label = "turn",
    )
    Icon(
        painterResource(R.drawable.ic_progress_activity), null,
        modifier.testTag("loading").size(48.dp).graphicsLayer { rotationZ = turn }, TsuyuColors.primary,
    )
}
