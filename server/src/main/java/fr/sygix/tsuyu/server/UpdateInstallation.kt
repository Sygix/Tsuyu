/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import java.io.InputStream
import android.content.IntentSender
import fr.sygix.tsuyu.ipc.IUpdateCommitGate
import fr.sygix.tsuyu.ipc.ITsuyuServer

enum class InstallStatus { SUBMITTED, BLOCKED, DIGEST, INSTALLER, TIMEOUT, UNSUPPORTED }
data class InstallOutcome(val status: InstallStatus, val detail: String = "")

fun interface UpdateInstallation {
    fun install(apk: InputStream, size: Long, sha256: String, status: IntentSender, gate: IUpdateCommitGate): InstallOutcome
    fun shutdown() = Unit
    fun reconcile(sessionId: Int): Boolean = false
    fun settleCommit(sessionId: Int): Int = ITsuyuServer.UPDATE_COMMIT_UNVERIFIED
}
