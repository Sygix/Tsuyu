/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import fr.sygix.tsuyu.clients.readableLabel

private const val ICON_SIZE = 192

data class AccessApp(val name: String, val icon: Bitmap, val packageName: String = name)

internal fun PackageManager.accessApp(name: String): AccessApp = try {
    val info = getApplicationInfo(name, 0)
    AccessApp(readableLabel(info.loadLabel(this)) ?: name, info.loadIcon(this).toBitmap(ICON_SIZE, ICON_SIZE), name)
} catch (missing: PackageManager.NameNotFoundException) {
    AccessApp(name, defaultActivityIcon.toBitmap(ICON_SIZE, ICON_SIZE))
}
