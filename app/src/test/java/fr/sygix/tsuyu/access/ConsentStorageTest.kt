/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.content.Context
import android.os.Bundle
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.start.ManagerProvider
import fr.sygix.tsuyu.start.SERVER_PID
import fr.sygix.tsuyu.start.connectReadyServer
import fr.sygix.tsuyu.start.forgetGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBinder

private const val SEPARATE_SANDBOX = "separate.sandbox.for.stored.decisions"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], instrumentedPackages = [SEPARATE_SANDBOX])
class ConsentStorageTest {
    @get:Rule val folder = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val provider = Robolectric.buildContentProvider(ManagerProvider::class.java).create().get()

    @After fun reset() = forgetGraph()

    @Test fun aSavedDecisionIsOnDiskAndAnUnusableOneReplacesNothing() = runTest {
        ShadowBinder.setCallingUid(2000)
        ShadowBinder.setCallingPid(SERVER_PID)
        TsuyuGraph.get(context).broker.connectReadyServer()
        val decision = """[{"uid":10001,"members":{"client":"signer"},"allowed":true}]"""
        assertTrue(write(decision).getBoolean("saved"))
        for ((case, value) in mapOf("not a list" to "damaged", "too long" to "[" + " ".repeat(262_144) + "]")) {
            assertThrows(case, Exception::class.java) { write(value) }
        }
        assertEquals(decision, provider.call("readAccess", null, Bundle()).getString("access"))
        val copy = context.preferencesDataStoreFile("consent").copyTo(folder.root.resolve("copy.preferences_pb"))
        val reopened = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { copy })
        assertEquals(decision, reopened.data.first()[stringPreferencesKey("access")])
    }

    private fun write(value: String) = provider.call("writeAccess", null, Bundle().apply { putString("access", value) })
}
