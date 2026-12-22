/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.start

import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.ipc.ManagerContract
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ManagerAuthorityTest {
    @Test fun manifestDeclaresTheContractAuthority() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val provider = context.packageManager.getProviderInfo(ComponentName(context, ManagerProvider::class.java), 0)
        assertEquals(ManagerContract.AUTHORITY, provider.authority)
    }
}
