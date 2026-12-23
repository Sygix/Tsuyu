/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.tsuyu.attempt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal class UpdateViewModel(
    private val updates: UpdateController,
    running: Flow<Boolean>,
    private val prepared: suspend () -> Boolean,
    private val work: CoroutineScope,
    private val refresh: suspend () -> Unit = {},
) : ViewModel() {
    private val events = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val preparation: SharedFlow<Unit> = events
    @Volatile private var afterPreparation: UpdateAction? = null

    val ui = combine(updates.state, running, UpdatesPresenter::present)
        .stateIn(viewModelScope, SharingStarted.Eagerly, UpdatesPresenter.present(updates.state.value, false))

    fun act(action: UpdateAction) {
        work.launch {
            when (action) {
                UpdateAction.CHECK -> updates.check(true)
                UpdateAction.INSTALL -> if (ready()) updates.update() else prepare(action)
                UpdateAction.AUTO -> when {
                    updates.state.value.auto -> updates.setAuto(false)
                    ready() -> updates.setAuto(true)
                    else -> prepare(action)
                }
                UpdateAction.PRERELEASES -> updates.setPrereleases(!updates.state.value.prereleases)
                UpdateAction.OPEN_STARTUP -> Unit
            }
        }
    }

    suspend fun watch() {
        resumed()
        refresh()
        updates.recheckBlocked()
    }

    fun resumed() {
        val pending = afterPreparation ?: return
        afterPreparation = null
        work.launch {
            if (!ready()) return@launch
            if (pending == UpdateAction.INSTALL) updates.update() else updates.setAuto(true)
        }
    }

    private fun prepare(action: UpdateAction) {
        afterPreparation = action
        events.tryEmit(Unit)
    }

    private suspend fun ready(): Boolean = attempt { prepared() }.getOrDefault(false)
}
