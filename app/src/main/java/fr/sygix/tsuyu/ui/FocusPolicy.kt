/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

object FocusPolicy {
    fun <T> neighbour(wanted: T?, before: List<T>, after: List<T>, fallback: () -> T): T {
        val index = before.indexOf(wanted)
        val nearest = if (index < 0) emptyList() else before.drop(index + 1) + before.take(index).asReversed()
        val remaining = after.toSet()
        return after.firstOrNull { it == wanted } ?: nearest.firstOrNull { it in remaining } ?: fallback()
    }
}
