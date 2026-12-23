/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.Action
import org.junit.Assert.*
import org.junit.Test

class UpdatePresentationTest {
    private val offer = Release("v0.3.0", "0.3.0", 300099, false, "https://example.org/a.apk", 4, "c".repeat(64), "https://example.org/v0.3.0")
    private val none = UpdateUi(installed = "0.2.0")
    private val available = none.copy(offer = offer, checkedAt = 1, result = UpdateController.AVAILABLE)

    private class Outcome(val name: String, val state: UpdateUi, val title: Int, val body: Int, val running: Boolean = true, val attention: Boolean = false)

    @Test fun eachOutcomeIsNamedAndOnlyFailuresAskForAttention() {
        for (outcome in listOf(
            Outcome("never checked", none, R.string.updates_title, R.string.update_never_body),
            Outcome("up to date", none.copy(result = UpdateController.UP_TO_DATE), R.string.update_current_title, R.string.update_current_body),
            Outcome("offline", none.copy(result = "NETWORK"), R.string.update_check_failed_title, R.string.update_cause_network, attention = true),
            Outcome("available", available, R.string.update_available_title, R.string.update_available_body),
            Outcome("service stopped", available, R.string.update_available_title, R.string.update_start_service, running = false),
            Outcome("waiting", available.copy(phase = UpdatePhase.WAITING), R.string.update_waiting_title, R.string.update_waiting_body),
            Outcome("altered file", available.copy(result = "DIGEST"), R.string.update_failed_title, R.string.update_cause_digest, attention = true),
        )) {
            val shown = UpdateViewModel.present(outcome.state, outcome.running, null)
            assertEquals(outcome.name, outcome.title to outcome.body, shown.title to shown.body)
            assertEquals(outcome.name, outcome.attention, shown.attention)
        }
    }

    @Test fun installingNeedsAnOfferARunningServiceAndNoOtherWork() {
        val settings = listOf(Action.AUTO, Action.PRERELEASES, Action.BACK)
        for ((name, shown, enabled) in listOf(
            Triple("ready", UpdateViewModel.present(available, true, null), listOf(Action.UPDATE, Action.CHECK) + settings),
            Triple("no offer", UpdateViewModel.present(none, true, "update-install"), listOf(Action.CHECK) + settings),
            Triple("service stopped", UpdateViewModel.present(available, false, "update-install"), listOf(Action.CHECK) + settings),
            Triple("downloading", UpdateViewModel.present(available.copy(phase = UpdatePhase.DOWNLOADING), true, "update-install"), settings),
            Triple("installing", UpdateViewModel.present(available.copy(phase = UpdatePhase.INSTALLING), true, "update-auto"), listOf(Action.BACK)),
        )) {
            val usable = shown.controls.filter { it.enabled }
            assertEquals(name, enabled, usable.map { it.action })
            assertTrue(name, usable.any { it.id == shown.focus })
        }
    }

    @Test fun theReleaseNotesAndTheTogglesFollowTheState() {
        assertEquals("https://example.org/v0.3.0", UpdateViewModel.present(available, true, null).notes)
        assertNull(UpdateViewModel.present(none, true, null).notes)
        for ((auto, prereleases) in listOf(true to false, false to true)) {
            val controls = UpdateViewModel.present(none.copy(auto = auto, prereleases = prereleases), true, null).controls
            fun shown(action: Action) = controls.single { it.action == action }.args.single()
            fun label(on: Boolean) = if (on) R.string.toggle_on else R.string.toggle_off
            assertEquals("auto=$auto", label(auto) to label(prereleases), shown(Action.AUTO) to shown(Action.PRERELEASES))
        }
    }
}
