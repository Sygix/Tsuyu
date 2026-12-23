/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object QrCode {
    fun bitmap(text: String, size: Int, margin: Int = 2): Bitmap {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to margin))
        val pixels = IntArray(size * size) { index -> if (matrix[index % size, index / size]) DARK else LIGHT }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    private const val DARK = Color.BLACK
    private val LIGHT = Color.rgb(0xE6, 0xED, 0xF5)
}

sealed interface QrState {
    data object Pending : QrState
    data object Failed : QrState
    class Ready(val bitmap: ImageBitmap) : QrState
}

@Composable
fun rememberQrCode(content: String, size: Int, dispatcher: CoroutineDispatcher = Dispatchers.Default): QrState = key(content, size) {
    val state by produceState<QrState>(QrState.Pending) {
        value = withContext(dispatcher) {
            try {
                QrState.Ready(QrCode.bitmap(content, size).asImageBitmap())
            } catch (_: WriterException) {
                QrState.Failed
            } catch (_: IllegalArgumentException) {
                QrState.Failed
            }
        }
    }
    state
}

@Composable
fun rememberQrBitmap(content: String, size: Int, dispatcher: CoroutineDispatcher = Dispatchers.Default): ImageBitmap? =
    (rememberQrCode(content, size, dispatcher) as? QrState.Ready)?.bitmap
