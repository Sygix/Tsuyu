/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.distribution.UpdateSummary
import fr.sygix.tsuyu.ui.theme.AppState

internal object UpdatesPresenter {
    private const val RELEASES = "https://github.com/Sygix/Tsuyu/releases/tag/v"
    private val busy = listOf(UpdateCard.CHECKING, UpdateCard.DOWNLOADING, UpdateCard.INSTALLING)
    private val offering = listOf(UpdateCard.AVAILABLE, UpdateCard.STOPPED, UpdateCard.WAITING)
    private val checkCauses = listOf(UpdateCause.NETWORK, UpdateCause.TIMEOUT, UpdateCause.UNREADABLE, UpdateCause.LIMITED, UpdateCause.BUSY)

    fun present(state: UpdateUi, running: Boolean): UpdatesUi {
        val cause = state.cause
        val card = card(state, running)
        return UpdatesUi(
            card = card,
            body = if (cause != null && (card == UpdateCard.FAILED || card == UpdateCard.CHECK_FAILED)) reason(cause) else card.body,
            problem = cause?.takeIf { card in offering && !(card == UpdateCard.STOPPED && it == UpdateCause.SERVICE) }?.let(::reason),
            installed = state.installed,
            offered = state.offer?.version,
            actions = if (card in busy) emptyList() else listOfNotNull(
                UpdateAction.INSTALL.takeIf { state.offer != null && running && card != UpdateCard.NEEDS_STARTUP },
                UpdateAction.OPEN_STARTUP.takeIf { card == UpdateCard.NEEDS_STARTUP },
                UpdateAction.CHECK,
            ),
            auto = state.auto,
            prereleases = state.prereleases,
            switchable = card != UpdateCard.INSTALLING,
            checkedAt = state.checkedAt,
            notes = state.offer?.page ?: (RELEASES + state.installed).takeIf { card == UpdateCard.CURRENT },
        )
    }

    fun summary(state: UpdateUi): UpdateSummary = when (val card = card(state, running = true)) {
        UpdateCard.CURRENT -> UpdateSummary(R.string.update_tile_current, state = card.status)
        UpdateCard.NEEDS_STARTUP, UpdateCard.NEEDS_SERVICE -> UpdateSummary(R.string.update_tile_blocked, state = card.status)
        else -> UpdateSummary(card.title, state.offer?.version, if (state.cause == null) card.status else AppState.ActionFailed)
    }

    private val UpdateUi.cause get() = UpdateCause.entries.firstOrNull { it.name == result }

    private fun card(state: UpdateUi, running: Boolean): UpdateCard {
        val cause = state.cause
        return when {
            state.phase == UpdatePhase.DOWNLOADING && state.offer != null -> UpdateCard.DOWNLOADING
            state.phase == UpdatePhase.INSTALLING && state.offer != null -> UpdateCard.INSTALLING
            state.phase != UpdatePhase.IDLE && state.phase != UpdatePhase.WAITING -> UpdateCard.CHECKING
            cause == UpdateCause.INSTALL_UNCONFIRMED -> UpdateCard.UNCONFIRMED
            state.blocked -> if (cause == UpdateCause.PREPARATION) UpdateCard.NEEDS_STARTUP else UpdateCard.NEEDS_SERVICE
            state.offer != null -> when {
                !running -> UpdateCard.STOPPED
                state.phase == UpdatePhase.WAITING -> UpdateCard.WAITING
                else -> UpdateCard.AVAILABLE
            }
            cause != null -> if (cause in checkCauses) UpdateCard.CHECK_FAILED else UpdateCard.FAILED
            state.result != null -> UpdateCard.CURRENT
            else -> UpdateCard.NEVER
        }
    }

    private fun reason(cause: UpdateCause): Int = when (cause) {
        UpdateCause.NETWORK -> R.string.update_cause_connection
        UpdateCause.TIMEOUT -> R.string.update_cause_timeout
        UpdateCause.UNREADABLE -> R.string.update_cause_unreadable
        UpdateCause.LIMITED -> R.string.update_cause_limited
        UpdateCause.WITHDRAWN -> R.string.update_cause_withdrawn
        UpdateCause.SIZE -> R.string.update_cause_incomplete
        UpdateCause.DIGEST, UpdateCause.PACKAGE, UpdateCause.VERSION, UpdateCause.CERTIFICATE -> R.string.update_cause_invalid
        UpdateCause.INSTALLER -> R.string.update_cause_refused
        UpdateCause.INSTALL_UNCONFIRMED -> R.string.update_unconfirmed_body
        UpdateCause.STORAGE -> R.string.update_cause_storage
        UpdateCause.SERVICE -> R.string.update_cause_service
        UpdateCause.PREPARATION -> R.string.update_cause_startup
        UpdateCause.BUSY -> R.string.update_cause_busy
    }
}
