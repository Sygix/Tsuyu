/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import fr.sygix.tsuyu.persistence.ActivationPolicy
import fr.sygix.tsuyu.persistence.FakePersistenceStorage
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.persistence.StartRoute
import fr.sygix.tsuyu.start.BoundedIo
import fr.sygix.tsuyu.start.ManualService
import fr.sygix.tsuyu.start.ServerShutdown
import fr.sygix.tsuyu.start.StartCoordinator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope

internal fun TestScope.homeViewModel(
    coordinator: StartCoordinator,
    persistence: StateFlow<PersistenceUi> = MutableStateFlow(PersistenceUi()),
    startRoute: suspend () -> StartRoute = { StartRoute.START },
    recovered: suspend () -> Unit = {},
    manual: ManualService = manualService(coordinator),
) = HomeViewModel(
    coordinator, MutableStateFlow(true), persistence, MutableStateFlow(null), MutableStateFlow(false),
    startRoute, recovered, updates = true, manual,
)

private fun TestScope.manualService(coordinator: StartCoordinator): ManualService {
    val direct = object : BoundedIo() {
        override suspend fun <T> call(timeout: Long, cancel: () -> Unit, block: () -> T): T = block()
    }
    return ManualService(coordinator, ActivationPolicy(FakePersistenceStorage()), MutableStateFlow(null),
        ServerShutdown(direct) { null }, backgroundScope, direct, onPause = {}, onResume = {}, report = { throw it })
}
