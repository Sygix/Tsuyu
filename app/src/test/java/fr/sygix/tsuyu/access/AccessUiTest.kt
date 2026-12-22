/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class AccessUiTest {
    private class CountingRows : AbstractList<AccessRow>() {
        var reads = 0
        override val size: Int get() { reads++; return 1 }
        override fun get(index: Int) = AccessRow(10001, emptyList())
    }

    @Test fun presentationIsBuiltOnFirstReadOnly() {
        val rows = CountingRows()
        val ui = AccessUi(loading = false, rows = rows)
        assertEquals(0, rows.reads)
        val presentation = ui.presentation
        assertEquals("revoke-10001", presentation.controls.first().id)
        assertSame(presentation, ui.presentation)
    }

    @Test fun equalityIgnoresWhetherThePresentationWasRead() {
        val read = AccessUi(loading = false, rows = listOf(AccessRow(10001, emptyList())))
        val unread = read.copy()
        assertEquals(read, unread)
        read.presentation
        assertEquals(read, unread)
        assertEquals(unread, read)
        assertEquals(read.hashCode(), unread.hashCode())
        assertEquals(read.presentation, unread.presentation)
    }
}
