/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.access

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.ipc.ConsentChoice
import fr.sygix.tsuyu.ipc.ConsentOutcome
import fr.sygix.tsuyu.language.LocalizedActivity
import fr.sygix.tsuyu.start.TestServerStub
import fr.sygix.tsuyu.start.connectReadyServer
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
        val decisions = LinkedBlockingQueue<Pair<String, ConsentChoice>>()
        TsuyuGraph.get(application).broker.connectReadyServer(object : TestServerStub() {
            override fun getRequest(token: String): Bundle { answered.await(); return Bundle() }
            override fun chooseAccess(token: String, choice: Int): Int {
                decisions += token to ConsentChoice.fromWire(choice)
                return ConsentOutcome.ACCEPTED.wire
            }
        })
        screen.setup()
        shadowOf(Looper.getMainLooper()).idle()
        LocalizedActivity::class.java.getDeclaredMethod("onLanguageGateBack").apply { isAccessible = true }.invoke(screen.get())
        assertEquals("pending" to ConsentChoice.DISMISS, decisions.poll(5, TimeUnit.SECONDS))
        assertTrue(decisions.isEmpty())
    }

    @Test fun aNewRequestReplacesTheOldOneWhichIsDismissedAndNeverAnswered() {
        val decisions = LinkedBlockingQueue<Pair<String, ConsentChoice>>()
        TsuyuGraph.get(application).broker.connectReadyServer(object : TestServerStub() {
            override fun getRequest(token: String): Bundle { answered.await(); return Bundle() }
            override fun chooseAccess(token: String, choice: Int): Int {
                decisions += token to ConsentChoice.fromWire(choice)
                return ConsentOutcome.ACCEPTED.wire
            }
        })
        val next = Intent(application, AccessActivity::class.java).putExtra("request", "next")
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TOP, application.packageManager.getActivityInfo(ComponentName(application, AccessActivity::class.java), 0).launchMode)
        screen.setup()
        shadowOf(Looper.getMainLooper()).idle()
        screen.pause().stop().newIntent(next).start().resume()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("pending" to ConsentChoice.DISMISS, decisions.poll(5, TimeUnit.SECONDS))
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(screen.get().isFinishing)
        screen.newIntent(next)
        LocalizedActivity::class.java.getDeclaredMethod("onLanguageGateBack").apply { isAccessible = true }.invoke(screen.get())
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(screen.get().isFinishing)
        assertEquals("next" to ConsentChoice.DISMISS, decisions.poll(5, TimeUnit.SECONDS))
        assertTrue(decisions.isEmpty())
    }
}
