/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

class CatalogSourceTest {
    @Test fun entriesAreBuiltOncePerSnapshot() {
        val app = CatalogApp("sample.app", "Sample", "Summary", URI("https://example.org/app"), CatalogCategory.TOOLS)
        val source = CatalogSource(CatalogRepository.official, CatalogSnapshot(listOf(app), 1))
        assertEquals(listOf(CatalogEntry(CatalogRepository.official, app)), source.entries)
        assertSame(source.entries, source.entries)
        assertTrue(source.copy(snapshot = null).entries.isEmpty())
    }
}
