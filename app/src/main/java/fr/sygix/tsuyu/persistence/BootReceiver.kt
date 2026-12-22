/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.persistence

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.*
import fr.sygix.tsuyu.TsuyuGraph
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> RestartEvents.boot(context)
            Intent.ACTION_MY_PACKAGE_REPLACED -> RestartEvents.update(context)
            else -> return
        }
        val pending = goAsync()
        val graph = TsuyuGraph.get(context)
        graph.scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                graph.activation.scheduleIfEnabled { generation ->
                    val work = OneTimeWorkRequestBuilder<RestartWorker>()
                        .setInputData(workDataOf("event" to event, "generation" to generation))
                        .setInitialDelay(20, TimeUnit.SECONDS).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
                    WorkManager.getInstance(context).enqueueUniqueWork(RestartEvents.workName(event), ExistingWorkPolicy.KEEP, work)
                }
            } catch (failure: Exception) {
                Log.e("Tsuyu", "Automatic startup could not be scheduled", failure)
            } finally { pending.finish() }
        }
    }
}
