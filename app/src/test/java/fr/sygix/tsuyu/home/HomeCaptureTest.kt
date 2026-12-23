/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.home

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.clients.ClientsState
import fr.sygix.tsuyu.LostSetting
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.distribution.UpdateStatus
import fr.sygix.tsuyu.persistence.KeyRefreshOutcome
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.persistence.RestartOutcome
import fr.sygix.tsuyu.persistence.StoredPersistence
import fr.sygix.tsuyu.start.Failure
import fr.sygix.tsuyu.start.ManualServiceStatus
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartState
import fr.sygix.tsuyu.ui.LargeText
import fr.sygix.tsuyu.ui.capture
import fr.sygix.tsuyu.ui.inLanguage
import fr.sygix.tsuyu.ui.languages
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.Section
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "fr-w960dp-h540dp-xhdpi")
class HomeCaptureTest {
    @get:Rule val compose = createComposeRule()

    private val stopped = runningHome.copy(start = StartState(Phase.STOPPED), serverAlive = false)
    private val empty = runningHome.copy(clients = ClientsState.Ready(emptyList()))
    private val boards = mapOf(
        1 to runningHome,
        2 to stopped.copy(paused = true),
        3 to stopped,
        4 to stopped.copy(start = StartState(Phase.CONNECTING)),
        5 to stopped.copy(start = StartState(Phase.CHECKING)),
        6 to stopped.copy(saved = StoredPersistence(), persistence = PersistenceUi(loading = false, enabledKnown = true)),
        8 to runningHome.copy(manual = ManualServiceStatus.STOPPING),
        9 to runningHome.copy(manual = ManualServiceStatus.SHUTDOWN_UNVERIFIED),
        10 to stopped.copy(persistence = stopped.persistence.copy(outcome = RestartOutcome.TIMEOUT)),
        11 to stopped.copy(start = StartState(Phase.ERROR, failure = Failure.ENDPOINT)),
        12 to runningHome.copy(caller = "SygixOs"),
        13 to runningHome.copy(updates = HomeUpdates(installed = "0.9.0")),
        14 to runningHome.copy(updates = null),
        15 to runningHome.copy(updates = HomeUpdates(UpdateStatus.BLOCKED)),
        16 to runningHome.copy(compatible = false),
        17 to stopped.copy(saved = StoredPersistence(), start = StartState(Phase.AUTHORIZING)),
        18 to empty,
        19 to runningHome.copy(persistence = runningHome.persistence.copy(keyRefresh = KeyRefreshOutcome.AUTHORIZATION_REQUIRED)),
        20 to empty.copy(lost = setOf(LostSetting.AUTHORIZATIONS)),
        21 to runningHome.copy(lost = setOf(LostSetting.STARTUP), persistence = PersistenceUi(loading = false, enabledKnown = true)),
        22 to runningHome.copy(lost = setOf(LostSetting.SOURCES)),
        23 to stopped.copy(start = StartState(Phase.AUTHORIZING)),
    )

    @Test fun boards() {
        var board by mutableStateOf(1)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            key(board) { HomeScreen(HomePresenter.present(boards.getValue(board)), ScreenFrame(Section.HOME), {}, {}, {}, {}, {}) }
        }
        boards.keys.forEach { number ->
            compose.runOnUiThread { board = number }
            Snapshot.sendApplyNotifications()
            compose.mainClock.advanceTimeBy(1_000)
            compose.capture("HOME.$number")
        }
        assertAllDifferent(boards.keys.map { "HOME.$it" })
    }

    @Test fun largeText() {
        asTelevision()
        var focused by mutableStateOf("home-app-1")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LargeText {
                key(focused) {
                    HomeScreen(HomePresenter.present(runningHome), ScreenFrame(Section.HOME, restored = FocusKey(focused)), {}, {}, {}, {}, {})
                }
            }
        }
        mapOf("home-help" to "top", "home-tile-pause" to "bottom").forEach { (key, name) ->
            compose.runOnUiThread { focused = key }
            Snapshot.sendApplyNotifications()
            compose.mainClock.advanceTimeBy(1_000)
            compose.capture("HOME.1-130-$name")
        }
        assertAllDifferent(listOf("HOME.1-130-top", "HOME.1-130-bottom"))
    }

    @Test fun stopConfirmation() {
        compose.setContent {
            HomeScreen(HomePresenter.present(runningHome.copy(confirmingStop = true)), ScreenFrame(Section.HOME), {}, {}, {}, {}, {})
        }
        val image = compose.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, true)
        val panel = compose.onNodeWithTag("stop-confirmation").captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        Canvas(image).apply {
            drawColor(Color.argb(153, 0, 0, 0))
            drawBitmap(panel, (image.width - panel.width) / 2f, (image.height - panel.height) / 2f, null)
        }
        File("build/captures/HOME.7.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun bothActionsOfTheWaitStayReadableWithLargeTextInEveryLanguage() {
        asTelevision()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val languages = listOf("en", "fr", "de", "es", "it").associateWith {
            context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(it)) })
        }
        var language by mutableStateOf("en")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LargeText {
                CompositionLocalProvider(LocalContext provides languages.getValue(language)) {
                    key(language) { HomeScreen(HomePresenter.present(boards.getValue(17)), ScreenFrame(Section.HOME), {}, {}, {}, {}, {}) }
                }
            }
        }
        languages.forEach { (tag, localized) ->
            compose.runOnUiThread { language = tag }
            Snapshot.sendApplyNotifications()
            compose.mainClock.advanceTimeBy(1_000)
            listOf(R.string.home_ask_again, R.string.home_cancel).forEach { label ->
                val layouts = mutableListOf<TextLayoutResult>()
                compose.onNode(hasText(localized.getString(label)) and hasClickAction().not(), useUnmergedTree = true)
                    .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                assertEquals("$tag ${localized.getString(label)}", 1 to false, layouts.single().let { it.lineCount to it.hasVisualOverflow })
            }
            compose.capture("HOME.17-130-$tag")
        }
        assertAllDifferent(languages.keys.map { "HOME.17-130-$it" })
    }

    @Test fun theSystemLanguageStaysOnOneLineInEveryLanguage() {
        asTelevision()
        var language by mutableStateOf("en")
        val ui = HomePresenter.present(runningHome.copy(language = null))
        compose.mainClock.autoAdvance = false
        compose.setContent { LargeText(language) { key(language) { HomeScreen(ui, ScreenFrame(Section.HOME), {}, {}, {}, {}, {}) } } }
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (tag in languages) {
            compose.runOnUiThread { language = tag }
            Snapshot.sendApplyNotifications()
            compose.mainClock.advanceTimeBy(1_000)
            val state = context.inLanguage(tag).resources.getString(R.string.home_language_system)
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNode(hasText(state) and hasClickAction().not(), useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertEquals("$tag $state", 1, layouts.single().lineCount)
            compose.capture("HOME.language.$tag")
        }
    }

    private fun assertAllDifferent(names: List<String>) {
        val same = names.groupBy { File("build/captures/$it.png").readBytes().contentHashCode() }.values.filter { it.size > 1 }
        assertEquals(emptyList<List<String>>(), same)
    }
}
