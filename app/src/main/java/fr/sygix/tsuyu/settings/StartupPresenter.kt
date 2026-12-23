/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ipc.Preparation
import fr.sygix.tsuyu.persistence.KeyRefreshOutcome
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.persistence.RestartOutcome
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartState

internal object StartupPresenter {
    fun present(state: PersistenceUi, start: StartState, paused: Boolean): StartupUi {
        val card = card(state, start, paused)
        val actions = actions(card, state, start, paused)
        val waiting = card == StartupCard.STARTING || card == StartupCard.ASKING
        return StartupUi(
            card = card,
            actions = actions,
            expiry = when {
                waiting || !known(state) -> null
                state.expiry == 0L -> R.string.settings_expiry_active
                else -> R.string.settings_expiry_optional
            },
            focus = if (card in listOf(StartupCard.ON, StartupCard.RESTARTED, StartupCard.PAUSED, StartupCard.PAUSED_OFF)) null else actions.firstOrNull(),
        )
    }

    fun card(state: PersistenceUi, start: StartState, paused: Boolean): StartupCard = when {
        state.renewing || start.phase == Phase.AUTHORIZING -> StartupCard.ASKING
        start.phase == Phase.CONNECTING || start.phase == Phase.LAUNCHING -> StartupCard.STARTING
        state.settingsError -> StartupCard.UNAVAILABLE
        state.loading -> StartupCard.CHECKING
        state.error -> when {
            state.enabled -> StartupCard.UNVERIFIED
            state.unread || !state.enabledKnown -> StartupCard.UNREAD
            else -> StartupCard.FAILED
        }
        paused -> if (state.enabled) StartupCard.PAUSED else StartupCard.PAUSED_OFF
        !state.enabled -> StartupCard.OFF
        state.setup -> StartupCard.UNVERIFIED
        state.keyRefresh == KeyRefreshOutcome.AUTHORIZATION_REQUIRED -> StartupCard.REQUIRED
        state.keyRefresh == KeyRefreshOutcome.FAILED -> StartupCard.RENEWAL_FAILED
        state.outcome.failed -> StartupCard.UNVERIFIED
        state.outcome == RestartOutcome.RUNNING && start.phase == Phase.RUNNING -> StartupCard.RESTARTED
        state.ready -> StartupCard.ON
        state.unsupported -> StartupCard.TO_CONFIRM
        listOf(state.uid, state.pkg).all { it == Preparation.UNKNOWN } -> StartupCard.NOT_CHECKED
        else -> StartupCard.UNVERIFIED
    }

    fun expiry(state: PersistenceUi, attempted: Boolean): ExpiryUi {
        val card = when {
            state.expiry == 0L -> ExpiryCard.OFF
            state.expiry != null -> ExpiryCard.CHOOSE
            state.error && attempted -> ExpiryCard.UNVERIFIED
            else -> ExpiryCard.UNAVAILABLE
        }
        val actions = when {
            !known(state) -> emptyList()
            card == ExpiryCard.OFF -> listOf(ExpiryAction.KEEP)
            card == ExpiryCard.CHOOSE -> listOf(ExpiryAction.KEEP, ExpiryAction.REMOVE)
            else -> listOf(ExpiryAction.REFRESH, ExpiryAction.KEEP)
        }
        return ExpiryUi(if (state.loading) ExpiryCard.READING else card, actions)
    }

    private fun known(state: PersistenceUi) = !state.loading || state.enabledKnown

    private fun actions(card: StartupCard, state: PersistenceUi, start: StartState, paused: Boolean): List<StartupAction> {
        if (card == StartupCard.STARTING) return listOf(StartupAction.CANCEL)
        if (card == StartupCard.ASKING) return listOfNotNull(
            StartupAction.ASK_AGAIN.takeIf { start.phase == Phase.AUTHORIZING }, StartupAction.CANCEL,
        )
        if (!known(state)) return emptyList()
        val renewable = !state.setup && state.keyRefresh in listOf(KeyRefreshOutcome.AUTHORIZATION_REQUIRED, KeyRefreshOutcome.FAILED)
        val failed = card == StartupCard.FAILED || card == StartupCard.UNAVAILABLE
        return listOfNotNull(
            StartupAction.REFRESH.takeIf { card == StartupCard.UNREAD },
            StartupAction.GO_TO_START.takeIf { paused },
            StartupAction.RENEW.takeIf { !paused && state.enabled && renewable },
            StartupAction.REPAIR.takeIf { !paused && (state.enabled || failed) },
            StartupAction.ENABLE.takeIf { !paused && !state.enabled && state.enabledKnown && card in listOf(StartupCard.OFF, StartupCard.CHECKING, StartupCard.UNREAD) },
            StartupAction.OPEN_ANDROID.takeIf { failed || state.setup && state.enabled },
            StartupAction.DISABLE.takeIf { state.enabled },
        )
    }
}
