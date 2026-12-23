/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import android.content.res.Configuration
import fr.sygix.tsuyu.ipc.Preparation
import fr.sygix.tsuyu.language.AppLanguage
import fr.sygix.tsuyu.language.LanguageScreen
import fr.sygix.tsuyu.language.LanguageState
import fr.sygix.tsuyu.language.LanguageUi
import fr.sygix.tsuyu.persistence.ManualPause
import fr.sygix.tsuyu.persistence.PersistenceUi
import fr.sygix.tsuyu.start.Failure
import fr.sygix.tsuyu.start.ManualServiceStatus
import fr.sygix.tsuyu.start.Phase
import fr.sygix.tsuyu.start.StartState
import fr.sygix.tsuyu.ui.capture
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.Section
import fr.sygix.tsuyu.update.Release
import fr.sygix.tsuyu.update.UpdateController
import fr.sygix.tsuyu.update.UpdatePhase
import fr.sygix.tsuyu.update.UpdateUi
import fr.sygix.tsuyu.update.UpdatesPresenter
import fr.sygix.tsuyu.update.UpdatesScreen
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
class SettingsLargeTextTest {
    @get:Rule val compose = createComposeRule()

    private val frame = ScreenFrame(Section.SETTINGS)
    private val off = PersistenceUi(loading = false, enabledKnown = true)
    private val ready = off.copy(enabled = true, uid = Preparation.READY, pkg = Preparation.READY, expiry = 604_800_000)
    private val offer = Release("v0.10.0", "0.10.0", 1_000_099, false, "https://example.org/a.apk", 4, "c".repeat(64), "https://example.org/v0.10.0")
    private val current = UpdateUi(installed = "0.9.0", checkedAt = 1_798_013_520_000, result = UpdateController.UP_TO_DATE)
    private val available = current.copy(offer = offer, result = UpdateController.AVAILABLE)
    private val updates = listOf(
        UpdateUi(installed = "0.9.0"), current, available, current.copy(result = "NETWORK"), current.copy(result = "SIZE"),
        available.copy(result = "INSTALL_UNCONFIRMED"), available.copy(result = "SERVICE", auto = true),
        available.copy(phase = UpdatePhase.WAITING), available.copy(phase = UpdatePhase.INSTALLING), current.copy(phase = UpdatePhase.CHECKING),
    )
    private val startups = listOf(
        off, ready, ready.copy(uid = Preparation.UNSUPPORTED, pkg = Preparation.UNSUPPORTED), ready.copy(error = true), off.copy(error = true, unread = true),
    )

    private fun ui(phase: Phase, failure: Failure? = null, startup: PersistenceUi = ready, update: UpdateUi = current, status: ManualServiceStatus = ManualServiceStatus.IDLE) =
        SettingsPresenter.present(StartState(phase, failure = failure), status, ManualPause.INACTIVE, phase == Phase.RUNNING, startup, UpdatesPresenter.summary(update))

    private fun whole(name: String, screens: List<@Composable () -> Unit>) {
        val shown = mutableStateOf("en" to 0)
        compose.setContent {
            val context = ApplicationProvider.getApplicationContext<Context>()
                .createConfigurationContext(Configuration(LocalConfiguration.current).apply { setLocale(Locale.forLanguageTag(shown.value.first)) })
            CompositionLocalProvider(
                LocalContext provides context, LocalConfiguration provides context.resources.configuration, LocalDensity provides Density(2f, 1.3f),
            ) { key(shown.value) { screens[shown.value.second]() } }
        }
        val cut = mutableListOf<String>()
        AppLanguage.entries.forEach { language ->
            screens.indices.forEach { index ->
                compose.runOnIdle { shown.value = language.tag to index }
                compose.waitForIdle()
                if (language == AppLanguage.GERMAN && index == screens.lastIndex) compose.capture("$name-de-130")
                val texts = texts()
                assertTrue("${language.tag} $index", texts.isNotEmpty())
                texts.filterNot { it.isWhole() }.forEach { cut += "${language.tag} $index: ${it.layoutInput.text}" }
            }
        }
        assertEquals(emptyList<String>(), cut.distinct())
    }

    private fun texts() = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        .fetchSemanticsNodes().map { node ->
            mutableListOf<TextLayoutResult>().also { node.config.getOrNull(SemanticsActions.GetTextLayoutResult)!!.action!!(it) }.single()
        }

    private fun TextLayoutResult.isWhole(): Boolean {
        val text = layoutInput.text.text
        return !hasVisualOverflow && (0 until lineCount - 1).all { line ->
            val end = getLineEnd(line)
            text[end - 1].let { it.isWhitespace() || it in "-/" } || text[end].isWhitespace()
        }
    }

    @Test fun theTilesKeepTheirWholeText() = whole("SET.1", updates.flatMap { update ->
        startups.map { startup -> screen(ui(Phase.RUNNING, startup = startup, update = update)) }
    } + listOf(Phase.STOPPED, Phase.ERROR, Phase.CHECKING).map { screen(ui(it)) } +
        listOf(screen(ui(Phase.RUNNING, status = ManualServiceStatus.STOPPING)), screen(ui(Phase.RUNNING, update = updates[6]))))

    private fun screen(ui: SettingsUi): @Composable () -> Unit = { SettingsScreen(ui, null, frame, {}, {}, {}, {}) }

    @Test fun theRowsKeepTheirWholeValue() = whole("SET.6", startups.map { rows(ui(Phase.RUNNING, startup = it)) } +
        Failure.entries.map { rows(ui(Phase.ERROR, it)) } + rows(ui(Phase.ERROR, Failure.KEY, ready.copy(error = true))))

    private fun rows(ui: SettingsUi): @Composable () -> Unit = { DetailsScreen(ui, "0.10.0-rc.1", frame, {}, {}, {}, {}) }

    @Test fun theOtherPagesKeepTheirWholeText() = whole("SET.22", updates.map { update ->
        @Composable { UpdatesScreen(UpdatesPresenter.present(update, true), frame, Dispatchers.Unconfined) {} }
    } + startups.map { startup ->
        @Composable { StartupScreen(StartupPresenter.present(startup, StartState(Phase.RUNNING), false), frame, {}, {}) }
    } + listOf(
        @Composable { ExpiryScreen(StartupPresenter.expiry(ready, false), frame) {} },
        @Composable { LanguageScreen(LanguageUi(LanguageState(system = AppLanguage.GERMAN)), frame, {}, {}) },
        @Composable { UpdatesScreen(UpdatesPresenter.present(available.copy(result = "TIMEOUT"), true), frame, Dispatchers.Unconfined) {} },
    ))
}
