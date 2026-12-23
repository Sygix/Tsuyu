/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.setup

import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import fr.sygix.tsuyu.clients.readableLabel

internal fun Activity.openingApplication(): String? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
    val name = launchedFromPackage?.takeIf { it != packageName } ?: return null
    return try { readableLabel(packageManager.getApplicationInfo(name, 0).loadLabel(packageManager)) ?: name }
    catch (_: PackageManager.NameNotFoundException) { null }
}
