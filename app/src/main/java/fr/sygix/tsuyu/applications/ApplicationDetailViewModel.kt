/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.applications

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.tsuyu.clients.ClientFeed
import fr.sygix.tsuyu.clients.ClientsState
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.start.tryCall
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class ApplicationDetailViewModel(
    private val uid: Int,
    private val feed: ClientFeed,
    private val server: () -> ITsuyuServer?,
    private val io: BoundedIo,
) : ViewModel() {
    private data class Local(
        val operation: ApplicationOperation = ApplicationOperation.NONE,
        val focused: ApplicationAction? = null,
        val revoked: Boolean = false,
        val during: ClientsState.Ready? = null,
    )

    private val local = MutableStateFlow(Local())
    private var work: Job? = null
    private var watched = false

    val ui = combine(feed.state, local, feed.refreshing, ::present)
        .stateIn(viewModelScope, SharingStarted.Eagerly, present(feed.state.value, local.value, feed.refreshing.value))

    init {
        viewModelScope.launch { ui.collect { if (it !is ApplicationDetailUi.Page) local.update { shown -> shown.copy(focused = null) } } }
    }

    private fun present(clients: ClientsState, local: Local, refreshing: Boolean) =
        if (local.revoked) ApplicationDetailUi.Closed
        else ApplicationsPresenter.detail(local.during?.takeIf { clients is ClientsState.Ready } ?: clients, uid, local.operation, local.focused, refreshing)

    suspend fun watch() {
        val reload = watched
        watched = true
        feed.watch(reload)
    }

    fun focused(action: ApplicationAction) = local.update { it.copy(focused = action) }

    fun refresh() {
        if (work?.isActive != true) local.update { it.copy(operation = ApplicationOperation.NONE) }
        feed.refresh()
    }

    fun act(action: ApplicationAction) = when (action) {
        ApplicationAction.REFRESH -> refresh()
        ApplicationAction.RESET -> change(reset = true)
        ApplicationAction.REVOKE, ApplicationAction.FINISH_REVOKE -> change(reset = false)
    }

    private fun change(reset: Boolean) {
        val clients = feed.state.value as? ClientsState.Ready ?: return
        val group = clients.groups.firstOrNull { it.uid == uid } ?: return
        if (work?.isActive == true) return
        local.update { it.copy(operation = if (reset) ApplicationOperation.RESETTING else ApplicationOperation.REVOKING, during = clients) }
        work = viewModelScope.launch {
            val result = io.tryCall(if (reset) RESET_TIMEOUT else REVOKE_TIMEOUT) {
                requireNotNull(server()).applyAccessAction(uid, group.actionToken, reset)
            }.onFailure { Log.e("Tsuyu", if (reset) "Refusal reset failed" else "Revocation incomplete", it) }
            val applied = result.getOrDefault(false)
            local.update {
                it.copy(
                    operation = when {
                        applied -> ApplicationOperation.NONE
                        reset -> ApplicationOperation.RESET_FAILED
                        else -> ApplicationOperation.REVOKE_FAILED
                    },
                    revoked = !reset && applied,
                    during = null,
                )
            }
            feed.changed()
        }
    }

    private companion object {
        const val RESET_TIMEOUT = 10_000L
        const val REVOKE_TIMEOUT = 60_000L
    }
}
