/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.DiscoverDetail
import fr.sygix.tsuyu.host.DiscoverList
import fr.sygix.tsuyu.host.DiscoverSources
import fr.sygix.tsuyu.host.Home
import fr.sygix.tsuyu.host.Section
import fr.sygix.tsuyu.ui.capture
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "fr-w960dp-h540dp-xhdpi")
internal class DiscoveryScreenTest {
    @get:Rule val compose = createComposeRule()
    private val storage = MemoryCatalog(official to document("one", "two", "three"), community to document("four"))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var answer: suspend () -> CatalogDocument = { throw CatalogException(CatalogProblem.NETWORK) }
    private val catalogs = Catalogs(storage, { answer() }, scope)
    private val models = ViewModelStore()
    private val opened = mutableListOf<CatalogApp>()
    private var opens by mutableStateOf(true)
    private var height by mutableStateOf(540.dp)

    @After fun cleanup() {
        models.clear()
        scope.cancel()
    }

    @Test fun theFirstAppTakesFocusOnceTheListArrives() {
        val list = CompletableDeferred<CatalogDocument>()
        answer = { list.await() }
        storage.forget()
        showList()
        focused("Gérer les sources")
        compose.capture("DISC.4")
        list.complete(document("one", "two"))
        focused("App one")
    }

    @Test fun anEmptyListOffersToTryAgain() {
        storage.forget()
        showList()
        focused("Réessayer")
        answer = { document() }
        press(Key.DirectionCenter)
        compose.onNodeWithText("Cette source ne contient aucune application pour le moment.").assertExists()
        focused("Réessayer")
        compose.capture("DISC.6")
        answer = { document("one") }
        press(Key.DirectionCenter)
        focused("App one")
    }

    @Test fun aChipFiltersTheListAndDownReachesItsFirstApp() {
        showList()
        focused("App one")
        compose.capture("DISC.1")
        press(Key.DirectionUp)
        focused("Toutes")
        press(Key.DirectionRight)
        press(Key.DirectionCenter)
        focused("Personnalisation")
        compose.onNodeWithText("App one").assertDoesNotExist()
        compose.capture("DISC.17")
        press(Key.DirectionDown)
        focused("App two")
    }

    @Test fun leftOpensTheRailAndRightReturnsToTheSameApp() {
        showList()
        press(Key.DirectionDown)
        focused("App two")
        press(Key.DirectionLeft)
        compose.onNode(isFocused() and hasTestTag("rail-item")).assertExists()
        press(Key.DirectionRight)
        focused("App two")
    }

    @Test fun aChipIsKeptAfterDetailsAndResetWhenDiscoverReopens() {
        var model by mutableStateOf(DiscoverViewModel(catalogs))
        var shown by mutableStateOf(true)
        var restored: FocusKey? = null
        compose.setContent {
            if (shown) DiscoverScreen(model.ui.collectAsState().value, frame(Home, restored), model, { shown = false }, {})
        }
        press(Key.DirectionUp)
        press(Key.DirectionRight)
        press(Key.DirectionCenter)
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        compose.onNodeWithText("App two").assertDoesNotExist()
        restored = DiscoverFocus.Entry(official.entry("two")).key
        shown = true
        focused("App two")
        compose.onNodeWithText("App one").assertDoesNotExist()
        shown = false
        compose.waitForIdle()
        restored = null
        model = DiscoverViewModel(catalogs)
        shown = true
        focused("App one")
    }

    @Test fun aCategoryWithoutAppsSaysSoAndKeepsItsChip() {
        storage.put(official, document("one"))
        showList()
        press(Key.DirectionUp)
        press(Key.DirectionRight)
        press(Key.DirectionCenter)
        focused("Personnalisation")
        compose.onNodeWithText("Aucune application dans cette catégorie pour le moment.").assertExists()
    }

    @Test fun aFailedRefreshKeepsTheSavedListBelowTheBanner() {
        catalogs.open()
        catalogs.refresh(official)
        showList()
        focused("App one")
        compose.onNodeWithText("Actualisation impossible", substring = true).assertExists()
        compose.capture("DISC.5")
        press(Key.DirectionUp)
        focused("Réessayer")
        press(Key.DirectionCenter)
        focused("Réessayer")
    }

    @Test fun theOfficialPageOpensOnceItsSourceAndSiteWereShown() {
        showDetail(official.entry("one"))
        compose.capture("DISC.7")
        pressOpen()
        assertEquals("example.org", opened.single().domain)
    }

    @Test fun openShowsTheIdentityUntilItHasBeenFullyVisible() {
        height = short
        showDetail(official.entry("one"))
        pressOpen()
        compose.onNodeWithTag("discover-identity").assertIsFocused()
        assertTrue(opened.isEmpty())
        height = 540.dp
        compose.waitForIdle()
        press(Key.DirectionRight)
        pressOpen()
        assertEquals("example.org", opened.single().domain)
    }

    @Test fun anotherDestinationForTheOpenEntryMustBeSeenAgain() {
        showDetail(official.entry("one"))
        height = short
        compose.waitForIdle()
        pressOpen()
        assertEquals("example.org", opened.single().domain)
        storage.put(official, document("one", site = "other.example"))
        compose.waitForIdle()
        pressOpen()
        compose.onNodeWithTag("discover-identity").assertIsFocused()
        assertEquals("example.org", opened.single().domain)
    }

