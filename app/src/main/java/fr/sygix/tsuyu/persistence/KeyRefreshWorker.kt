/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.persistence

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.start.Phase
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

class KeyRefreshWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val graph = TsuyuGraph.get(applicationContext)
        if (graph.coordinator.state.value.phase in listOf(Phase.CONNECTING, Phase.AUTHORIZING, Phase.LAUNCHING)) return Result.success()
        val generation = inputData.getLong("generation", 0)
        return try {
            val result = graph.activation.activate(generation) {
                graph.keyRefreshRunner.run(generation)
            }
            when (result) {
                KeyRefreshResult.SUCCESS, null -> Result.success()
                KeyRefreshResult.FAILURE -> Result.failure()
                KeyRefreshResult.RETRY -> if (runAttemptCount < 2) Result.retry() else Result.failure()
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) {
            Log.e("Tsuyu", "ADB key refresh result unavailable", failure)
            Result.failure()
        }
    }

    companion object {
        fun schedule(context: Context, generation: Long) {
            val work = PeriodicWorkRequestBuilder<KeyRefreshWorker>(12, TimeUnit.HOURS)
                .setInputData(androidx.work.workDataOf("generation" to generation))
                .setInitialDelay(12, TimeUnit.HOURS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, work)
        }
        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
        private const val WORK_NAME = "tsuyu-key-refresh"
    }
}
