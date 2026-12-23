/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.host

import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.Section
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TsuyuBackStackTest {
    private var left = 0
    private val stack = TsuyuBackStack(mutableListOf(Home), mutableMapOf()) { left++ }

    @Test fun aDetailOpenedFromAHomeCardReturnsToThatCard() {
        stack.focused(Home, FocusKey("card-10023"))
        stack.open(ApplicationDetail(10023))
        assertEquals(Home, stack.opener(ApplicationDetail(10023)))
        stack.back()
        assertEquals(Home, stack.top)
        assertEquals(FocusKey("card-10023"), stack.focusOf(Home))
        assertEquals(Move.BACK, stack.lastMove)
    }

    @Test fun backReturnsToEachOpenerInTurnAndForgetsTheScreenItLeaves() {
        stack.section(Section.SETTINGS)
        stack.focused(SettingsOverview, FocusKey("details"))
        stack.open(SettingsDetails)
        stack.focused(SettingsDetails, FocusKey("author"))
        stack.open(SettingsAuthor)
        assertEquals(SettingsDetails, stack.opener(SettingsAuthor))
        stack.back()
        assertEquals(FocusKey("author"), stack.focusOf(SettingsDetails))
        stack.back()
        assertEquals(FocusKey("details"), stack.focusOf(SettingsOverview))
        assertNull(stack.focusOf(SettingsDetails))
    }

    @Test fun aRailEntryResetsThePathToHomeAndThatSection() {
        stack.focused(Home, FocusKey("card-10023"))
        stack.open(ApplicationDetail(10023))
        stack.section(Section.DISCOVER)
        assertEquals(listOf(Home, DiscoverList), stack.path)
        assertEquals(Section.DISCOVER.homeBlock, stack.focusOf(Home))
        assertEquals(Move.SECTION, stack.lastMove)
        stack.section(Section.HOME)
        assertEquals(listOf(Home), stack.path)
        assertNull(stack.focusOf(Home))
    }

    @Test fun openingAScreenAlreadyInThePathReturnsToIt() {
        stack.section(Section.APPLICATIONS)
        stack.open(ApplicationDetail(1))
        stack.open(ApplicationsList)
        assertEquals(listOf(Home, ApplicationsList), stack.path)
    }

    @Test fun onlyABackMadeWhileHomeIsShownLeaves() {
        stack.section(Section.HELP)
        stack.back()
        stack.back()
        assertEquals(listOf(Home), stack.path)
        assertEquals(0, left)
        stack.homeShown = true
        stack.back()
        assertEquals(1, left)
        assertEquals(listOf(Home), stack.path)
    }

    @Test fun aLeftScreenNoLongerRecordsItsFocus() {
        stack.open(HelpOverview)
        stack.back()
        stack.focused(HelpOverview, FocusKey("late"))
        assertNull(stack.focusOf(HelpOverview))
    }
}