    @Test fun anIdentityTallerThanTheScreenOpensOnceScrolledThrough() {
        height = short
        showDetail(community.entry("four"))
        pressOpen()
        compose.onNodeWithTag("discover-identity").assertIsFocused()
        repeat(12) { press(Key.DirectionDown) }
        repeat(12) { press(Key.DirectionUp) }
        press(Key.DirectionRight)
        pressOpen()
        assertEquals("example.org", opened.single().domain)
    }

    @Test fun aPageThatDoesNotOpenFocusesTheQrCode() {
        opens = false
        showDetail(community.entry("four"))
        compose.capture("DISC.10")
        pressOpen()
        focused("Afficher le QR code")
        compose.onNodeWithText("Impossible d’ouvrir la page sur cette TV. Utilisez le QR code.").assertExists()
        compose.capture("DISC.8")
    }

    @Test fun largeTextKeepsTheIdentityAndTheErrorReadable() {
        opens = false
        showDetail(community.entry("four"), 1.3f)
        pressOpen()
        focused("Afficher le QR code")
        repeat(4) { press(Key.DirectionDown) }
        compose.capture("DISC.8-130")
        for (text in listOf(
            "Impossible d’ouvrir la page sur cette TV. Utilisez le QR code.", "example.org",
            "La compatibilité est indiquée par la personne qui publie la source.",
        )) {
            val node = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
            assertEquals(text, node.size.height, node.boundsInRoot.height.roundToInt())
        }
    }

    @Test fun theQrPageFocusesTheCodeAndNamesTheSite() {
        val model = model(DiscoverDetailViewModel(official.entry("one"), catalogs))
        compose.setContent { DiscoverQrScreen(model.ui.collectAsState().value, frame(DiscoverDetail(official.entry("one"))), Dispatchers.Unconfined) {} }
        compose.onNodeWithTag("qr-card").assertIsFocused()
        compose.onNodeWithText("Site\u00A0: example.org").assertExists()
        val code = compose.onNodeWithTag("qr-image", useUnmergedTree = true).captureToImage().asAndroidBitmap()
        val pixels = IntArray(code.width * code.height)
        code.getPixels(pixels, 0, code.width, 0, 0, code.width, code.height)
        val source = RGBLuminanceSource(code.width, code.height, pixels)
        assertEquals(document("one").apps.single().page.toString(), QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text)
        compose.capture("DISC.9")
    }

    @Test fun onlyTheExactPageOfAnAppIsOpenedOutsideTsuyu() {
        val app = document("one").apps.single()
        val launches = mutableListOf<Intent>()
        assertTrue(openCatalogPage(app) { launches += it })
        val intent = launches.single()
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(app.page.toString(), intent.dataString)
        assertEquals(setOf(Intent.CATEGORY_BROWSABLE), intent.categories)
        for (failure in listOf(ActivityNotFoundException(), SecurityException())) {
            assertFalse("$failure", openCatalogPage(app) { throw failure })
        }
    }

    @Test fun removingASourceReturnsToTheRefreshOfTheOneLeft() {
        val model = model(SourcesViewModel(catalogs))
        compose.setContent { SourcesScreen(model.ui.collectAsState().value, frame(DiscoverList), model) {} }
        focused("Actualiser")
        compose.capture("DISC.11")
        press(Key.DirectionDown)
        press(Key.DirectionRight)
        focused("Retirer cette source")
        press(Key.DirectionCenter)
        compose.onNodeWithText(community.id).assertDoesNotExist()
        focused("Actualiser")
        compose.capture("DISC.19")
    }

    @Test fun anInvalidSourceFocusesTheFieldAndAValidOneCloses() {
        val model = model(AddSourceViewModel(catalogs))
        var closed = 0
        compose.setContent {
            AddSourceScreen(model.ui.collectAsState().value, frame(DiscoverSources), model::input, model::confirm) { closed++ }
        }
        compose.capture("DISC.18")
        repeat(2) {
            press(Key.DirectionDown)
            focused("Vérifier et ajouter")
            press(Key.DirectionCenter)
            compose.onNodeWithText("Entrez seulement propriétaire/nom, sans rien après.").assertExists()
        }
        compose.capture("DISC.12")
        compose.onNode(isFocused()).performTextInput("sample/other")
        press(Key.DirectionDown)
        press(Key.DirectionCenter)
        focused("Vérifier et ajouter")
        compose.capture("DISC.13")
        answer = { document("five") }
        press(Key.DirectionCenter)
        compose.waitForIdle()
        assertEquals(1, closed)
    }

    private fun showList() {
        val model = model(DiscoverViewModel(catalogs))
        compose.setContent { DiscoverScreen(model.ui.collectAsState().value, frame(Home), model, {}, {}) }
    }

    private fun showDetail(id: String, scale: Float = 1f) {
        val model = model(DiscoverDetailViewModel(id, catalogs))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                Box(Modifier.height(height)) {
                    DiscoverDetailScreen(model.ui.collectAsState().value, frame(DiscoverList), model, { opened += it; opens }, {}, {})
                }
            }
        }
    }

    private fun frame(opener: Destination, restored: FocusKey? = null) = ScreenFrame(Section.DISCOVER, opener, restored)
    private fun <T : ViewModel> model(model: T) = model.also { models.put("model", it) }
    private fun MemoryCatalog.forget() {
        put(official, null)
        drop(community)
    }
    private fun pressOpen() {
        focused("Ouvrir la page officielle")
        press(Key.DirectionCenter)
    }
    private fun focused(text: String) = compose.onNode(isFocused() and hasText(text, substring = true)).assertIsFocused()
    private fun press(key: Key) = compose.onNode(isFocused()).performKeyInput { pressKey(key) }

    private companion object {
        val short = 160.dp
    }
}
