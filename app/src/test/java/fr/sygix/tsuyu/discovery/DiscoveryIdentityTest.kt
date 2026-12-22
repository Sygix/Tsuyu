/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
internal class DiscoveryIdentityTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val catalogs = MutableStateFlow(listOf(saved("https://example.org/one")))
    private val opened = mutableListOf<CatalogApp>()
    private var height by mutableStateOf(540.dp)
    private var shown by mutableStateOf(true)
    private lateinit var model: DiscoveryViewModel

    @Before fun create() = compose.runOnUiThread {
        model = DiscoveryViewModel(object : CatalogStorage {
            override val catalogs = this@DiscoveryIdentityTest.catalogs
            override suspend fun beginRefresh(repository: CatalogRepository) = error("Unexpected refresh")
            override suspend fun replace(repository: CatalogRepository, token: Long, text: String, updatedAt: Long) =
                error("Unexpected write")
            override suspend fun add(repository: CatalogRepository, text: String, updatedAt: Long) = error("Unexpected write")
            override suspend fun remove(repository: CatalogRepository) = error("Unexpected write")
        }, { error("Unexpected fetch") })
    }

    @After fun cleanup() = model.viewModelScope.cancel()

    @Test fun openWaitsForAFullyVisibleIdentityAndKeepsItSeenOnceHiddenAgain() {
        height = short
        show()
        openDetails()
        assertOpenFocusesTheHiddenIdentity()
        assertFalse(model.ui.value.identitySeen)
        height = 540.dp
        compose.waitForIdle()
        assertTrue(model.ui.value.identitySeen)
        height = short
        compose.waitForIdle()
        assertTrue(model.ui.value.identitySeen)
        press("discovery-identity", Key.DirectionDown)
        pressOpen()
        assertEquals(listOf(entry().app), opened)
    }

    @Test fun anotherDestinationForTheOpenEntryMustBeSeenAgain() {
        show()
        openDetails()
        assertTrue(model.ui.value.identitySeen)
        height = short
        compose.waitForIdle()
        assertTrue(model.ui.value.identitySeen)
        catalogs.value = listOf(saved("https://other.example/one"))
        compose.waitForIdle()
        assertEquals("other.example", (model.ui.value.page as DiscoveryPage.Details).entry.app.domain)
        assertOpenFocusesTheHiddenIdentity()
    }

    @Test fun recreationForgetsTheSeenIdentity() {
        show()
        openDetails()
        assertTrue(model.ui.value.identitySeen)
        height = short
        compose.activityRule.scenario.recreate()
        show()
        assertOpenFocusesTheHiddenIdentity()
    }

    @Test fun leavingTheCompositionForgetsTheSeenIdentity() {
        show()
        openDetails()
        assertTrue(model.ui.value.identitySeen)
        shown = false
        compose.waitForIdle()
        assertFalse(model.ui.value.identitySeen)
        height = short
        shown = true
        assertOpenFocusesTheHiddenIdentity()
    }

    @Test fun visibleIdentityIsReportedAgainAfterQrAndBackWithinOneFrame() {
        show()
        openDetails()
        compose.runOnIdle {
            model.openQr(entry())
            model.back()
            assertFalse(model.ui.value.identitySeen)
        }
        compose.waitForIdle()
        assertTrue(model.ui.value.identitySeen)
        press("discovery-show-qr", Key.DirectionUp)
        pressOpen()
        assertEquals(listOf(entry().app), opened)
    }

    private fun assertOpenFocusesTheHiddenIdentity() {
        compose.waitForIdle()
        assertFalse(model.ui.value.identitySeen)
        pressOpen()
        compose.onNodeWithTag("discovery-identity").assertIsFocused()
        assertTrue(opened.isEmpty())
    }

    private fun show() {
        compose.runOnUiThread {
            compose.activity.setContent {
                if (shown) Box(Modifier.height(height)) {
                    DiscoveryScreen(model.ui.collectAsState().value, model, { opened += it }, { model.back() })
                }
            }
        }
        compose.waitForIdle()
    }

    private fun entry() = model.ui.value.sources.first().entries.single()
    private fun openDetails() {
        compose.runOnIdle { model.openDetails(entry()) }
        compose.waitForIdle()
    }
    private fun pressOpen() {
        compose.onNodeWithTag("discovery-open").assertIsFocused()
        press("discovery-open", Key.DirectionCenter)
    }
    private fun press(id: String, key: Key) = compose.onNodeWithTag(id).performKeyInput { keyDown(key); keyUp(key) }

    private fun saved(url: String): SavedCatalog {
        val text = """{"schemaVersion":1,"apps":[{"packageName":"org.example.one","name":"App one","summary":"An app for Android TV.","url":"$url","category":"tools"}]}"""
        return SavedCatalog(CatalogRepository.official, CatalogSnapshot(CatalogFeed.parse(text), 100))
    }

    private companion object {
        val short = 100.dp
    }
}
