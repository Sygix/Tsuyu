/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.rememberDrawerState
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.capture
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComponentGalleryTest {
    @get:Rule val compose = createComposeRule()

    private fun show(name: String, focus: String, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent { CompositionLocalProvider(LocalDensity provides Density(2f, fontScale)) { TsuyuTheme { Box(Modifier.fillMaxSize().background(TsuyuColors.background)) { content() } } } }
        compose.onNodeWithText(focus).requestFocus()
        compose.waitForIdle()
        compose.capture(name)
        assertTrue(File("build/captures/$name.png").length() > 0)
    }

    @Test fun home() = show("gallery-home", "Découvrir plus d’applications") { Home() }

    @Test fun homeWithLargeText() = show("gallery-home-130", "Au démarrage", 1.3f) { Home() }

    @Composable
    private fun Home() {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 48.dp, vertical = 27.dp), Arrangement.spacedBy(12.dp)) {
            StatusHero("Tsuyu veille sur votre TV", message = "Vos applications ont l’accès dont elles ont besoin.", large = true, art = { HomeMascot() })
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.width(520.dp), Arrangement.spacedBy(12.dp)) {
                    SectionTitle("Applications autorisées", R.drawable.ic_apps, Modifier.fillMaxWidth()) {
                        ActionButton("Tout voir", {}, variant = ActionVariant.Text, icon = R.drawable.ic_arrow_forward)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        AppCard("SygixOs", "Toujours autorisée", {}, Tone.Primary, Modifier.width(160.dp).heightIn(min = 107.dp))
                        AppCard("Remote+", "Refusée", {}, Tone.Peach, Modifier.width(160.dp).heightIn(min = 107.dp), Severity.Attention)
                        AppCard("Launcher", "Jusqu’à la fermeture", {}, Tone.Sun, Modifier.width(160.dp).heightIn(min = 107.dp))
                    }
                    DiscoverBanner("Découvrir plus d’applications", "8 applications compatibles avec Tsuyu", {}, Modifier.width(520.dp).heightIn(min = 107.dp))
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Tile("Au démarrage", "Activé", {}, R.drawable.ic_restart_alt, Tone.Sun, Modifier.width(156.dp).heightIn(min = 107.dp))
                    Tile("Langue", "Français", {}, R.drawable.ic_translate, Tone.Mint, Modifier.width(156.dp).heightIn(min = 107.dp))
                }
                RoundIconButton(R.drawable.ic_help, "Aide", {})
            }
        }
    }

    @Test fun section() = show("gallery-section", "Actualiser l’état") {
        Rail(
            listOf(RailEntry(1, "Accueil", R.drawable.ic_home), RailEntry(2, "Applications", R.drawable.ic_apps), RailEntry(3, "Aide", R.drawable.ic_help)),
            selected = 2, onSelect = {},
        ) {
            Column(Modifier.padding(start = 112.dp, end = 48.dp, top = 27.dp), Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip("Autorisées", true, {}, count = 3)
                    FilterChip("Refusées", false, {}, count = 1)
                }
                AppRow("SygixOs", "Toujours autorisée", {}, Tone.Primary)
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    StatusHero(
                        "Mise à jour impossible", Modifier.width(500.dp), "Le téléchargement est incomplet.", Tone.Neutral,
                        badge = { IconBadge(R.drawable.ic_error, Tone.Error, size = BadgeSize.Banner) },
                    ) {
                        StatusLine("Connexion interrompue", Severity.Failure)
                        ConnectionStep("Tsuyu a contacté l’application", StepState.Done)
                        ConnectionStep("L’application ne répond pas", StepState.Failed)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ActionButton("Actualiser l’état", {}, Modifier.width(280.dp), icon = R.drawable.ic_refresh)
                        ActionButton("Retirer l’accès", {}, Modifier.width(280.dp), ActionVariant.Danger, R.drawable.ic_block)
                        ActionButton("Démarrer", {}, Modifier.width(280.dp), ActionVariant.Hero, R.drawable.ic_restart_alt)
                        ActionButton("Indisponible", {}, Modifier.width(280.dp), enabled = false)
                    }
                }
                HintBar(listOf(Hint(HintKey.Left, "Menu"), Hint(HintKey.Vertical, "Parcourir"), Hint(HintKey.Back, "Retour aux paramètres")))
            }
        }
    }

    @Test fun openRail() {
        val rail = listOf(RailEntry(1, "Accueil", R.drawable.ic_home), RailEntry(2, "Applications", R.drawable.ic_apps))
        show("gallery-rail", "Applications") {
            Rail(rail, 2, {}, state = rememberDrawerState(DrawerValue.Open)) {
                ScreenMessage("Aucune application n’a demandé l’accès.", Modifier.fillMaxSize().padding(start = 112.dp)) {
                    ActionButton("Découvrir", {}, icon = R.drawable.ic_explore)
                }
            }
        }
    }

    @Test fun settings() = show("gallery-settings", "Détails") {
        Column(Modifier.padding(start = 112.dp, end = 48.dp, top = 115.dp), Arrangement.spacedBy(16.dp)) {
            Row(Modifier.height(160.dp), Arrangement.spacedBy(16.dp)) {
                val tile = Modifier.weight(1f).fillMaxHeight()
                Tile("Détails", "Tsuyu est actif", {}, R.drawable.ic_info, Tone.Neutral, tile, badgeTone = Tone.Primary, large = true)
                Tile("Au démarrage", "Échec", {}, R.drawable.ic_restart_alt, Tone.Sun, tile, Severity.Failure, large = true)
            }
            Row(Modifier.height(150.dp), Arrangement.spacedBy(16.dp)) {
                val tile = Modifier.weight(1f).fillMaxHeight()
                Tile("Pause", "Arrêter Tsuyu", {}, R.drawable.ic_pause, Tone.Lilac, tile, large = true)
                Tile("Mises à jour", "À jour", {}, R.drawable.ic_system_update, Tone.Primary, tile, large = true)
                Tile("Langue", "Langue du système", {}, R.drawable.ic_translate, Tone.Mint, tile, large = true)
            }
            ActionButton("Arrêter Tsuyu", {}, Modifier.width(280.dp), icon = R.drawable.ic_pause, badgeTone = Tone.Lilac)
        }
    }

    @Test fun consent() = show("gallery-consent", "Toujours autoriser") {
        Column(Modifier.padding(48.dp), Arrangement.spacedBy(20.dp)) {
            ActionGrid(
                listOf(
                    "Toujours autoriser" to "Accès permanent", "Jusqu’à la fermeture de l’application" to "À redemander ensuite",
                    "Jusqu’à l’arrêt de Tsuyu" to "Même si l’application se ferme", "Refuser" to "Aucun accès accordé",
                ),
            ) { (label, note), modifier ->
                ActionTile(label, {}, R.drawable.ic_schedule, modifier, note, if (label == "Refuser") Tone.Error else Tone.Mint)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                MascotBadge()
                QrImage("https://github.com/Sygix", "QR")
                listOf(Tone.Peach, Tone.Mint, Tone.Primary, Tone.Sun).forEach { IconBadge(R.drawable.ic_star, it, size = BadgeSize.Header) }
            }
        }
    }
}
