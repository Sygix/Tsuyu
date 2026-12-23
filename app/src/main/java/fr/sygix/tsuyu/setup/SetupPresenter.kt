/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.setup

import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.start.Debugging
import fr.sygix.tsuyu.start.Failure
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartState

internal enum class SetupPlace { WELCOME, STEPS, READY, PREPARING_RESTART, RESTART_FAILED, DONE }

internal data class SetupPosition(
    val place: SetupPlace = SetupPlace.WELCOME,
    val authorizedBefore: Boolean = false,
    val understood: Boolean = false,
    val starting: Boolean = false,
    val interrupted: Boolean = false,
    val planned: Set<SetupStep> = emptySet(),
)

internal object SetupPresenter {
    fun present(state: StartState, position: SetupPosition, persistence: PersistenceUi, caller: String? = null): SetupUi {
        val page = page(state, position, persistence)
        val returning = caller?.takeIf { position.place == SetupPlace.DONE }
        return SetupUi(
            page,
            if (returning == null) actions(page) else listOf(SetupAction.RETURN),
            page.step?.let { progress(numbered(it, state, position), position.planned + it + SetupStep.START) },
            askedAgain = page == SetupPage.WAITING && position.authorizedBefore,
            developer = state.developer,
            caller = returning,
            back = back(state, position),
        )
    }

    fun planned(state: StartState, position: SetupPosition): Set<SetupStep> = position.planned + setOfNotNull(
        SetupStep.DEVELOPER.takeIf { state.debugging == Debugging.DISABLED && !state.developer },
        SetupStep.DEBUGGING.takeIf { state.debugging == Debugging.DISABLED },
        SetupStep.AUTHORIZATION.takeIf { !position.authorizedBefore || state.phase == Phase.AUTHORIZING },
    )

    fun mayStart(state: StartState, position: SetupPosition) =
        position.place == SetupPlace.STEPS && !position.starting && !position.interrupted && when (state.phase) {
            Phase.RUNNING -> true
            Phase.STOPPED -> position.understood || position.authorizedBefore
            else -> false
        }

    fun back(state: StartState, position: SetupPosition) = when (position.place) {
        SetupPlace.STEPS -> when {
            state.phase == Phase.RUNNING -> SetupBack.LEAVES
            position.starting || state.phase in setOf(Phase.CONNECTING, Phase.AUTHORIZING, Phase.LAUNCHING) -> SetupBack.CANCELS
            else -> SetupBack.PREVIOUS
        }
        SetupPlace.PREPARING_RESTART -> SetupBack.PREVIOUS
        SetupPlace.WELCOME, SetupPlace.READY, SetupPlace.RESTART_FAILED, SetupPlace.DONE -> SetupBack.LEAVES
    }

    fun previous(state: StartState, position: SetupPosition): SetupPosition {
        val help = position.copy(understood = false, interrupted = false)
        return if (position.understood && step(state, help) == SetupPage.HELP) help else SetupPosition()
    }

    private fun page(state: StartState, position: SetupPosition, persistence: PersistenceUi) = when (position.place) {
        SetupPlace.WELCOME -> SetupPage.WELCOME
        SetupPlace.STEPS -> step(state, position)
        SetupPlace.READY -> SetupPage.READY
        SetupPlace.PREPARING_RESTART -> SetupPage.PREPARING_RESTART
        SetupPlace.RESTART_FAILED -> SetupPage.RESTART_FAILED
        SetupPlace.DONE -> if (persistence.unsupported) SetupPage.DONE_UNCONFIRMED else SetupPage.DONE
    }

    private fun step(state: StartState, position: SetupPosition) = when {
        state.phase == Phase.AUTHORIZING -> SetupPage.WAITING
        state.phase == Phase.RUNNING && position.interrupted -> SetupPage.START_FAILED
        state.phase in setOf(Phase.CONNECTING, Phase.LAUNCHING, Phase.RUNNING) -> SetupPage.STARTING
        state.phase == Phase.ERROR && (state.failure == Failure.SETTINGS || state.debugging != Debugging.ENABLED) -> failure(state.failure)
        state.phase == Phase.CHECKING -> SetupPage.CHECKING
        state.debugging == Debugging.UNKNOWN -> SetupPage.DEBUGGING_UNKNOWN
        state.debugging == Debugging.DISABLED -> if (state.developer) SetupPage.DEBUGGING else SetupPage.DEVELOPER
        !position.understood && !position.authorizedBefore -> SetupPage.HELP
        position.starting -> SetupPage.STARTING
        state.phase == Phase.ERROR -> failure(state.failure)
        else -> SetupPage.AUTHORIZE_AGAIN
    }

    private fun failure(failure: Failure?) = when (failure) {
        Failure.SETTINGS -> SetupPage.SETTINGS_UNAVAILABLE
        Failure.ENDPOINT, Failure.UNSUPPORTED -> SetupPage.DEBUGGING_MISSING
        Failure.AUTHENTICATION -> SetupPage.REFUSED
        Failure.TIMEOUT -> SetupPage.TIMED_OUT
        Failure.BUSY -> SetupPage.BUSY
        Failure.KEY -> SetupPage.PREPARATION_FAILED
        Failure.LAUNCH, null -> SetupPage.START_FAILED
    }

    fun actions(page: SetupPage): List<SetupAction> = when (page) {
        SetupPage.WELCOME -> listOf(SetupAction.BEGIN)
        SetupPage.CHECKING, SetupPage.PREPARING_RESTART -> emptyList()
        SetupPage.DEVELOPER, SetupPage.DEBUGGING, SetupPage.DEBUGGING_UNKNOWN, SetupPage.SETTINGS_UNAVAILABLE -> listOf(SetupAction.SETTINGS)
        SetupPage.HELP -> listOf(SetupAction.UNDERSTOOD)
        SetupPage.AUTHORIZE_AGAIN, SetupPage.REFUSED -> listOf(SetupAction.ASK_AGAIN)
        SetupPage.WAITING -> listOf(SetupAction.ASK_AGAIN, SetupAction.CANCEL, SetupAction.SHOW_REQUEST)
        SetupPage.STARTING -> listOf(SetupAction.CANCEL)
        SetupPage.TIMED_OUT, SetupPage.DEBUGGING_MISSING, SetupPage.BUSY, SetupPage.PREPARATION_FAILED, SetupPage.START_FAILED ->
            listOf(SetupAction.RETRY)
        SetupPage.READY -> listOf(SetupAction.ENABLE_RESTART, SetupAction.LATER)
        SetupPage.RESTART_FAILED -> listOf(SetupAction.RETRY, SetupAction.LATER)
        SetupPage.DONE, SetupPage.DONE_UNCONFIRMED -> listOf(SetupAction.HOME)
    }

    private fun numbered(step: SetupStep, state: StartState, position: SetupPosition) =
        if (position.place == SetupPlace.STEPS && step == SetupStep.START && SetupStep.AUTHORIZATION in position.planned &&
            state.phase in setOf(Phase.STOPPED, Phase.CONNECTING)) SetupStep.AUTHORIZATION else step

    private fun progress(step: SetupStep, shown: Set<SetupStep>) =
        SetupProgress(shown.count { it <= step }, shown.size)
}
