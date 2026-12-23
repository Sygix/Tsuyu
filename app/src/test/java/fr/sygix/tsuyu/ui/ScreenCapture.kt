/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import java.io.File

fun ComposeTestRule.capture(name: String) {
    val file = File("build/captures/$name.png").apply { parentFile!!.mkdirs() }
    val image = onRoot().captureToImage().asAndroidBitmap()
    file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
}
