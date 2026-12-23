/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.home

import androidx.annotation.StringRes
import fr.sygix.tsuyu.LostSetting
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.applications.ClientsState
import fr.sygix.tsuyu.distribution.UpdateStatus
import fr.sygix.tsuyu.language.AppLanguage
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.persistence.StoredPersistence
import fr.sygix.tsuyu.start.ManualServiceStatus
import fr.sygix.tsuyu.start.StartState
import fr.sygix.tsuyu.ui.theme.AppState
import fr.sygix.tsuyu.ui.theme.MascotCue

internal data class HomeUpdates(val status: UpdateStatus = UpdateStatus.CURRENT, val installed: String? = null)

internal data class HomeState(
    val start: StartState = StartState(),
    val manual: ManualServiceStatus = ManualServiceStatus.IDLE,
    val paused: Boolean = false,
    val serverAlive: Boolean = false,
    val compatible: Boolean = true,
    val persistence: PersistenceUi = PersistenceUi(),
    val saved: StoredPersistence? = null,
    val starting: Boolean = false,
    val clients: ClientsState = ClientsState.Loading,
    val lost: Set<LostSetting> = emptySet(),
    val catalogCount: Int? = null,
    val updates: HomeUpdates? = null,
    val language: AppLanguage? = null,
    val caller: String? = null,
    val confirmingStop: Boolean = false,
)

internal enum class HeroLook { ACTIVE, STOPPED, PAUSED, TROUBLE }

internal enum class HeroAction(@param:StringRes val label: Int) {
    CONFIGURE(R.string.home_configure),
    START(R.string.home_start),
    RESUME(R.string.home_resume),
    REFRESH(R.string.home_refresh),
    CHECK_STOP(R.string.home_check_state),
    CANCEL(R.string.home_cancel),
    ASK_AGAIN(R.string.home_ask_again),
    RETRY(R.string.home_retry),
    RETRY_STOP(R.string.home_retry),
    REPAIR(R.string.home_repair),
    RENEW(R.string.home_renew),
    RETURN(R.string.home_return),
}

internal enum class HomeHero(
    @param:StringRes val title: Int,
    @param:StringRes val body: Int,
    val action: HeroAction? = null,
    val look: HeroLook = HeroLook.ACTIVE,
) {
    RUNNING(R.string.home_running, R.string.home_running_body),
    RUNNING_NOT_ASKED(R.string.home_running, R.string.home_running_not_asked),
    RUNNING_NO_ACCESS(R.string.home_running, R.string.home_running_no_access),
    RUNNING_ACCESS_LOST(R.string.home_running, R.string.home_running_access_lost),
    RUNNING_APP_FAILED(R.string.home_running, R.string.home_running_app_failed),
    STOPPING(R.string.home_stopping, R.string.home_stopping_body, look = HeroLook.PAUSED),
    STOP_UNVERIFIED(R.string.home_stop_unverified, R.string.home_stop_unverified_body, HeroAction.CHECK_STOP, HeroLook.TROUBLE),
    PAUSE_NOT_SAVED(R.string.home_pause_not_saved, R.string.home_pause_not_saved_body, HeroAction.RETRY_STOP, HeroLook.TROUBLE),
    PAUSE_NOT_LIFTED(R.string.home_pause_not_lifted, R.string.home_pause_not_lifted_body, HeroAction.RETRY, HeroLook.TROUBLE),
    RENEW(R.string.home_renew_title, R.string.home_renew_body, HeroAction.RENEW, HeroLook.TROUBLE),
    CHECKING(R.string.home_checking, R.string.home_checking_body, HeroAction.REFRESH),
    STARTING(R.string.home_starting, R.string.home_starting_body, HeroAction.CANCEL),
    WAITING_FOR_ANDROID(R.string.home_waiting, R.string.home_waiting_body, HeroAction.ASK_AGAIN),
    CONFIGURE(R.string.home_configure_title, R.string.home_configure_body, HeroAction.CONFIGURE),
    PAUSED(R.string.home_paused, R.string.home_paused_body, HeroAction.RESUME, HeroLook.PAUSED),
    PAUSED_NO_DEBUGGING(R.string.home_paused, R.string.home_no_debugging, HeroAction.RESUME, HeroLook.PAUSED),
    RESTART_FAILED(R.string.home_restart_failed, R.string.home_restart_failed_body, HeroAction.REPAIR, HeroLook.TROUBLE),
    STOPPED(R.string.home_stopped, R.string.home_stopped_body, HeroAction.START, HeroLook.STOPPED),
    NO_DEBUGGING(R.string.home_stopped, R.string.home_no_debugging, HeroAction.START, HeroLook.STOPPED),
    FAILED_SETTINGS(R.string.home_start_failed, R.string.home_failed_settings, HeroAction.RETRY, HeroLook.TROUBLE),
    FAILED_DEBUGGING(R.string.home_start_failed, R.string.home_failed_debugging, HeroAction.RETRY, HeroLook.TROUBLE),
    FAILED_REFUSED(R.string.home_start_failed, R.string.home_failed_refused, HeroAction.RETRY, HeroLook.TROUBLE),
    FAILED_TIMEOUT(R.string.home_start_failed, R.string.home_failed_timeout, HeroAction.RETRY, HeroLook.TROUBLE),
    FAILED_BUSY(R.string.home_start_failed, R.string.home_failed_busy, HeroAction.RETRY, HeroLook.TROUBLE),
    FAILED_UNCONFIRMED(R.string.home_start_failed, R.string.home_failed_unconfirmed, HeroAction.RETRY, HeroLook.TROUBLE),
}

