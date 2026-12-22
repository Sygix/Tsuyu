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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ServerControlTest {
    @Test fun managerReadsTheUidAndReadinessAndStopsTheServer() {
        var ready = false
        var stopped = false
        val server = serverControl(ready = { ready }, stop = { stopped = true }, caller = { MANAGER_UID })
        assertEquals(2000, server.uid)
        assertFalse(server.isReady)
        ready = true
        assertTrue(server.isReady)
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
