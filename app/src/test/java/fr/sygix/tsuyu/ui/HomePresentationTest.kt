/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import fr.sygix.tsuyu.start.ManualServiceStatus
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartState
import org.junit.Assert.assertEquals
import org.junit.Test

class HomePresentationTest {
    @Test fun homeIsBusyOnlyWhileTsuyuChecksStartsOrStops() {
        val working = setOf(Phase.CHECKING, Phase.CONNECTING, Phase.AUTHORIZING, Phase.LAUNCHING)
        for (screen in listOf(Screen.HOME, Screen.SETUP)) for (phase in Phase.entries) {
            assertEquals("$screen $phase", phase in working, HomeViewModel.present(StartState(phase), screen, "action-main").busy)
        }
        for (status in ManualServiceStatus.entries) {
            assertEquals("$status", status == ManualServiceStatus.STOPPING,
                HomeViewModel.present(StartState(Phase.RUNNING), Screen.HOME, "action-main", manual = status).busy)
        }
    }
}
