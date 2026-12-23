/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.settings

import android.content.Context
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.test.core.app.ApplicationProvider
import fr.sygix.tsuyu.MainActivity
import fr.sygix.tsuyu.TsuyuGraph
import fr.sygix.tsuyu.host.Home
import fr.sygix.tsuyu.host.SettingsOverview
import fr.sygix.tsuyu.host.TsuyuHost
import fr.sygix.tsuyu.persistence.PersistenceStore
import fr.sygix.tsuyu.start.forgetGraph
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
class SettingsNavigationTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val activity = Robolectric.buildActivity(MainActivity::class.java)
    private val host get() = activity.get().read<TsuyuHost>("host")
    private val stored = object : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) = transform(data.value).also { data.value = it }
    }

    @Before fun open() {
        val graph = TsuyuGraph.get(ApplicationProvider.getApplicationContext<Context>())
        runBlocking { graph.scope.coroutineContext.job.cancelAndJoin() }
        graph.io.write("workers", object : ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, LinkedBlockingQueue()) {
            override fun execute(task: Runnable) = task.run()
        })
        graph.persistence.write("data", stored)
        graph.persistence.write("state", PersistenceStore(stored).state)
        activity.setup()
        compose.waitForIdle()
        compose.runOnUiThread { host.open(SettingsOverview) }
        awaitTitle("Settings")
    }

    @After fun close() {
        activity.close()
        forgetGraph()
    }

    @Test fun backFromEachPageReturnsToTheTileThatOpenedItThenHome() {
        listOf("Details", "At startup", "Updates", "Language").forEach { tile ->
            enter(tile)
            awaitTitle(tile)
            back()
            awaitTitle("Settings")
            node(tile).assertIsFocused()
        }
        back()
        assertEquals(Home, host.stack.top)
    }

    @Test fun theAuthorPageShowsItsCodeAndReturnsToTheButtonInDetails() {
        enter("Details")
        awaitTitle("Details")
        enter("Show QR code")
        awaitTitle("About")
        await { compose.onAllNodes(hasTestTag("qr-image") and hasContentDescription("https://github.com/Sygix")) }
        back()
        awaitTitle("Details")
        node("Show QR code").assertIsFocused()
    }

    @Test fun theExpiryPageReturnsToItsEntryAndKeepingTheSettingGoesBackToo() {
        enter("At startup")
        awaitTitle("At startup")
        enter("Permanent authorization")
        awaitTitle("Permanent authorization")
        enter("Keep the current setting")
        awaitTitle("At startup")
        node("Permanent authorization").assertIsFocused()
    }

    private fun node(text: String) = compose.onNode(hasText(text) and hasClickAction())
    private fun back() = compose.runOnUiThread { activity.get().onBackPressedDispatcher.onBackPressed() }
    private fun awaitTitle(title: String) = await { compose.onAllNodes(hasTestTag("screen-title") and hasText(title)) }
    private fun await(nodes: () -> SemanticsNodeInteractionCollection) {
        compose.waitUntil(10_000) { nodes().fetchSemanticsNodes().size == 1 }
        compose.waitForIdle()
    }

    private fun enter(text: String) {
        node(text).requestFocus()
        node(text).performKeyInput { pressKey(Key.DirectionCenter) }
    }

    private fun Any.write(name: String, value: Any) = field(name).set(this, value)
    @Suppress("UNCHECKED_CAST")
    private fun <T> Any.read(name: String) = field(name).get(this) as T
    private fun Any.field(name: String) = javaClass.getDeclaredField(name).apply { isAccessible = true }
}
