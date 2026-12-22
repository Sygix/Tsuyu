/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.language

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf

internal fun awaitLanguageRelease() {
    val gateway = AndroidAppLanguageGateway(ApplicationProvider.getApplicationContext<Context>())
    val read = CoroutineScope(Dispatchers.Default).async { gateway.current() }
    while (!read.isCompleted) shadowOf(Looper.getMainLooper()).idle()
    runBlocking { read.await() }
}
