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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fr.sygix.tsuyu.ui.rememberQrBitmap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

@Composable
fun QrImage(
    content: String,
    description: String,
    modifier: Modifier = Modifier,
    size: Dp = 180.dp,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    val bitmap = rememberQrBitmap(content, with(LocalDensity.current) { size.roundToPx() }, dispatcher)
    val frame = modifier.size(size).clip(TsuyuShapes.card)
    if (bitmap == null) Box(frame.background(TsuyuColors.surfaceHighest).testTag("qr-placeholder"))
    else Image(bitmap, description, frame.testTag("qr-image"))
}
