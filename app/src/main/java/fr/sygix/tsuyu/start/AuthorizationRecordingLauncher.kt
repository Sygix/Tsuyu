/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.start

import android.util.Log
import fr.sygix.tsuyu.attempt
import kotlinx.coroutines.withTimeout

class AuthorizationRecordingLauncher(
    private val launcher: ServerLauncher,
    private val authenticated: suspend () -> Unit,
) : ServerLauncher {
    override suspend fun launch(progress: (Phase) -> Unit) {
        launcher.launch(progress)
        attempt { withTimeout(5000) { authenticated() } }.onFailure { Log.e("Tsuyu", "Authorization status not saved", it) }
    }
}
