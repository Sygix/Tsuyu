/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsObserver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ServerControlTest {
    @Test fun everyManagerMethodRejectsOtherUidsEvenWithTheBinder() {
        var caller = 10100
        var ready = false
        var stopped = false
        val server = serverControl(ready = { ready }, stop = { stopped = true }, caller = { caller })
        assertEquals(2000, server.uid)
        assertFalse(server.isReady)
        ready = true
        assertTrue(server.isReady)
        caller = 10101
        assertThrows(SecurityException::class.java) { server.uid }
        assertThrows(SecurityException::class.java) { server.isReady }
        assertThrows(SecurityException::class.java) { server.exit() }
        assertThrows(SecurityException::class.java) { server.persistence }
        assertThrows(SecurityException::class.java) { server.preparePersistence() }
        assertThrows(SecurityException::class.java) { server.disableKeyExpiry() }
        assertThrows(SecurityException::class.java) { server.resetRefusal(10001) }
        assertThrows(SecurityException::class.java) { server.isIdle }
        assertThrows(SecurityException::class.java) { server.settleUpdateCommit(42) }
        assertThrows(SecurityException::class.java) { server.clientDiagnostics }
        assertThrows(SecurityException::class.java) { server.accessForDiagnosticsRecovery }
        assertThrows(SecurityException::class.java) {
            server.watchClientDiagnostics(object : ITsuyuDiagnosticsObserver.Stub() {
                override fun changed() = Unit
            }, true)
        }
        assertThrows(SecurityException::class.java) { server.installUpdate(android.os.ParcelFileDescriptor.open(java.io.File.createTempFile("tsuyu", ".apk"), android.os.ParcelFileDescriptor.MODE_READ_ONLY), 1, "0".repeat(64)) }
        assertFalse(stopped)
        caller = 10100
        server.exit()
        assertTrue(stopped)
    }
    @Test fun checkedPlatformFailuresAreMarshalableBinderErrors() {
        val server = serverControl(caller = { 10100 }, processUid = { throw java.io.IOException("Platform lookup failed") })
        val request = android.os.Parcel.obtain()
        val reply = android.os.Parcel.obtain()
        try {
            request.writeInterfaceToken("fr.sygix.tsuyu.ipc.ITsuyuServer")
            val failure = runCatching { server.transact(1, request, reply, 0); reply.readException() }.exceptionOrNull()
            assertTrue(failure is IllegalStateException)
        } finally { request.recycle(); reply.recycle() }
    }
}
