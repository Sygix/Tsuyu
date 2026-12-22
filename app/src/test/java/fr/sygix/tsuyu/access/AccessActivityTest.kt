/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.Manifest
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ipc.ConsentOutcome
import fr.sygix.tsuyu.language.LocalizedActivity
import fr.sygix.tsuyu.start.TestServerStub
import fr.sygix.tsuyu.start.forgetGraph
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccessActivityTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val screen = Robolectric.buildActivity(AccessActivity::class.java, Intent(application, AccessActivity::class.java).putExtra("request", "pending"))
    private val answered = CountDownLatch(1)

    @After fun reset() {
        answered.countDown()
        screen.close()
        forgetGraph()
    }

    @Test fun permissionScreenOpensWhenTheFirmwareRefusesOverlayHiding() {
        assertFalse(screen.setup().get().isFinishing)
    }

    @Test fun leavingTheLanguageGateWhileThePermissionRequestLoadsDeniesIt() {
        shadowOf(application).grantPermissions(Manifest.permission.HIDE_OVERLAY_WINDOWS)
        val broker = TsuyuGraph.get(application).broker
        val decisions = LinkedBlockingQueue<Pair<String, ConsentChoice>>()
        val (token, generation) = broker.prepare()
        broker.receive(2000, Bundle().apply {
            putString("token", token)
            putString("generation", generation)
            putBinder("server", object : TestServerStub() {
                override fun getUid() = 2000
                override fun isReady() = true
                override fun exit() = Unit
                override fun getRequest(token: String): Bundle { answered.await(); return Bundle() }
                override fun chooseAccess(token: String, choice: Int): Int {
                    decisions += token to ConsentChoice.fromWire(choice)
                    return ConsentOutcome.ACCEPTED.wire
                }
            })
        }, 4242)
        screen.setup()
        shadowOf(Looper.getMainLooper()).idle()
        LocalizedActivity::class.java.getDeclaredMethod("onLanguageGateBack").apply { isAccessible = true }.invoke(screen.get())
        assertEquals("pending" to ConsentChoice.DISMISS, decisions.poll(5, TimeUnit.SECONDS))
        assertTrue(decisions.isEmpty())
    }
}
