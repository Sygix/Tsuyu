/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.host.ApplicationsList
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.DiscoverList
import fr.sygix.tsuyu.host.SettingsBoot
import fr.sygix.tsuyu.host.SettingsLanguage
import fr.sygix.tsuyu.host.SettingsUpdates
import fr.sygix.tsuyu.start.*
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.persistence.RestartOutcome
import fr.sygix.tsuyu.persistence.KeyRefreshOutcome
import fr.sygix.tsuyu.persistence.ManualPause
import fr.sygix.tsuyu.persistence.StartRoute
import fr.sygix.tsuyu.ipc.ITsuyuServer
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin

enum class Screen { HOME, SETUP, HELP, DETAILS, PERSISTENCE, EXPIRY, UPDATES }
enum class Action { ENABLE, START, CANCEL, REAUTHORIZE, SETTINGS, HELP, DETAILS, BACK, REFRESH, APPS, DIAGNOSTICS, DISCOVERY, PERSISTENCE, EXPIRY, DISABLE_EXPIRY, RENEW, DISABLE_PERSISTENCE, RETURN, UPDATES, UPDATE, CHECK, AUTO, PRERELEASES, LANGUAGE, STOP, KEEP_RUNNING, CONFIRM_STOP, RETRY_RESUME, RESUME_HOME }
data class Control(val id: String, val label: Int, val action: Action, val args: List<Any> = emptyList(), val enabled: Boolean = true)
interface ScreenUi {
    val screen: Screen
    val title: Int
    val body: Int
    val controls: List<Control>
    val focus: String
    val titleArgs: List<Any> get() = emptyList()
    val bodyArgs: List<Any> get() = emptyList()
    val busy: Boolean get() = false
}
sealed interface HomeEvent {
    data class Open(val destination: Destination, val from: String) : HomeEvent
    data object Diagnostics : HomeEvent
    data class Settings(val developer: Boolean) : HomeEvent
    data object Close : HomeEvent
}
data class HomeUi(
    override val screen: Screen,
    override val title: Int,
    override val body: Int,
    override val controls: List<Control>,
    override val focus: String,
    val persistenceStatus: Int? = null,
    val persistenceAttention: Boolean = false,
    val notice: String? = null,
    val updateBlocked: Boolean = false,
    override val busy: Boolean = false,
    val manualPause: Boolean = false,
    val stopTarget: ITsuyuServer? = null,
    val confirmStop: Boolean = false,
) : ScreenUi
private data class Navigation(val screen: Screen = Screen.HOME, val returnFocus: String = "action-main", val confirmation: ITsuyuServer? = null)

private data class ServiceUi(val status: ManualServiceStatus, val pause: ManualPause, val server: ITsuyuServer?)

