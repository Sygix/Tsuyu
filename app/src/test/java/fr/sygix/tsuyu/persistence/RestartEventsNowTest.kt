/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.persistence

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RestartEventsNowTest {
    @Test fun nowMatchesCurrentForTheDeviceBootCountAndUpdateTime() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 7)
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).lastUpdateTime = 99
        listOf("boot:7", "boot:6", "update:7:99", "update:7:98", "update:6:99").forEach { event ->
            assertEquals(event, RestartEvents.current(event, 7, 99), RestartEvents.now(context, event))
        }
        assertTrue(RestartEvents.now(context, "boot:7"))
        assertTrue(RestartEvents.now(context, "update:7:99"))
    }
}
