/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.home

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.tsuyu.LostSetting
import fr.sygix.tsuyu.applications.ClientFeed
import fr.sygix.tsuyu.ipc.ITsuyuServer
import fr.sygix.tsuyu.language.AppLanguage
import fr.sygix.tsuyu.persistence.ManualPause
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.persistence.StoredPersistence
import fr.sygix.tsuyu.start.Failure
import fr.sygix.tsuyu.start.ManualService
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartCoordinator
import fr.sygix.tsuyu.ui.theme.MascotCue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class HomeSources(
    val compatible: Flow<Boolean>,
    val persistence: Flow<PersistenceUi>,
    val saved: Flow<StoredPersistence>,
    val lost: Flow<Set<LostSetting>>,
    val catalogCount: Flow<Int?>,
    val updates: Flow<HomeUpdates?>,
    val recovered: suspend () -> Unit,
    val clearLost: (Set<LostSetting>) -> Unit,
    val clearUpdated: () -> Unit,
)

internal class HomeViewModel(
    private val coordinator: StartCoordinator,
    private val manual: ManualService,
    private val feed: ClientFeed,
    private val sources: HomeSources,
) : ViewModel() {
    private data class Local(
        val caller: String? = null,
        val language: AppLanguage? = null,
        val starting: Boolean = false,
        val stopping: ITsuyuServer? = null,
    )

    private val local = MutableStateFlow(Local())
    private val settings = Channel<Boolean>(Channel.BUFFERED)
    private val startRequested = Channel<Unit>(Channel.CONFLATED)
    private val seen = mutableSetOf<HomeNotice>()
    private var startup: Job? = null
    private var startOnReturn = false
    private var resuming: Job? = null
    private val reads = MutableStateFlow(0)
    private var unreadable = false
    private var returning = false
    val openSettings = settings.receiveAsFlow()
    val startRequests = startRequested.receiveAsFlow()

    private val service = combine(coordinator.state, manual.status, manual.pause, manual.server, local) { start, status, pause, server, local ->
        val alive = server?.asBinder()?.takeIf { it.isBinderAlive }
        HomeState(
            start = start, manual = status, paused = pause == ManualPause.ACTIVE, serverAlive = alive != null,
            starting = local.starting, caller = local.caller, language = local.language,
            confirmingStop = alive != null && alive == local.stopping?.asBinder(),
        )
    }
    @OptIn(ExperimentalCoroutinesApi::class)
    private val saved = reads.flatMapLatest {
        sources.saved.map<StoredPersistence, StoredPersistence?> { it }.catch {
            Log.e("Tsuyu", "Startup record unavailable", it)
            unreadable = true
            emit(null)
        }
    }.onStart { emit(null) }
    private val stored = combine(
        sources.persistence, saved, sources.lost, sources.compatible,
    ) { persistence, saved, lost, compatible ->
        HomeState(persistence = persistence, saved = saved, lost = lost, compatible = compatible)
    }
    private val content = combine(feed.state, sources.catalogCount, sources.updates, ::Triple)

    val ui = combine(service, stored, content) { service, stored, (clients, count, updates) ->
        HomePresenter.present(
            service.copy(
                persistence = stored.persistence, saved = stored.saved, lost = stored.lost, compatible = stored.compatible,
                clients = clients, catalogCount = count, updates = updates,
            ),
        )
    }.scan(HomePresenter.present(HomeState())) { before, after ->
        after.copy(cue = HomePresenter.reaction(before.hero, after.hero)?.let(::MascotCue) ?: before.cue)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, HomePresenter.present(HomeState()))

    suspend fun watch() {
        val reload = !returning
        returning = false
        feed.watch(reload)
    }

    fun opened() { returning = true }

    fun resume() {
        if (unreadable) {
            unreadable = false
            reads.update { it + 1 }
        }
        val wanted = startOnReturn
        startOnReturn = false
        val check = viewModelScope.launch {
            manual.refresh()
            if (wanted && coordinator.state.value.phase == Phase.STOPPED) start()
        }
        if (wanted) resuming = check
    }

    fun caller(label: String?) = local.update { it.copy(caller = label) }

    fun language(selected: AppLanguage?) = local.update { it.copy(language = selected) }

    fun showStart() { startRequested.trySend(Unit) }

    fun died() = coordinator.died()

    fun settingsFailed() {
        forgetReturn()
        coordinator.settingsFailed()
    }

    fun act(action: HeroAction) {
        when (action) {
            HeroAction.START, HeroAction.RESUME, HeroAction.RETRY -> if (needsSettings()) askForDebugging() else start()
            HeroAction.RETRY_STOP -> manual.server.value?.let(manual::stop) ?: resume()
            HeroAction.REFRESH, HeroAction.CHECK_STOP -> resume()
            HeroAction.CANCEL -> cancel()
            HeroAction.ASK_AGAIN -> viewModelScope.launch {
                startup?.cancelAndJoin()
                start(manual::restart)
            }
            HeroAction.CONFIGURE, HeroAction.REPAIR, HeroAction.RENEW, HeroAction.RETURN -> Unit
        }
    }

    fun cancel() {
        coordinator.cancel()
        cancelPending()
        resume()
    }

    fun cancelPending() {
        forgetReturn()
        if (startup?.isActive == true) coordinator.cancel()
        startup?.cancel()
    }

    fun askToStop() = local.update { it.copy(stopping = manual.server.value) }

    fun keepRunning() = local.update { it.copy(stopping = null) }

    fun stop() {
        val target = local.value.stopping ?: return
        keepRunning()
        manual.stop(target)
    }

    fun shown(notice: HomeNotice) { seen += notice }

    fun left() {
        val lost = seen.filterIsInstance<HomeNotice.Lost>().flatMap { it.settings }.toSet()
        if (lost.isNotEmpty()) sources.clearLost(lost)
        if (seen.any { it is HomeNotice.Updated }) sources.clearUpdated()
        seen.clear()
    }

    private fun needsSettings() = with(coordinator.state.value) { phase == Phase.SETUP || phase == Phase.ERROR && failure == Failure.SETTINGS }

    private fun forgetReturn() {
        startOnReturn = false
        resuming?.cancel()
    }

    private fun askForDebugging() {
        startOnReturn = true
        settings.trySend(coordinator.state.value.developer)
    }

    private fun start(launch: suspend () -> Boolean = manual::start) {
        startOnReturn = false
        if (startup?.isActive == true) return
        startup = viewModelScope.launch {
            local.update { it.copy(starting = true) }
            try { if (launch()) sources.recovered() }
            finally { local.update { it.copy(starting = false) } }
        }
    }
}