internal sealed interface HomeNotice {
    data object AskedAgain : HomeNotice
    data class Lost(val settings: Set<LostSetting>) : HomeNotice {
        val text get() = when (settings.singleOrNull()) {
            LostSetting.AUTHORIZATIONS -> R.string.home_lost_authorizations
            LostSetting.STARTUP -> R.string.home_lost_startup
            LostSetting.SOURCES -> R.string.home_lost_sources
            null -> R.string.home_lost_several
        }
    }
    data class Updated(val version: String) : HomeNotice
}

internal data class HomeApp(val uid: Int, val packageName: String, val names: List<String>, @param:StringRes val access: Int)

internal sealed interface HomeApps {
    data class Cards(val apps: List<HomeApp>) : HomeApps
    enum class Message(@param:StringRes val title: Int, @param:StringRes val body: Int) : HomeApps {
        LOADING(R.string.home_apps_loading, R.string.home_apps_loading_body),
        EMPTY(R.string.home_apps_empty, R.string.home_apps_empty_body),
        STOPPED(R.string.home_apps_stopped, R.string.home_apps_stopped_body),
        UNAVAILABLE(R.string.home_apps_unavailable, R.string.home_apps_unavailable_body),
    }
}

internal enum class HomeTile(@param:StringRes val label: Int) {
    BOOT(R.string.home_tile_boot),
    UPDATES(R.string.home_tile_updates),
    LANGUAGE(R.string.home_tile_language),
    PAUSE(R.string.home_tile_pause),
}

internal enum class TileLook { ON, OFF, NIGHT }

internal enum class TileStatus(@param:StringRes val text: Int, val look: TileLook = TileLook.ON, val state: AppState = AppState.Working) {
    BOOT_ON(R.string.home_boot_on),
    BOOT_OFF(R.string.home_boot_off, TileLook.OFF),
    BOOT_CHECKING(R.string.home_state_checking, TileLook.OFF),
    BOOT_REPAIR(R.string.home_boot_repair, TileLook.OFF, AppState.BootFailed),
    BOOT_AUTHORIZATION(R.string.home_boot_authorization, TileLook.OFF, AppState.TvNotRecognised),
    UPDATES_CURRENT(R.string.home_updates_current),
    UPDATES_UNCHECKED(R.string.home_updates_unchecked),
    UPDATES_AVAILABLE(R.string.home_updates_available),
    UPDATES_INSTALLED(R.string.home_updates_installed),
    UPDATES_BLOCKED(R.string.home_updates_blocked, state = AppState.UpdateBlocked),
    LANGUAGE(R.string.home_language_system),
    SERVICE_ACTIVE(R.string.home_state_active),
    SERVICE_STOPPING(R.string.home_state_stopping),
    SERVICE_PAUSED(R.string.home_state_paused, TileLook.NIGHT, AppState.Paused),
    SERVICE_STOPPED(R.string.home_state_stopped, TileLook.OFF, AppState.Unavailable),
    SERVICE_CHECKING(R.string.home_state_checking, TileLook.OFF),
    SERVICE_UNKNOWN(R.string.home_state_unknown, TileLook.OFF, AppState.StopUnconfirmed),
}

internal sealed interface HomeFocus {
    data object Hero : HomeFocus
    data object Apps : HomeFocus
    data class App(val uid: Int) : HomeFocus
    data object Discover : HomeFocus
}

internal data class HomeUi(
    val hero: HomeHero,
    val action: HeroAction?,
    val apps: HomeApps,
    val tiles: Map<HomeTile, TileStatus>,
    val focus: HomeFocus,
    val appsFocus: HomeFocus,
    val notice: HomeNotice? = null,
    val caller: String? = null,
    val language: AppLanguage? = null,
    val catalogCount: Int? = null,
    val confirmingStop: Boolean = false,
    val cue: MascotCue? = null,
) {
    val canCancel get() = hero == HomeHero.WAITING_FOR_ANDROID
    val actions get() = listOfNotNull(action, HeroAction.CANCEL.takeIf { canCancel })
    val canStop get() = tiles[HomeTile.PAUSE] == TileStatus.SERVICE_ACTIVE
}
