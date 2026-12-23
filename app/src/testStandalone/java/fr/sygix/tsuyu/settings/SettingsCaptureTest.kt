/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import fr.sygix.tsuyu.host.backLabel
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.SettingsBoot
import fr.sygix.tsuyu.host.SettingsDetails
import fr.sygix.tsuyu.host.SettingsOverview
import fr.sygix.tsuyu.host.Home
import fr.sygix.tsuyu.ipc.Preparation
import fr.sygix.tsuyu.language.AppLanguage
import fr.sygix.tsuyu.language.LanguageScreen
import fr.sygix.tsuyu.language.LanguageState
import fr.sygix.tsuyu.language.LanguageUi
import fr.sygix.tsuyu.persistence.KeyRefreshOutcome
import fr.sygix.tsuyu.persistence.ManualPause
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.persistence.RestartOutcome
import fr.sygix.tsuyu.start.ManualServiceStatus
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartState
import fr.sygix.tsuyu.ui.scaffold.Section
import fr.sygix.tsuyu.ui.StopConfirmation
import fr.sygix.tsuyu.ui.capture
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.update.Release
import fr.sygix.tsuyu.update.UpdateController
import fr.sygix.tsuyu.update.UpdatePhase
import fr.sygix.tsuyu.update.UpdateUi
import fr.sygix.tsuyu.update.UpdatesPresenter
import fr.sygix.tsuyu.update.UpdatesScreen
import java.io.File
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "fr-w960dp-h540dp-xhdpi")
class SettingsCaptureTest {
    @get:Rule val compose = createComposeRule()

    private val off = PersistenceUi(loading = false, enabledKnown = true)
    private val ready = off.copy(enabled = true, uid = Preparation.READY, pkg = Preparation.READY, expiry = 604_800_000)
    private val offer = Release("v0.9.0", "0.9.0", 900099, false, "https://example.org/a.apk", 4, "c".repeat(64), "https://example.org/v0.9.0")
    private val current = UpdateUi(installed = "0.8.0", checkedAt = 1_798_013_520_000, result = UpdateController.UP_TO_DATE)
    private val available = current.copy(offer = offer, result = UpdateController.AVAILABLE)

    private fun shoot(vararg boards: Pair<Any, @Composable () -> Unit>) {
        val shown = mutableStateOf(boards.first())
        compose.setContent { key(shown.value.first) { shown.value.second() } }
        boards.forEach {
            compose.runOnIdle { shown.value = it }
            compose.onNodeWithTag("qr-placeholder").assertDoesNotExist()
            compose.capture("SET.${it.first}")
        }
    }

    private fun frame(opener: Destination = SettingsOverview) = ScreenFrame(Section.SETTINGS, opener.backLabel)

    private fun service(phase: Phase, manual: ManualServiceStatus = ManualServiceStatus.IDLE, pause: ManualPause = ManualPause.INACTIVE) =
        SettingsPresenter.present(StartState(phase), manual, pause, phase == Phase.RUNNING, ready, UpdatesPresenter.summary(current))

    private fun details(ui: SettingsUi): @Composable () -> Unit = { DetailsScreen(ui, "0.8.0", frame(), {}, {}, {}, {}) }
    private fun startup(state: PersistenceUi, paused: Boolean = false): @Composable () -> Unit =
        { StartupScreen(StartupPresenter.present(state, StartState(Phase.RUNNING), paused), frame(), {}, {}) }
    private fun expiry(state: PersistenceUi, attempted: Boolean = false): @Composable () -> Unit =
        { ExpiryScreen(StartupPresenter.expiry(state, attempted), frame(SettingsBoot), {}) }
    private fun updates(state: UpdateUi, running: Boolean = true): @Composable () -> Unit =
        { UpdatesScreen(UpdatesPresenter.present(state, running), frame(), Dispatchers.Unconfined) {} }
    private fun language(state: LanguageState): @Composable () -> Unit = { LanguageScreen(LanguageUi(state), frame(), {}, {}) }

    @Test fun overviewAndDetails() = shoot(
        1 to { SettingsScreen(service(Phase.RUNNING), null, frame(Home), {}, {}, {}, {}) },
        3 to details(service(Phase.RUNNING)),
        4 to details(service(Phase.STOPPED)),
        5 to details(service(Phase.STOPPED, pause = ManualPause.ACTIVE)),
        "1-store" to { SettingsScreen(service(Phase.RUNNING).copy(updates = null), null, frame(Home), {}, {}, {}, {}) },
        6 to details(service(Phase.RUNNING, ManualServiceStatus.SHUTDOWN_UNVERIFIED)),
        33 to { AuthorScreen("0.8.0", frame(SettingsDetails), Dispatchers.Unconfined) },
    )

    @Test fun startup() = shoot(
        7 to startup(off),
        8 to startup(PersistenceUi()),
        9 to startup(ready),
        10 to startup(ready.copy(outcome = RestartOutcome.RUNNING)),
        11 to startup(ready, paused = true),
        12 to startup(ready.copy(uid = Preparation.UNSUPPORTED, pkg = Preparation.UNSUPPORTED)),
        13 to startup(ready.copy(error = true)),
        14 to startup(off.copy(error = true)),
        "unread" to startup(off.copy(error = true, unread = true)),
        15 to startup(ready.copy(keyRefresh = KeyRefreshOutcome.AUTHORIZATION_REQUIRED)),
        16 to startup(ready.copy(keyRefresh = KeyRefreshOutcome.FAILED)),
        17 to expiry(ready),
        18 to expiry(ready.copy(expiry = 0)),
        19 to expiry(ready.copy(expiry = null, error = true), attempted = true),
        20 to expiry(PersistenceUi()),
    )

    @Test fun updates() = shoot(
        21 to updates(current),
        22 to updates(available),
        23 to updates(available.copy(phase = UpdatePhase.DOWNLOADING)),
        24 to updates(available.copy(phase = UpdatePhase.WAITING, auto = true)),
        25 to updates(current.copy(result = "SIZE")),
        26 to updates(available, running = false),
        32 to updates(current.copy(auto = true, prereleases = true)),
        31 to updates(available.copy(auto = true, result = "PREPARATION")),
        34 to updates(available.copy(result = "NETWORK")),
        35 to updates(available.copy(result = "LIMITED")),
    )

    @Test fun languages() = shoot(
        27 to language(LanguageState(system = AppLanguage.FRENCH)),
        28 to language(LanguageState(AppLanguage.FRENCH, AppLanguage.FRENCH)),
        30 to language(LanguageState()),
    )

    @Test fun stopConfirmation() {
        compose.setContent { StopConfirmation({}, {}) }
        val image = compose.onNodeWithTag("stop-confirmation").captureToImage().asAndroidBitmap()
        val file = File("build/captures/SET-stop.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
