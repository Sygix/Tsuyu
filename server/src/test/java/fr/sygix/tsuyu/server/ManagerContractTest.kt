/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import fr.sygix.tsuyu.ipc.ManagerContract
import fr.sygix.tsuyu.ipc.ManagerContract.Key
import fr.sygix.tsuyu.ipc.ManagerContract.Method
import fr.sygix.tsuyu.ipc.ManagerContract.ResultKey
import org.junit.Assert.assertEquals
import org.junit.Test

class ManagerContractTest {
    @Test fun wireValuesMatchOtherVersions() {
        assertEquals("fr.sygix.tsuyu.manager", ManagerContract.AUTHORITY)
        assertEquals(2000, ManagerContract.SHELL_UID)
        assertEquals("sendServer", Method.SEND_SERVER)
        assertEquals("readAccess", Method.READ_ACCESS)
        assertEquals("writeAccess", Method.WRITE_ACCESS)
        assertEquals("attachUserService", Method.ATTACH_USER_SERVICE)
        assertEquals("requestEnded", Method.REQUEST_ENDED)
        assertEquals("accessChanged", Method.ACCESS_CHANGED)
        assertEquals("compatibilityFailure", Method.COMPATIBILITY_FAILURE)
        assertEquals("compatibilitySuccess", Method.COMPATIBILITY_SUCCESS)
        assertEquals("server", Key.SERVER)
        assertEquals("token", Key.TOKEN)
        assertEquals("generation", Key.GENERATION)
        assertEquals("processObservationFailed", Key.PROCESS_OBSERVATION_FAILED)
        assertEquals("client", Key.CLIENT)
        assertEquals("access", Key.ACCESS)
        assertEquals("saved", Key.SAVED)
        assertEquals("request", Key.REQUEST)
        assertEquals("outcome", Key.OUTCOME)
        assertEquals("status", ResultKey.INSTALL_STATUS)
        assertEquals("total", ResultKey.DIAGNOSTICS_TOTAL)
    }

    @Test fun userIdChangesEveryHundredThousandUids() {
        assertEquals(listOf(0, 0, 1, 10), listOf(0, 99_999, 100_000, 1_010_000).map(ManagerContract::userIdOf))
    }
}
