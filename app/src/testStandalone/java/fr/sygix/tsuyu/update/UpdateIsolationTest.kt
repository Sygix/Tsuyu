/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.distribution.StandaloneDistribution
import fr.sygix.tsuyu.start.forgetGraph
import fr.sygix.tsuyu.start.saturate
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateIsolationTest {
    @After fun reset() = forgetGraph()

    @Test fun updateCheckCompletesWhileServerCallsHoldTheSharedPool() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val graph = TsuyuGraph.get(context)
        val updates = StandaloneDistribution(context, graph, { ReleaseSource { Fetch.Found(emptyList()) } }).updates
        val release = CountDownLatch(1)
        try {
            saturate(graph.io, release)
            updates.check(true)
            assertEquals(UpdateController.UP_TO_DATE, updates.state.value.result)
        } finally { release.countDown() }
        Unit
    }
}
