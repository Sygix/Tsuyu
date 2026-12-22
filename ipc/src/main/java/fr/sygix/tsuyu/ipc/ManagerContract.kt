/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ipc

object ManagerContract {
    const val AUTHORITY = "fr.sygix.tsuyu.manager"
    const val SHELL_UID = 2000
    private const val PER_USER_RANGE = 100_000

    fun userIdOf(uid: Int): Int = uid / PER_USER_RANGE

    object Method {
        const val SEND_SERVER = "sendServer"
        const val READ_ACCESS = "readAccess"
        const val WRITE_ACCESS = "writeAccess"
        const val ATTACH_USER_SERVICE = "attachUserService"
        const val REQUEST_ENDED = "requestEnded"
        const val ACCESS_CHANGED = "accessChanged"
        const val COMPATIBILITY_FAILURE = "compatibilityFailure"
        const val COMPATIBILITY_SUCCESS = "compatibilitySuccess"
    }

    object Key {
        const val SERVER = "server"
        const val TOKEN = "token"
        const val GENERATION = "generation"
        const val PROCESS_OBSERVATION_FAILED = "processObservationFailed"
        const val CLIENT = "client"
        const val ACCESS = "access"
        const val SAVED = "saved"
        const val REQUEST = "request"
        const val OUTCOME = "outcome"
    }

    object ResultKey {
        const val INSTALL_STATUS = "status"
        const val DIAGNOSTICS_TOTAL = "total"
    }
}
