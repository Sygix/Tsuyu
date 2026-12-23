/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap

private const val ICON_SIZE = 192
private const val LABEL_LENGTH = 80
private val joiners = setOf(0x200C, 0x200D)
private val blankLetters = setOf(0x115F, 0x1160, 0x2800, 0x3164, 0xFFA0)
private val removedTypes = setOf(Character.CONTROL, Character.FORMAT, Character.SURROGATE).map { it.toInt() }

data class AccessApp(val name: String, val icon: Bitmap, val packageName: String = name)

internal fun PackageManager.accessApp(name: String): AccessApp = try {
    val info = getApplicationInfo(name, 0)
    AccessApp(readableLabel(info.loadLabel(this)) ?: name, info.loadIcon(this).toBitmap(ICON_SIZE, ICON_SIZE), name)
} catch (missing: PackageManager.NameNotFoundException) {
    AccessApp(name, defaultActivityIcon.toBitmap(ICON_SIZE, ICON_SIZE))
}

internal fun readableLabel(label: CharSequence): String? {
    val characters = label.codePoints().toArray().map { if (isSpace(it)) ' '.code else it }
        .filter { it in joiners || it !in blankLetters && Character.getType(it) !in removedTypes }
    if (characters.none { it != ' '.code && it !in joiners && Character.getType(it) != Character.NON_SPACING_MARK.toInt() }) return null
    val text = characters.joinToString("") { String(Character.toChars(it)) }.replace(Regex(" +"), " ").trim()
    if (text.codePointCount(0, text.length) <= LABEL_LENGTH) return text
    return text.substring(0, text.offsetByCodePoints(0, LABEL_LENGTH)).trimEnd() + "…"
}

private fun isSpace(character: Int) = Character.isWhitespace(character) || Character.isSpaceChar(character)
