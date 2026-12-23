/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.persistence

import android.content.Context
import android.provider.Settings
import android.provider.Settings.SettingNotFoundException
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RestartEventsNowTest {
    @Test fun onlyTheCurrentBootAndUpdateAreAccepted() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 7)
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).lastUpdateTime = 99
        for ((event, accepted) in listOf(
            "boot:7" to true, "boot:6" to false,
            "update:7:99" to true, "update:7:98" to false, "update:6:99" to false,
        )) assertEquals(event, accepted, RestartEvents.now(context, event))
        assertNotEquals(RestartEvents.workName("boot:6"), RestartEvents.workName("boot:7"))
        assertEquals(RestartEvents.workName("boot:7"), RestartEvents.workName("boot:7"))
    }

    @Test fun eventsNameTheBootCountAndUpdateTimeAndFailWithoutABootCount() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 7)
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).lastUpdateTime = 99
        assertEquals("boot:7", RestartEvents.boot(context))
        assertEquals("update:7:99", RestartEvents.update(context))
        Settings.Global.putString(context.contentResolver, Settings.Global.BOOT_COUNT, null)
        assertThrows(SettingNotFoundException::class.java) { RestartEvents.boot(context) }
        assertThrows(SettingNotFoundException::class.java) { RestartEvents.update(context) }
        assertThrows(SettingNotFoundException::class.java) { RestartEvents.now(context, "boot:7") }
    }
}
