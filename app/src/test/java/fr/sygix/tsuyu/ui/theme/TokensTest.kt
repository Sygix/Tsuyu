/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TokensTest {
    private val roles = with(TsuyuType) {
        mapOf(
            "display" to display, "headline" to headline, "titleL" to titleL, "titleM" to titleM, "bodyL" to bodyL,
            "bodyM" to bodyM, "labelL" to labelL, "labelM" to labelM, "supportingAid" to supportingAid,
        )
    }

    @Test fun colourRolesMatchTheDesignSystem() {
        with(TsuyuColors) {
            mapOf(
                background to 0xFF10161E, surface to 0xFF1A2430, surfaceHigh to 0xFF243140, surfaceHighest to 0xFF2E3D4F,
                text to 0xFFE6EDF5, muted to 0xFFAEBBCB, focus to 0xFFFFFFFF, scrim to 0x990A0F15,
                primary to 0xFFA8D5FF, onPrimary to 0xFF003353, primaryContainer to 0xFF16507E, onPrimaryContainer to 0xFFD3E8FF,
                lilac to 0xFFCDB8FF, onLilac to 0xFF2E1F63, lilacContainer to 0xFF4A3A7E, onLilacContainer to 0xFFEADDFF,
                mint to 0xFF7EE0C3, onMint to 0xFF00382E, mintContainer to 0xFF0F5245, onMintContainer to 0xFFA6F5DC,
                peach to 0xFFFFB68F, onPeach to 0xFF4F1F05, peachContainer to 0xFF6B3419, onPeachContainer to 0xFFFFDCC9,
                sun to 0xFFF2D06B, onSun to 0xFF3A2E00, sunContainer to 0xFF564400, onSunContainer to 0xFFFFE9A3,
                night to 0xFF9A9EE0, onNight to 0xFF14183A, nightContainer to 0xFF1B1F3B, onNightContainer to 0xFFC9CBF2,
                error to 0xFFFF6B6B, onError to 0xFF410002, errorContainer to 0xFF8C1D18, onErrorContainer to 0xFFFFDAD6,
            ).forEach { (role, value) -> assertEquals(Color(value), role) }
        }
    }

    @Test fun typeRolesKeepTheirSizeAndWeight() {
        fun role(size: Int, weight: FontWeight) = size.sp to weight
        assertEquals(
            mapOf(
                "display" to role(32, FontWeight.Bold), "headline" to role(28, FontWeight.SemiBold),
                "titleL" to role(22, FontWeight.SemiBold), "titleM" to role(18, FontWeight.SemiBold),
                "bodyL" to role(16, FontWeight.Medium), "bodyM" to role(16, FontWeight.Medium),
                "labelL" to role(16, FontWeight.Medium), "labelM" to role(16, FontWeight.Normal),
                "supportingAid" to role(12, FontWeight.Normal),
            ),
            roles.mapValues { (_, style: TextStyle) -> style.fontSize to style.fontWeight },
        )
    }

    @Test fun onlyTheSupportingAidIsBelowSixteen() {
        assertEquals(setOf("supportingAid"), roles.filterValues { it.fontSize.value < 16 }.keys)
        assertTrue(roles.values.all { it.fontSize.value >= 12 })
    }

    private fun contrast(a: Color, b: Color) = (maxOf(a.luminance(), b.luminance()) + 0.05f) / (minOf(a.luminance(), b.luminance()) + 0.05f)

    @Test fun statusColoursAreReadableOnEverySurfaceTheyUse() {
        val neutral = with(TsuyuColors) { listOf(background, surface, surfaceHigh, surfaceHighest) }
        val tones = Tone.entries - Tone.Error - Tone.Neutral
        Severity.entries.forEach { severity ->
            neutral.forEach { assertTrue("$severity line", contrast(severity.lineColor(null), it) >= 4.5f) }
            tones.forEach { tone ->
                listOf(tone.container, TsuyuGradients.heroEnd(tone)).forEach {
                    assertTrue("$severity line on $tone", contrast(severity.lineColor(tone), it) >= 4.5f)
                }
                listOf(tone.container, tone.containerEnd, tone.tint).forEach {
                    assertTrue("$severity icon on $tone", contrast(severity.iconColor, it) >= 3f)
                }
            }
        }
    }

    @Test fun toneTextIsReadableOnItsWholeContainer() {
        Tone.entries.forEach { tone ->
            listOf(tone.container, tone.containerEnd, TsuyuGradients.heroEnd(tone), TsuyuGradients.panelEnd(tone)).forEach { surface ->
                assertTrue("$tone text", contrast(tone.onContainer, surface) >= 4.5f)
            }
            listOf(tone.container, tone.containerEnd, TsuyuGradients.heroEnd(tone), TsuyuGradients.panelEnd(tone)).forEach { surface ->
                assertTrue("$tone message", contrast(tone.supporting, surface) >= 4.5f)
            }
            assertTrue("$tone row", contrast(TsuyuColors.muted, tone.tint) >= 4.5f)
        }
    }

    @Test fun anInitialIsTheFirstWholeCharacter() {
        val names = listOf("sygixOs", "  été", "\uD83C\uDFAC Player", "e\u0301cran", "", "  ")
        assertEquals(listOf("S", "É", "\uD83C\uDFAC", "E\u0301", "", ""), names.map(::initialOf))
    }

    @Test fun eachStateHasOneStatusColour() {
        val failures = setOf(
            AppState.ActionFailed, AppState.ConnectionFailed, AppState.StopUnconfirmed, AppState.BootFailed, AppState.TvNotRecognised,
        )
        val attention = setOf(
            AppState.InProgress, AppState.SavedListOnly, AppState.SettingsLost, AppState.AccessEnded, AppState.AccessRefused,
            AppState.UpdateBlocked, AppState.StartUnconfirmed,
        )
        AppState.entries.forEach { state ->
            val expected = if (state in failures) Severity.Failure else if (state in attention) Severity.Attention else Severity.None
            assertEquals(state.name, expected, severityOf(state))
        }
        assertEquals(TsuyuColors.error, Severity.Failure.tone?.accent)
        assertEquals(TsuyuColors.sun, Severity.Attention.tone?.accent)
    }
}
