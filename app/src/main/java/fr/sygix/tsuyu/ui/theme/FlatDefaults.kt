/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.Border
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.SelectableSurfaceDefaults

internal object FlatButtonDefaults {
    val scale = ButtonDefaults.scale(focusedScale = 1f, pressedScale = 1f)
    val glow = ButtonDefaults.glow(Glow.None, Glow.None, Glow.None)

    @Composable
    fun border() = ButtonDefaults.border(Border.None, Border.None, Border.None, Border.None, Border.None)

    @Composable
    fun colors(container: Color, content: Color) =
        ButtonDefaults.colors(container, content, container, content, container, content, container, content)
}

internal object FlatSelectableDefaults {
    val scale = SelectableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 1f, focusedSelectedScale = 1f, pressedSelectedScale = 1f)

    @Composable
    fun colors(selected: Boolean, rest: Color, content: Color, chosen: Color, onChosen: Color) = SelectableSurfaceDefaults.colors(
        containerColor = rest, contentColor = content, focusedContainerColor = rest, focusedContentColor = content,
        pressedContainerColor = rest, pressedContentColor = content, selectedContainerColor = chosen, selectedContentColor = onChosen,
        disabledContainerColor = if (selected) chosen else rest, disabledContentColor = if (selected) onChosen else content,
        focusedSelectedContainerColor = chosen, focusedSelectedContentColor = onChosen,
        pressedSelectedContainerColor = chosen, pressedSelectedContentColor = onChosen,
    )
}
