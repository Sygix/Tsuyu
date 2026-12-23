/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import androidx.activity.ComponentActivity
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.navigation3.runtime.NavBackStack
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.DiscoverDetail
import fr.sygix.tsuyu.host.DiscoverList
import fr.sygix.tsuyu.host.DiscoverQr
import fr.sygix.tsuyu.host.Home
import fr.sygix.tsuyu.host.TsuyuBackStack
import fr.sygix.tsuyu.host.TsuyuHost
import fr.sygix.tsuyu.start.forgetGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "fr-w960dp-h540dp-xhdpi")
internal class DiscoveryHostTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val catalogs = Catalogs(MemoryCatalog(official to document("one", "two", "three")), { error("Unexpected fetch") }, scope)

    @After fun cleanup() {
        scope.cancel()
        forgetGraph()
    }

    private fun host(): TsuyuHost {
        val host = TsuyuHost(compose.activity, TsuyuBackStack(NavBackStack<Destination>(Home, DiscoverList), mutableMapOf()) {}) { host ->
            entry<Home> {}
            discoverEntries(host) { catalogs }
        }
        compose.setContent { host.Display() }
        focused("App one")
        return host
    }

    @Test fun anAppThatIsNoLongerListedReturnsToTheList() {
        val host = host()
        for (page in listOf(DiscoverDetail("gone"), DiscoverQr("gone"))) {
            compose.runOnUiThread { host.open(page) }
            compose.waitForIdle()
            assertEquals(DiscoverList, host.stack.top)
        }
    }

    @Test fun backRestoresEachControlAndTheChipUntilDiscoverIsReopened() {
        val host = host()
        press(Key.DirectionUp)
        press(Key.DirectionRight)
        press(Key.DirectionCenter)
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        focused("Ouvrir la page officielle")
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        compose.onNodeWithText("Scannez ce code", substring = true).assertExists()
        back()
        focused("Afficher le QR code")
        back()
        focused("App two")
        compose.onNodeWithText("App one").assertDoesNotExist()
        back()
        assertEquals(listOf<Destination>(Home), host.stack.path.toList())
        compose.runOnUiThread { host.open(DiscoverList) }
        focused("App one")
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }
    private fun focused(text: String) = compose.onNode(isFocused() and hasText(text, substring = true)).assertIsFocused()
    private fun press(key: Key) {
        compose.onNode(isFocused()).performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }
}
