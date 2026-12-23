/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.persistence

import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartState
import fr.sygix.tsuyu.ui.Action
import org.junit.Assert.assertEquals
import org.junit.Test

class PersistencePresentationTest {
    @Test fun expiryIsDisabledOnlyByAnExplicitChoiceWhileItIsActive() {
        val active = PersistenceUi(loading = false, expiry = 604_800_000)
        for ((name, state, offered) in listOf(
            Triple("active", active, true),
            Triple("already disabled", active.copy(expiry = 0), false),
            Triple("being read", active.copy(loading = true), false),
        )) {
            val shown = PersistenceViewModel.present(state, true, "expiry-disable")
            assertEquals(name, offered, shown.controls.any { it.action == Action.DISABLE_EXPIRY })
            assertEquals(name, Action.BACK, shown.controls.single { it.id == shown.focus }.action)
        }
    }

    @Test fun aStartCanBeCancelledAndOnlyAnAuthorizationCanBeRequestedAgain() {
        val recovery = listOf(Action.CANCEL, Action.REAUTHORIZE)
        for ((phase, offered) in listOf(
            Phase.CONNECTING to listOf(Action.CANCEL),
            Phase.AUTHORIZING to recovery,
            Phase.LAUNCHING to listOf(Action.CANCEL),
            Phase.STOPPED to emptyList(),
        )) {
            val shown = PersistenceViewModel.present(PersistenceUi(loading = false), false, null, StartState(phase))
            assertEquals("$phase", offered, shown.controls.map { it.action }.filter { it in recovery })
        }
    }
}
