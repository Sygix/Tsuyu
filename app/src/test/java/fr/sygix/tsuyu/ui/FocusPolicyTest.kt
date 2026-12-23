/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FocusPolicyTest {
    private fun neighbour(wanted: String?, before: String, after: String) =
        FocusPolicy.neighbour(wanted, before.map(Char::toString), after.map(Char::toString)) { "fallback" }

    @Test fun aRemainingItemIsKeptEvenWhenItMovedOrWasNotListedBefore() {
        assertEquals("b", neighbour("b", "abc", "abc"))
        assertEquals("b", neighbour("b", "abc", "cba"))
        assertEquals("b", neighbour("b", "", "ab"))
    }

    @Test fun aRemovedItemGivesWayToTheNextRemainingOne() {
        assertEquals("c", neighbour("b", "abc", "ac"))
        assertEquals("d", neighbour("b", "abcd", "ad"))
        assertEquals("b", neighbour("a", "abc", "bc"))
        assertEquals("c", neighbour("b", "abcd", "dca"))
    }

    @Test fun withoutALaterItemTheNearestEarlierOneIsTakenInsteadOfWrappingToTheFirst() {
        assertEquals("c", neighbour("d", "abcd", "abc"))
        assertEquals("b", neighbour("c", "abcd", "ab"))
        assertEquals("c", neighbour("d", "abcd", "cba"))
    }

    @Test fun theFallbackIsUsedOnlyWhenNoFormerNeighbourRemains() {
        assertEquals("fallback", neighbour("b", "abc", ""))
        assertEquals("fallback", neighbour("b", "abc", "xy"))
        assertEquals("fallback", neighbour("x", "abc", "abc"))
        assertEquals("fallback", neighbour(null, "abc", "abc"))
        assertEquals("fallback", neighbour(null, "", ""))
        assertNull(FocusPolicy.neighbour(1, listOf(1), emptyList<Int?>()) { null })
        assertEquals("b", FocusPolicy.neighbour("a", listOf("a", "b"), listOf("b")) { error("Fallback must stay unused") })
    }

    @Test fun aStaticListNeedsOnlyItsCurrentItems() {
        assertEquals("b", FocusPolicy.neighbour("b", after = listOf("a", "b")) { "fallback" })
        assertEquals("fallback", FocusPolicy.neighbour("x", after = listOf("a", "b")) { "fallback" })
    }

    @Test fun theFallbackKnowsWhetherTheWantedKeyWasListed() {
        fun fallback(wanted: String?) = FocusPolicy.neighbour(wanted, listOf("a", "b"), listOf("c")) { known -> if (known) "chip" else "first" }
        assertEquals("chip", fallback("a"))
        assertEquals("first", fallback("x"))
        assertEquals("first", fallback(null))
    }
}
