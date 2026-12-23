/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.distribution

import fr.sygix.tsuyu.ipc.ITsuyuServer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class UpdateStatus { UNCHECKED, CURRENT, AVAILABLE, BLOCKED }

interface Distribution {
    val notice: StateFlow<String?>
    val updateSummary: Flow<UpdateSummary?>
    val updateStatus: Flow<UpdateStatus>?
    fun homeCreated()
    fun homeStopped()
    suspend fun settleUpdateBeforePause(target: ITsuyuServer) = Unit
}
