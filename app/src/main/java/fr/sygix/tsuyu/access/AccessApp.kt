/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap

private const val ICON_SIZE = 192

data class AccessApp(val name: String, val icon: Bitmap)

internal fun PackageManager.accessApp(name: String): AccessApp = try {
    val info = getApplicationInfo(name, 0)
    AccessApp(info.loadLabel(this).toString(), info.loadIcon(this).toBitmap(ICON_SIZE, ICON_SIZE))
} catch (missing: PackageManager.NameNotFoundException) {
    AccessApp(name, defaultActivityIcon.toBitmap(ICON_SIZE, ICON_SIZE))
}
