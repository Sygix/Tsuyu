/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape

enum class Tone(
    val accent: Color,
    val onAccent: Color,
    val container: Color,
    val onContainer: Color,
    val containerEnd: Color,
    val supporting: Color,
    val tint: Color,
    val shape: Shape,
) {
    Sun(
        TsuyuColors.sun, TsuyuColors.onSun, TsuyuColors.sunContainer, TsuyuColors.onSunContainer,
        TsuyuColors.sunContainerEnd, TsuyuColors.onSunContainer, TsuyuColors.sunTint, TsuyuShapes.cookie12,
    ),
    Primary(
        TsuyuColors.primary, TsuyuColors.onPrimary, TsuyuColors.primaryContainer, TsuyuColors.onPrimaryContainer,
        TsuyuColors.primaryContainerEnd, TsuyuColors.primarySupporting, TsuyuColors.primaryTint, TsuyuShapes.cookie9,
    ),
    Mint(
        TsuyuColors.mint, TsuyuColors.onMint, TsuyuColors.mintContainer, TsuyuColors.onMintContainer,
        TsuyuColors.mintContainerEnd, TsuyuColors.mintSupporting, TsuyuColors.mintTint, TsuyuShapes.cookie6,
    ),
    Lilac(
        TsuyuColors.lilac, TsuyuColors.onLilac, TsuyuColors.lilacContainer, TsuyuColors.onLilacContainer,
        TsuyuColors.lilacContainerEnd, TsuyuColors.onLilacContainer, TsuyuColors.lilacTint, TsuyuShapes.cookie9,
    ),
    Peach(
        TsuyuColors.peach, TsuyuColors.onPeach, TsuyuColors.peachContainer, TsuyuColors.onPeachContainer,
        TsuyuColors.peachContainerEnd, TsuyuColors.peachSupporting, TsuyuColors.peachTint, TsuyuShapes.clover4,
    ),
    Night(
        TsuyuColors.night, TsuyuColors.onNight, TsuyuColors.nightContainer, TsuyuColors.onNightContainer,
        TsuyuColors.nightContainerEnd, TsuyuColors.nightSupporting, TsuyuColors.nightContainer, TsuyuShapes.cookie9,
    ),
    Neutral(
        TsuyuColors.surfaceHighest, TsuyuColors.muted, TsuyuColors.surfaceHigh, TsuyuColors.text,
        TsuyuColors.surface, TsuyuColors.muted, TsuyuColors.surfaceHigh, TsuyuShapes.cookie9,
    ),
    Error(
        TsuyuColors.error, TsuyuColors.onError, TsuyuColors.errorContainer, TsuyuColors.onErrorContainer,
        TsuyuColors.errorContainer, TsuyuColors.onErrorContainer, TsuyuColors.surfaceHigh, TsuyuShapes.cookie12,
    ),
}

private data class LineBrush(val start: Color, val end: Color, val from: Offset, val to: Offset) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val origin = Offset(from.x * size.width, from.y * size.height)
        val line = to - from
        val slope = Offset(line.x / size.width, line.y / size.height) / line.getDistanceSquared()
        return LinearGradientShader(origin, origin + slope / slope.getDistanceSquared(), listOf(start, end))
    }
}

object TsuyuGradients {
    fun tile(tone: Tone): Brush = diagonal(tone.container, tone.containerEnd)
    fun banner(tone: Tone): Brush = LineBrush(tone.container, tone.containerEnd, Offset(0f, 0.2f), Offset(1f, 0.8f))
    fun card(tone: Tone): Brush = diagonal(tone.tint, TsuyuColors.surface)
    fun row(tone: Tone): Brush = LineBrush(tone.tint, TsuyuColors.surface, Offset(0f, 0.5f), Offset(0.8f, 0.5f))
    fun hero(start: Color, end: Color): Brush = LineBrush(start, end, Offset(0f, 0.3f), Offset(1f, 0.7f))
    fun header(tone: Tone): Brush = LineBrush(headerStart(tone), TsuyuColors.background, Offset(0f, 0.5f), Offset(1f, 0.5f))
    fun heroEnd(tone: Tone): Color = when (tone) {
        Tone.Primary -> TsuyuColors.lilacContainer
        Tone.Mint -> TsuyuColors.mintHeroEnd
        else -> tone.containerEnd
    }

    fun panelEnd(tone: Tone): Color = when (tone) {
        Tone.Primary -> TsuyuColors.primaryPanelEnd
        Tone.Sun -> TsuyuColors.sunPanelEnd
        else -> heroEnd(tone)
    }

    fun panel(tone: Tone): Brush = diagonal(tone.container, panelEnd(tone))
    val panel: Brush = panel(Tone.Neutral)

    private fun headerStart(tone: Tone): Color = when (tone) {
        Tone.Sun -> TsuyuColors.sunHeaderStart
        Tone.Peach -> TsuyuColors.peachHeaderStart
        else -> tone.container
    }

    private fun diagonal(start: Color, end: Color): Brush = LineBrush(start, end, Offset.Zero, Offset(1f, 1f))
}

private val AppTones = listOf(Tone.Primary, Tone.Peach, Tone.Sun, Tone.Lilac, Tone.Mint)

fun appTone(packageName: String): Tone = AppTones[packageName.hashCode().mod(AppTones.size)]
