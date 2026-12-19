/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.viewModelScope
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
internal class DiscoveryNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val official = CatalogRepository.official
    private val repo = CatalogRepository.parse("sample/list")!!
    private val officialFeed = document("one", "two")
    private val communityFeed = document("three")
    private lateinit var model: DiscoveryViewModel

    @After fun cleanup() { if (::model.isInitialized) model.viewModelScope.cancel() }

    @Test fun qrIsExplicitWithAHandlerAndBackRestoresTheInitiatingActions() {
        val launches = mutableListOf<Intent>()
        show(launch = launches::add)
        val first = "discovery-entry-${official.id}/org.example.one"
        val second = "discovery-entry-${official.id}/org.example.two"
        compose.onNodeWithTag(first).assertIsFocused()
        press(first, Key.DirectionRight)
        compose.onNodeWithTag(first).assertIsFocused()
        press(first, Key.DirectionDown)
        compose.onNodeWithTag(second).assertIsFocused()
        press(second, Key.DirectionCenter)
        compose.onNodeWithTag("discovery-open").assertIsFocused()
        press("discovery-open", Key.DirectionDown)
        press("discovery-show-qr", Key.DirectionDown)
        compose.onNodeWithTag("discovery-show-qr").assertIsFocused()
        press("discovery-show-qr", Key.DirectionLeft)
        compose.onNodeWithTag("discovery-description").assertIsFocused()
        press("discovery-description", Key.DirectionRight)
        press("discovery-open", Key.DirectionDown)
        compose.onNodeWithTag("discovery-show-qr").assertIsFocused()
        press("discovery-show-qr", Key.DirectionCenter)
        compose.onNodeWithTag("discovery-qr-back").assertIsFocused()
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            model.ui.value.qr != null
        }
        compose.onNodeWithTag("discovery-qr-image").assertIsDisplayed()
        assertTrue(launches.isEmpty())
        val bitmap = requireNotNull(model.ui.value.qr)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
        assertEquals("https://example.org/two", QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text)
        back()
        compose.onNodeWithTag("discovery-show-qr").assertIsFocused()
        press("discovery-show-qr", Key.DirectionUp)
        press("discovery-open", Key.DirectionCenter)
        assertEquals(Intent.ACTION_VIEW, launches.single().action)
        assertEquals("https://example.org/two", launches.single().dataString)
        back()
        compose.onNodeWithTag(second).assertIsFocused()
    }

    @Test fun missingHandlerMovesFocusToQrWithoutLeavingDetails() {
        show { throw ActivityNotFoundException() }
        val first = "discovery-entry-${official.id}/org.example.one"
        press(first, Key.DirectionCenter)
        press("discovery-open", Key.DirectionCenter)
        compose.onNodeWithTag("discovery-issue").assertIsDisplayed()
        compose.onNodeWithTag("discovery-show-qr").assertIsFocused()
        assertTrue(model.ui.value.page is DiscoveryPage.Details)
    }

    @Test
    @Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
    fun showsLocalizedCategoriesWithoutAddingAFocusStop() {
        show { error("Unexpected external navigation") }
        val first = "discovery-entry-${official.id}/org.example.one"
        val second = "discovery-entry-${official.id}/org.example.two"
        compose.onNodeWithTag(first).assertIsFocused().assertTextContains("App one").assertTextContains("· Personnalisation")
        press(first, Key.DirectionCenter)
        compose.onNodeWithTag("discovery-category", useUnmergedTree = true).assertIsDisplayed().assertTextEquals("Personnalisation")
        compose.onNodeWithTag("discovery-open").assertIsFocused()
        back()
        compose.onNodeWithTag(first).assertIsFocused()
        press(first, Key.DirectionDown)
        compose.onNodeWithTag(second).assertIsFocused().assertTextContains("App two").assertTextContains("· Outils")
        press(second, Key.DirectionCenter)
        compose.onNodeWithTag("discovery-category", useUnmergedTree = true).assertIsDisplayed().assertTextEquals("Outils")
        compose.onNodeWithTag("discovery-open").assertIsFocused()
    }

    @Test fun invalidAddStaysEditableAndRemovalPreservesOfflineOfficialRows() {
        show { error("Unexpected external navigation") }
        val first = "discovery-entry-${official.id}/org.example.one"
        val community = "discovery-entry-${repo.id}/org.example.three"
        compose.onNodeWithTag(first).assertIsFocused()
        press(first, Key.DirectionUp)
        press("discovery-manage", Key.DirectionCenter)
        press("discovery-add", Key.DirectionCenter)
        compose.onNodeWithTag("discovery-input").assertIsFocused().performTextInput("https://github.com/account")
        press("discovery-input", Key.DirectionDown)
        compose.onNodeWithTag("discovery-confirm").assertIsFocused()
        press("discovery-confirm", Key.DirectionCenter)
        compose.onNodeWithTag("discovery-issue").assertIsDisplayed()
        compose.onNodeWithTag("discovery-input").assertIsFocused()
        back()
        compose.onNodeWithTag("discovery-add").assertIsFocused()
        press("discovery-add", Key.DirectionDown)
        press("discovery-source-${repo.id}", Key.DirectionCenter)
        press("discovery-refresh-${repo.id}", Key.DirectionCenter)
        compose.waitUntil(5_000) { model.ui.value.sources.last().problem == CatalogProblem.NETWORK }
        compose.onNodeWithTag("discovery-problem").assertIsDisplayed()
        press("discovery-refresh-${repo.id}", Key.DirectionDown)
        press("discovery-remove", Key.DirectionCenter)
        compose.onNodeWithTag("discovery-add").assertIsFocused()
        back()
        compose.onNodeWithTag("discovery-manage").assertIsFocused()
        compose.onNodeWithTag(first).assertExists()
        compose.onNodeWithTag(community).assertDoesNotExist()
    }

    @Test fun showsCommunityDestinationBeforeActivationWithLargeTextAndLongContent() {
        val host = List(3) { "a".repeat(62) }.joinToString(".") + ".example.org"
        val record = """{"packageName":"org.example.longapp","name":"${"Title ".repeat(13)}","summary":"${"Long summary ".repeat(20)}","url":"https://$host/project","category":"tools"}"""
        val text = """{"schemaVersion":1,"apps":[$record]}"""
        val longer = CatalogDocument(text, CatalogFeed.parse(text))
        val launches = mutableListOf<Intent>()
        show(community = longer, official = document(), fontScale = 1.4f, launch = launches::add)
        compose.onNodeWithText("· Tools", useUnmergedTree = true).assertIsDisplayed()
        press("discovery-entry-${repo.id}/org.example.longapp", Key.DirectionCenter)
        compose.onNodeWithTag("discovery-identity").assertIsDisplayed()
        compose.onNodeWithTag("discovery-domain", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("discovery-open").assertIsFocused()
        press("discovery-open", Key.DirectionCenter)
        assertEquals("https://$host/project", launches.single().dataString)
    }

    private fun show(
        community: CatalogDocument = communityFeed,
        official: CatalogDocument = officialFeed,
        fontScale: Float = 1f,
        launch: (Intent) -> Unit,
    ) {
        compose.runOnUiThread {
            model = DiscoveryViewModel(
                object : CatalogStorage {
                    override val catalogs = MutableStateFlow(listOf(
                        SavedCatalog(CatalogRepository.official, CatalogSnapshot(official.apps, 100)),
                        SavedCatalog(repo, CatalogSnapshot(community.apps, 200)),
                    ))

                    override suspend fun beginRefresh(repository: CatalogRepository) = 1L
                    override suspend fun replace(repository: CatalogRepository, token: Long, text: String, updatedAt: Long): Boolean =
                        error("Unexpected write")
                    override suspend fun add(repository: CatalogRepository, text: String, updatedAt: Long): AddCatalogResult =
                        error("Unexpected write")

                    override suspend fun remove(repository: CatalogRepository) {
                        assertEquals(repo, repository)
                        catalogs.value = catalogs.value.filterNot { it.repository == repository }
                    }
                },
                reader = { throw CatalogException(CatalogProblem.NETWORK) },
            )
        }
        compose.setContent {
            BackHandler { model.back() }
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                DiscoveryScreen(model.ui.collectAsState().value, model, { app ->
                    if (!openCatalogPage(app, launch)) model.openFailed()
                }, { model.back() })
            }
        }
    }

    private fun press(id: String, key: Key) = compose.onNodeWithTag(id).performKeyInput { keyDown(key); keyUp(key) }
    private fun back() = compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }

    private fun document(vararg ids: String): CatalogDocument {
        val records = ids.joinToString(",") {
            val category = if (it == "one") "personalization" else "tools"
            """{"packageName":"org.example.$it","name":"App $it","summary":"An app for Android TV.","url":"https://example.org/$it","category":"$category"}"""
        }
        val text = """{"schemaVersion":1,"apps":[$records]}"""
        return CatalogDocument(text, CatalogFeed.parse(text))
    }
}
