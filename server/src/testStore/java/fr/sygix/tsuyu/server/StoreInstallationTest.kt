/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import android.app.PendingIntent
import android.content.Intent
import android.os.ParcelFileDescriptor
import fr.sygix.tsuyu.ipc.IUpdateCommit
import fr.sygix.tsuyu.ipc.IUpdateCommitGate
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StoreInstallationTest {
    @Test fun storeServerRefusesStrangersAndAnswersTheManagerWithUnsupportedAfterClosingTheFile() {
        var caller = 10100
        val context = RuntimeEnvironment.getApplication()
        val server = ServerControl(10100, { true }, {}, { caller }, { 2000 }, updates = updateInstallation(context, 0, 10100))
        val status = PendingIntent.getBroadcast(context, 0, Intent("test.status"), PendingIntent.FLAG_IMMUTABLE).intentSender
        val gate = object : IUpdateCommitGate.Stub() {
            override fun commit(operation: IUpdateCommit): Boolean = error("Store build must never commit a session")
            override fun stage(sessionId: Int): Boolean = error("Store build must never stage a session")
        }
        val file = java.io.File.createTempFile("tsuyu", ".apk").apply { writeBytes(ByteArray(8)) }
        caller = 10101
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use {
            assertThrows(SecurityException::class.java) { server.installVerifiedUpdate(it, 8, "0".repeat(64), status, gate) }
        }
        caller = 10100
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val result = server.installVerifiedUpdate(descriptor, 8, "0".repeat(64), status, gate)
        assertEquals("UNSUPPORTED", result.getString("status"))
        assertThrows(IllegalStateException::class.java) { descriptor.fd }
    }
}
