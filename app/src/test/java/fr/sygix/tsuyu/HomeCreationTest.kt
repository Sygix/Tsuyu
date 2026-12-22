/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.distribution.Distribution
import fr.sygix.tsuyu.language.awaitLanguageRelease
import fr.sygix.tsuyu.start.forgetGraph
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeCreationTest {
    @After fun reset() { awaitLanguageRelease(); forgetGraph() }

    @Test fun homeCreatedRunsOncePerViewModelAndNotOnRecreation() {
        val graph = TsuyuGraph.get(ApplicationProvider.getApplicationContext<Context>())
        var created = 0
        val counting = object : Distribution by graph.distribution {
            override fun homeCreated() { created++ }
        }
        TsuyuGraph::class.java.getDeclaredField("distribution").apply { isAccessible = true }.set(graph, counting)

        val first = Robolectric.buildActivity(MainActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, created)
        val original = first.get()
        first.recreate()
        shadowOf(Looper.getMainLooper()).idle()
        assertNotSame(original, first.get())
        assertEquals(1, created)
        first.pause().stop().destroy()

        val second = Robolectric.buildActivity(MainActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, created)
        second.pause().stop().destroy()
    }
}
