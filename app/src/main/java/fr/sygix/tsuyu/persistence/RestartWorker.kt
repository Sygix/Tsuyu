/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.persistence

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import fr.sygix.tsuyu.TsuyuGraph

class RestartWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val graph = TsuyuGraph.get(applicationContext)
        val event = inputData.getString("event") ?: return Result.failure()
        if (!RestartEvents.now(applicationContext, event)) return Result.success()
        val generation = inputData.getLong("generation", 0)
        val result = graph.activation.activate(generation) {
            graph.restartRunner.run(event, generation)
        }
        return when (result) {
            RestartResult.SUCCESS, RestartResult.SKIPPED, null -> Result.success()
            RestartResult.FAILURE -> Result.failure()
            RestartResult.RETRY -> Result.retry()
        }
    }
}
