/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme
import fr.sygix.tsuyu.R

object TsuyuColors {
    val background = Color(0xFF10161E)
    val surface = Color(0xFF1A2430)
    val surfaceHigh = Color(0xFF243140)
    val surfaceHighest = Color(0xFF2E3D4F)
    val scrim = Color(0x990A0F15)
    val text = Color(0xFFE6EDF5)
    val muted = Color(0xFFAEBBCB)
    val quiet = Color(0xFF8FA0B5)
    val focus = Color(0xFFFFFFFF)

    val primary = Color(0xFFA8D5FF)
    val onPrimary = Color(0xFF003353)
    val primaryContainer = Color(0xFF16507E)
    val onPrimaryContainer = Color(0xFFD3E8FF)
    val primaryContainerEnd = Color(0xFF1E6398)
    val primarySupporting = Color(0xFFCEDDF5)
    val primaryTint = Color(0xFF1F3F60)
    val primaryPanelEnd = Color(0xFF103B5E)

    val lilac = Color(0xFFCDB8FF)
    val onLilac = Color(0xFF2E1F63)
    val lilacContainer = Color(0xFF4A3A7E)
    val onLilacContainer = Color(0xFFEADDFF)
    val lilacContainerEnd = Color(0xFF5E4C99)
    val lilacTint = Color(0xFF33295A)

    val mint = Color(0xFF7EE0C3)
    val onMint = Color(0xFF00382E)
    val mintContainer = Color(0xFF0F5245)
    val onMintContainer = Color(0xFFA6F5DC)
    val mintContainerEnd = Color(0xFF16695A)
    val mintSupporting = Color(0xFFC4EBDD)
    val mintTint = Color(0xFF123F37)
    val mintHeroEnd = Color(0xFF0B3A31)

    val peach = Color(0xFFFFB68F)
    val onPeach = Color(0xFF4F1F05)
    val peachContainer = Color(0xFF6B3419)
    val onPeachContainer = Color(0xFFFFDCC9)
    val peachContainerEnd = Color(0xFF9A4A22)
    val peachSupporting = Color(0xFFFFD3BC)
    val peachTint = Color(0xFF4E2A1A)
    val peachHeaderStart = Color(0xFF5A2A14)

    val sun = Color(0xFFF2D06B)
    val onSun = Color(0xFF3A2E00)
    val sunContainer = Color(0xFF564400)
    val onSunContainer = Color(0xFFFFE9A3)
    val sunContainerEnd = Color(0xFF6E5800)
    val sunTint = Color(0xFF463D12)
    val sunPanelEnd = Color(0xFF3E3300)
    val sunHeaderStart = Color(0xFF4A3D00)

    val night = Color(0xFF9A9EE0)
    val onNight = Color(0xFF14183A)
    val nightContainer = Color(0xFF1B1F3B)
    val onNightContainer = Color(0xFFC9CBF2)
    val nightContainerEnd = Color(0xFF0F1324)
    val nightSupporting = Color(0xFF9A9EC9)

    val error = Color(0xFFFF6B6B)
    val onError = Color(0xFF410002)
    val errorContainer = Color(0xFF8C1D18)
    val onErrorContainer = Color(0xFFFFDAD6)
    val errorLine = Color(0xFFFF9C9C)

    val raised = surfaceHigh
    val secondary = muted
    val outline = Color(0xFF667585)
}

object TsuyuSpacing {
    val safeHorizontal = 48.dp
    val safeVertical = 27.dp
    val contentStart = 112.dp
    val railStart = 20.dp
    val railEnd = 240.dp
    val hintArea = 53.dp
    val titleTop = 3.dp
    val titleGap = 6.dp
    val header = 72.dp
    val headerCompact = 62.dp
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 20.dp
    val xxl = 28.dp

    val horizontal = safeHorizontal
    val vertical = safeVertical
    val gutter = 48.dp
    val gap = 16.dp
    val actionGap = 12.dp
    val panelRadius = 12.dp
}

@OptIn(ExperimentalTextApi::class)
private fun figtree(weight: FontWeight) =
    Font(R.font.figtree, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

private val Figtree = FontFamily(listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map(::figtree))

private fun role(size: TextUnit, weight: FontWeight, line: TextUnit = 1.2.em) =
    TextStyle(fontFamily = Figtree, fontSize = size, fontWeight = weight, lineHeight = line)

object TsuyuType {
    val display = role(32.sp, FontWeight.Bold)
    val headline = role(28.sp, FontWeight.SemiBold)
    val titleL = role(22.sp, FontWeight.SemiBold)
    val titleM = role(18.sp, FontWeight.SemiBold)
    val bodyL = role(16.sp, FontWeight.Medium, 1.25.em)
    val bodyM = role(16.sp, FontWeight.Medium, 1.25.em)
    val labelL = role(16.sp, FontWeight.Medium)
    val labelM = role(16.sp, FontWeight.Normal)
    val supportingAid = role(12.sp, FontWeight.Normal, 1.25.em)

    val title = 36.sp
    val titleLine = 44.sp
    val body = 20.sp
    val supporting = 18.sp
    val action = 20.sp
    val brandHome = 24.sp
    val brandCompact = 18.sp
}

@Composable
fun TsuyuTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = remember {
            darkColorScheme(
                primary = TsuyuColors.primary,
                onPrimary = TsuyuColors.onPrimary,
                primaryContainer = TsuyuColors.primaryContainer,
                onPrimaryContainer = TsuyuColors.onPrimaryContainer,
                background = TsuyuColors.background,
                onBackground = TsuyuColors.text,
                surface = TsuyuColors.surface,
                onSurface = TsuyuColors.text,
                surfaceVariant = TsuyuColors.surfaceHigh,
                onSurfaceVariant = TsuyuColors.muted,
                border = TsuyuColors.outline,
                error = TsuyuColors.error,
                onError = TsuyuColors.onError,
                errorContainer = TsuyuColors.errorContainer,
                onErrorContainer = TsuyuColors.onErrorContainer,
                scrim = TsuyuColors.scrim,
            )
        },
        typography = remember {
            Typography(
                displayLarge = TsuyuType.display, displayMedium = TsuyuType.display, displaySmall = TsuyuType.display,
                headlineLarge = TsuyuType.headline, headlineMedium = TsuyuType.headline, headlineSmall = TsuyuType.headline,
                titleLarge = TsuyuType.titleL, titleMedium = TsuyuType.titleM, titleSmall = TsuyuType.titleM,
                bodyLarge = TsuyuType.bodyL, bodyMedium = TsuyuType.bodyM, bodySmall = TsuyuType.bodyM,
                labelLarge = TsuyuType.labelL, labelMedium = TsuyuType.labelM, labelSmall = TsuyuType.labelM,
            )
        },
        content = content,
    )
}