class HomeViewModel(
    private val coordinator: StartCoordinator,
    compatibility: StateFlow<Boolean>,
    persistence: StateFlow<PersistenceUi>,
    notice: StateFlow<String?>,
    updateBlocked: Flow<Boolean>,
    private val startRoute: suspend () -> StartRoute,
    private val recovered: suspend () -> Unit,
    private val updates: Boolean,
    private val manual: ManualService,
) : ViewModel() {
    private val navigation = MutableStateFlow(Navigation())
    private val caller = MutableStateFlow<String?>(null)
    private val outgoing = Channel<HomeEvent>(Channel.BUFFERED)
    val events = outgoing.receiveAsFlow()
    private var startup: Job? = null
    private val service = combine(manual.status, manual.pause, manual.server, ::ServiceUi)
    private val extras = combine(caller, notice, updateBlocked) { label, version, blocked -> Triple(label, version, blocked) }
    val ui = combine(
        combine(coordinator.state, service, ::Pair),
        navigation, compatibility, persistence, extras,
    ) { (state, service), nav, compatible, preparation, (label, version, blocked) ->
        val paused = service.pause == ManualPause.ACTIVE
        val settled = !preparation.loading && preparation.enabledKnown && !preparation.error && !preparation.outcome.failed &&
            preparation.enabled && !paused && (preparation.ready || preparation.unsupported)
        val returning = label.takeIf { settled }
        val target = service.server?.takeIf { state.phase == Phase.RUNNING && it.asBinder().isBinderAlive }
        val confirm = target != null && target.asBinder() == nav.confirmation?.asBinder() && service.status != ManualServiceStatus.STOPPING
        val restore = if (nav.confirmation != null && !confirm) "action-main" else nav.returnFocus
        val presentation = present(state, nav.screen, restore, returning, updates, target, service.status, paused)
        val failed = preparation.enabled && (preparation.outcome.failed || preparation.keyRefresh in listOf(KeyRefreshOutcome.AUTHORIZATION_REQUIRED, KeyRefreshOutcome.FAILED))
        val verified = !preparation.loading && !preparation.error
        val status = when {
            failed && preparation.keyRefresh == KeyRefreshOutcome.AUTHORIZATION_REQUIRED -> R.string.persistence_key_required
            failed && preparation.keyRefresh == KeyRefreshOutcome.FAILED -> R.string.persistence_key_refresh_failed
            failed && preparation.outcome == RestartOutcome.AUTHENTICATION -> R.string.persistence_restart_auth
            failed -> R.string.persistence_boot_failed
            verified && preparation.enabled && preparation.outcome == RestartOutcome.RUNNING && state.phase == Phase.RUNNING -> R.string.persistence_home_started
            verified && preparation.ready && preparation.enabled -> R.string.persistence_home_ready
            verified && preparation.unsupported && preparation.enabled -> R.string.persistence_home_standard
            else -> R.string.persistence_home_unverified
        }
        val compatibilityError = !compatible && state.phase == Phase.RUNNING &&
            nav.screen in listOf(Screen.HOME, Screen.DETAILS)
        presentation.copy(
            body = if (compatibilityError && service.status == ManualServiceStatus.IDLE &&
                presentation.controls.none { it.action == Action.RETRY_RESUME }) R.string.compatibility_error else presentation.body,
            persistenceStatus = status.takeUnless { paused || service.status == ManualServiceStatus.STOPPING },
            persistenceAttention = failed && !paused,
            notice = version.takeIf { nav.screen == Screen.HOME },
            updateBlocked = blocked && nav.screen == Screen.HOME,
            focus = if (failed && !paused && service.status == ManualServiceStatus.IDLE && !presentation.busy &&
                nav.screen == Screen.HOME && nav.returnFocus == "action-main") "action-persistence" else presentation.focus,
            manualPause = paused && nav.screen == Screen.HOME,
            confirmStop = confirm,
        )
    }
        .stateIn(viewModelScope, SharingStarted.Eagerly, present(StartState(), Screen.HOME, "action-main", updates = updates))
    fun resume() {
        viewModelScope.launch {
            manual.refresh()
            if (navigation.value.screen == Screen.SETUP && coordinator.state.value.phase == Phase.STOPPED) start()
        }
    }
    fun died() {
        coordinator.died()
        val current = navigation.value
        if (current.screen == Screen.HOME && current.returnFocus !in listOf("action-language", "action-diagnostics", "action-discovery")) {
            navigation.value = Navigation()
        }
    }
    fun focusStart() { navigation.value = Navigation(); resume() }
    fun settingsFailed() = coordinator.settingsFailed()
    fun caller(label: String?) { caller.value = label }
    private fun openPersistence(returnFocus: String) {
        cancelPending()
        open(SettingsBoot, returnFocus)
    }
    fun open(destination: Destination, returnFocus: String) {
        returned(returnFocus)
        outgoing.trySend(HomeEvent.Open(destination, returnFocus))
    }
    fun returned(focus: String) {
        navigation.value = navigation.value.copy(returnFocus = focus)
    }
    fun cancelPending() {
        if (startup?.isActive == true) coordinator.cancel()
        startup?.cancel()
    }
    fun back() {
        cancelPending()
        navigation.value = navigation.value.copy(screen = Screen.HOME)
        resume()
    }
    fun leave() {
        cancelPending()
        outgoing.trySend(HomeEvent.Close)
    }
    fun act(action: Action) {
        when (action) {
            Action.ENABLE -> routed { navigation.value = Navigation(Screen.SETUP) }
            Action.START -> routed(::start)
            Action.RETRY_RESUME -> start()
            Action.STOP -> {
                val target = ui.value.stopTarget ?: return
                navigation.value = navigation.value.copy(confirmation = target)
            }
            Action.KEEP_RUNNING -> {
                navigation.value = navigation.value.copy(returnFocus = if (ui.value.confirmStop) "action-stop" else "action-main", confirmation = null)
            }
            Action.CONFIRM_STOP -> {
                val target = navigation.value.confirmation
                navigation.value = Navigation()
                if (target != null) manual.stop(target)
            }
            Action.CANCEL -> { coordinator.cancel(); startup?.cancel(); navigation.value = Navigation(); resume() }
            Action.REAUTHORIZE -> viewModelScope.launch {
                startup?.cancelAndJoin()
                coordinator.cancelAndJoin()
                start()
            }
            Action.HELP -> { cancelPending(); navigation.value = Navigation(Screen.HELP, "action-help") }
            Action.DETAILS -> navigation.value = Navigation(Screen.DETAILS, "action-main")
            Action.BACK -> back()
            Action.REFRESH -> resume()
            Action.SETTINGS -> outgoing.trySend(HomeEvent.Settings(coordinator.state.value.developer))
            Action.APPS -> open(ApplicationsList, "action-apps")
            Action.DIAGNOSTICS -> {
                returned("action-diagnostics")
                outgoing.trySend(HomeEvent.Diagnostics)
            }
            Action.DISCOVERY -> open(DiscoverList, "action-discovery")
            Action.PERSISTENCE -> openPersistence("action-persistence")
            Action.UPDATES -> open(SettingsUpdates, "action-updates")
            Action.LANGUAGE -> open(SettingsLanguage, "action-language")
            Action.RETURN -> outgoing.trySend(HomeEvent.Close)
            Action.EXPIRY, Action.DISABLE_EXPIRY, Action.RENEW, Action.DISABLE_PERSISTENCE, Action.UPDATE, Action.CHECK, Action.AUTO, Action.PRERELEASES, Action.RESUME_HOME -> Unit
        }
    }
    fun diagnosticsRecovery() = returned("action-main")

    private fun routed(proceed: () -> Unit) {
        viewModelScope.launch {
            when (startRoute()) {
                StartRoute.START -> proceed()
                StartRoute.DISCLOSURE, StartRoute.ERROR -> openPersistence("action-main")
            }
        }
    }
    private fun start() {
        if (startup?.isActive == true) return
        val starting = navigation.value.copy(returnFocus = "action-main")
        navigation.value = starting
        startup = viewModelScope.launch {
            if (manual.start()) {
                recovered()
                navigation.compareAndSet(starting, Navigation())
            }
        }
    }
    companion object {
        fun present(state: StartState, screen: Screen, restore: String, caller: String? = null, updates: Boolean = true,
            target: ITsuyuServer? = null, manual: ManualServiceStatus = ManualServiceStatus.IDLE, paused: Boolean = false): HomeUi {
            val main: Control
            val title: Int
            val body: Int
            when (screen) {
                Screen.HELP -> {
                    title = R.string.help_title; body = R.string.help_body
                    main = Control("action-back", R.string.return_home, Action.BACK)
                }
                Screen.DETAILS -> {
                    title = R.string.details_title
                    body = if (state.phase == Phase.RUNNING) R.string.details_running else R.string.details_stopped
                    main = Control("action-back", R.string.return_home, Action.BACK)
                }
                else -> when {
                    screen == Screen.HOME && manual == ManualServiceStatus.STOPPING -> {
                        title = R.string.stop_progress_title; body = R.string.stop_progress_body
                        main = Control("action-apps", R.string.access_apps, Action.APPS)
                    }
                    screen == Screen.HOME && manual == ManualServiceStatus.SHUTDOWN_UNVERIFIED -> {
                        title = R.string.stop_error_title; body = R.string.stop_unverified
                        main = Control("action-main", R.string.stop_check_status, Action.REFRESH)
                    }
                    screen == Screen.HOME && manual == ManualServiceStatus.SAVE_FAILED -> {
                        title = R.string.stop_error_title; body = R.string.stop_save_failed
                        main = Control("action-main", R.string.stop_check_status, Action.REFRESH)
                    }
                    screen == Screen.HOME && target != null && (paused || manual == ManualServiceStatus.RESUME_FAILED) -> {
                        title = R.string.running_title
                        body = if (manual == ManualServiceStatus.RESUME_FAILED) R.string.stop_resume_failed else R.string.stop_resume_pending
                        main = Control("action-main", R.string.retry, Action.RETRY_RESUME)
                    }
                    state.phase == Phase.RUNNING -> {
                        title = R.string.running_title; body = R.string.running_body
                        main = Control("action-main", R.string.details_title, Action.DETAILS)
                    }
                    state.phase in listOf(Phase.CONNECTING, Phase.AUTHORIZING, Phase.LAUNCHING) -> {
                        title = if (state.phase == Phase.AUTHORIZING) R.string.auth_title else R.string.starting_title
                        body = if (state.phase == Phase.AUTHORIZING) R.string.auth_body else R.string.starting_body
                        main = Control("action-cancel", R.string.cancel, Action.CANCEL)
                    }
                    state.phase == Phase.ERROR -> {
                        title = R.string.error_title
                        body = when (state.failure) {
                            Failure.SETTINGS -> R.string.error_settings
                            Failure.ENDPOINT, Failure.UNSUPPORTED -> R.string.error_endpoint
                            Failure.KEY -> R.string.error_key
                            Failure.AUTHENTICATION -> R.string.error_auth
                            Failure.TIMEOUT -> R.string.error_timeout
                            Failure.BUSY -> R.string.error_busy
                            else -> R.string.error_launch
                        }
                        main = if (state.failure == Failure.SETTINGS) Control("action-main", R.string.open_settings, Action.SETTINGS)
                            else Control("action-main", R.string.retry, Action.START)
                    }
                    state.phase == Phase.SETUP && state.debugging == Debugging.UNKNOWN -> {
                        title = R.string.setup_title; body = R.string.error_unknown_settings
                        main = Control("action-main", R.string.open_settings, Action.SETTINGS)
                    }
                    screen == Screen.SETUP && state.debugging != Debugging.ENABLED -> {
                        title = if (state.developer) R.string.setup_debug_title else R.string.setup_developer_title
                        body = if (state.developer) R.string.setup_debug_body else R.string.setup_developer_body
                        main = Control("action-settings", R.string.open_settings, Action.SETTINGS)
                    }
                    state.phase == Phase.SETUP -> {
                        title = R.string.setup_title; body = R.string.setup_body
                        main = Control("action-main", R.string.enable, Action.ENABLE)
                    }
                    state.phase == Phase.CHECKING -> {
                        title = R.string.checking_title; body = R.string.checking_body
                        main = Control("action-main", R.string.refresh, Action.REFRESH)
                    }
                    else -> {
                        title = R.string.stopped_title; body = R.string.stopped_body
                        main = Control("action-main", R.string.start, Action.START)
                    }
                }
            }
            val home = screen == Screen.HOME
            val returning = caller?.takeIf { home && state.phase == Phase.RUNNING && manual == ManualServiceStatus.IDLE }
            val stopping = home && manual == ManualServiceStatus.STOPPING
            val stopTarget = target?.takeIf { home && !stopping }
            val controls = listOfNotNull(returning?.let { Control("action-return", R.string.return_to_caller, Action.RETURN, listOf(it)) }) + main +
                (if (state.phase == Phase.AUTHORIZING && screen in listOf(Screen.HOME, Screen.SETUP)) listOf(Control("action-reauthorize", R.string.retry_authorization, Action.REAUTHORIZE)) else emptyList()) +
                if (home) listOfNotNull(
                    stopTarget?.let { Control("action-stop", R.string.stop_tsuyu, Action.STOP) },
                    Control("action-apps", R.string.access_apps, Action.APPS).takeUnless { stopping },
                    Control("action-diagnostics", R.string.diagnostics_title, Action.DIAGNOSTICS),
                    Control("action-discovery", R.string.discovery_title, Action.DISCOVERY),
                    Control("action-updates", R.string.updates_title, Action.UPDATES).takeIf { updates },
                    Control("action-persistence", R.string.persistence_title, Action.PERSISTENCE),
                    Control("action-help", R.string.help_title, Action.HELP),
                    Control("action-language", R.string.language_title, Action.LANGUAGE),
                ) else emptyList()
            val wanted = when {
                !home -> main.id
                returning != null && restore == "action-main" -> "action-return"
                else -> restore
            }
            val busy = stopping || state.phase in listOf(Phase.CHECKING, Phase.CONNECTING, Phase.AUTHORIZING, Phase.LAUNCHING)
            val focus = FocusPolicy.neighbour(wanted, after = controls.map { it.id }) { controls.first().id }
            return HomeUi(screen, title, body, controls, focus, busy = busy, stopTarget = stopTarget)
        }
    }
}
