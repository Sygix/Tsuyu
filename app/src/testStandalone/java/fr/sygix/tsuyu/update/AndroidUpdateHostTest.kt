/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.persistence.ActivationPolicy
import fr.sygix.tsuyu.persistence.FakePersistenceStorage
import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.ServerAccess
import fr.sygix.tsuyu.start.ServerLauncher
import fr.sygix.tsuyu.start.StartCoordinator
import fr.sygix.tsuyu.start.SystemSettings
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidUpdateHostTest {
    @Test fun aMissingBootCountIsReadAsZero() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val io = BoundedIo()
        val coordinator = StartCoordinator(
            object : SystemSettings { override fun read() = error("Unexpected settings read") },
            object : ServerAccess { override suspend fun alive() = false },
            object : ServerLauncher { override suspend fun launch(progress: (Phase) -> Unit) = Unit },
            io,
        )
        val host = AndroidUpdateHost(
            context, coordinator, ActivationPolicy(FakePersistenceStorage()), { null }, {},
            ForegroundTracker(), UpdateStore(context), io, io,
        )
        Settings.Global.putString(context.contentResolver, Settings.Global.BOOT_COUNT, null)
        assertEquals(0, host.boot())
        Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 7)
        assertEquals(7, host.boot())
    }
}
