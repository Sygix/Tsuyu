/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import fr.sygix.tsuyu.ui.QrState
import fr.sygix.tsuyu.ui.rememberQrCode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

@Composable
fun QrImage(
    content: String,
    description: String,
    modifier: Modifier = Modifier,
    size: Dp = 180.dp,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    onFailure: () -> Unit = {},
) {
    val state = rememberQrCode(content, with(LocalDensity.current) { size.roundToPx() }, dispatcher)
    val frame = modifier.size(size).clip(TsuyuShapes.card)
    when (state) {
        QrState.Pending -> Box(frame.background(TsuyuColors.surfaceHighest).testTag("qr-placeholder"))
        QrState.Failed -> {
            LaunchedEffect(content) { onFailure() }
            Box(frame.background(TsuyuColors.surfaceHighest).testTag("qr-failed"), Alignment.Center) {
                Icon(painterResource(Severity.Failure.icon), description, Modifier.size(48.dp), TsuyuColors.error)
            }
        }
        is QrState.Ready -> Image(state.bitmap, description, frame.testTag("qr-image"))
    }
}
