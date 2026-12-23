/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.SEPARATE_SANDBOX
import fr.sygix.tsuyu.assertRestartsFromEmpty
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], instrumentedPackages = [SEPARATE_SANDBOX])
class UpdateStoreDamageTest {
    @Test fun aDamagedFileDoesNotEndUpdates() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.assertRestartsFromEmpty("updates", UpdateSaved()) { UpdateStore(context).read() }
    }
}
