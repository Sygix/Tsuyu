/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.host

import androidx.compose.runtime.Stable
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.Section

enum class Move { OPEN, BACK, SECTION }

val Section.homeBlock: FocusKey get() = FocusKey("home-${name.lowercase()}")

@Stable
class TsuyuBackStack(
    val path: MutableList<Destination>,
    private val focused: MutableMap<String, String>,
    private val leave: () -> Unit,
) {
    var lastMove: Move? = null
        private set
    var homeShown = false
    val top: Destination get() = path.last()

    fun opener(destination: Destination): Destination? = path.getOrNull(path.indexOf(destination) - 1)

    fun focusOf(destination: Destination): FocusKey? = focused[destination.toString()]?.let(::FocusKey)

    fun focused(destination: Destination, key: FocusKey) {
        if (destination in path) focused[destination.toString()] = key.id
    }

    fun open(destination: Destination) {
        val known = path.indexOf(destination)
        if (known >= 0) return popTo(known)
        path += destination
        lastMove = Move.OPEN
    }

    fun back() {
        if (path.size > 1) popTo(path.lastIndex - 1) else if (homeShown) leave()
    }

    fun section(section: Section) {
        popTo(0)
        if (section == Section.HOME) {
            focused.remove(Home.toString())
        } else {
            focused[Home.toString()] = section.homeBlock.id
            path += section.top
        }
        lastMove = Move.SECTION
    }

    private fun popTo(index: Int) {
        if (index == path.lastIndex) return
        while (path.lastIndex > index) focused.remove(path.removeAt(path.lastIndex).toString())
        lastMove = Move.BACK
    }
}
