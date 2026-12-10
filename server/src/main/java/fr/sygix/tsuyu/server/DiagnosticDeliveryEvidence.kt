/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.server

import fr.sygix.tsuyu.ipc.DiagnosticDelivery
import java.util.concurrent.ConcurrentHashMap

internal class DiagnosticDeliveryEvidence(private val changed: () -> Unit) {
    class Attempt(val installation: ClientInstallation)

    private data class Observation(val attempt: Attempt, val result: DiagnosticDelivery, val completed: Boolean = false)
    private val observations = ConcurrentHashMap<String, Observation>()

    fun start(installation: ClientInstallation): Attempt {
        val observation = observations.compute(installation.name) { _, previous ->
            val result = previous?.takeIf { it.attempt.installation == installation }?.result
                ?: DiagnosticDelivery.UNKNOWN
            Observation(Attempt(installation), result)
        }
        return requireNotNull(observation).attempt
    }

    fun finish(attempt: Attempt, result: DiagnosticDelivery, completed: Boolean = true) {
        var updated = false
        observations.computeIfPresent(attempt.installation.name) { _, previous ->
            if (previous.attempt !== attempt || previous.completed) previous
            else {
                updated = previous.result != result
                Observation(attempt, result, completed)
            }
        }
        if (updated) changed()
    }

    fun forget(name: String) { observations.remove(name) }

    fun outcome(installation: ClientInstallation): DiagnosticDelivery =
        observations[installation.name]?.takeIf { it.attempt.installation == installation }?.result
            ?: DiagnosticDelivery.UNKNOWN
}
