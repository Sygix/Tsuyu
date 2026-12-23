/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

internal data class IdentitySight(
    private val identity: Identity? = null,
    private val height: Int = 0,
    private val seen: List<IntRange> = emptyList(),
) {
    fun saw(shown: Identity, total: Int, part: IntRange): IdentitySight {
        if (total <= 0 || part.isEmpty()) return this
        val known = if (shown == identity && total == height) seen else emptyList()
        val merged = (known + listOf(part)).sortedBy { it.first }.fold(emptyList<IntRange>()) { parts, next ->
            val last = parts.lastOrNull()
            if (last != null && next.first <= last.last + 1) parts.dropLast(1) + listOf(last.first..maxOf(last.last, next.last))
            else parts + listOf(next)
        }
        return IdentitySight(shown, total, merged)
    }

    fun covers(current: Identity): Boolean = current == identity && seen.any { it.first <= 0 && it.last >= height - 1 }
}
