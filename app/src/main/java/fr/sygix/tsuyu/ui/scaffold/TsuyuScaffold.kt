/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.scaffold

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.tv.material3.Text
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.Section
import fr.sygix.tsuyu.ui.theme.TsuyuColors
import fr.sygix.tsuyu.ui.theme.TsuyuSpacing
import fr.sygix.tsuyu.ui.theme.TsuyuTheme
import fr.sygix.tsuyu.ui.theme.TsuyuType

enum class Chrome { None, Full, Dimmed }

data class Hints(val center: String? = null, val back: String? = null, val browse: Boolean = true)

@Stable
class ScreenFrame(
    val section: Section,
    val opener: Destination? = null,
    internal val restored: FocusKey? = null,
    internal val onTop: () -> Boolean = { true },
    internal val onFocused: (FocusKey) -> Unit = {},
    val onSection: (Section) -> Unit = {},
    val onBack: () -> Unit = {},
)

@Composable
fun TsuyuScaffold(
    frame: ScreenFrame,
    focus: ScreenFocus,
    title: String?,
    hints: Hints,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    chrome: Chrome = Chrome.Full,
    content: @Composable ColumnScope.() -> Unit,
) {
    TsuyuTheme {
        Column(
            modifier.fillMaxSize().background(TsuyuColors.background)
                .padding(horizontal = TsuyuSpacing.horizontal, vertical = TsuyuSpacing.vertical)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.gap),
        ) {
            if (title != null) Text(title, color = TsuyuColors.text, fontSize = TsuyuType.title)
            if (subtitle != null) Text(subtitle, color = TsuyuColors.secondary, fontSize = TsuyuType.supporting)
            content()
        }
        val target = focus.target
        val onTop = frame.onTop()
        LaunchedEffect(target, focus.requested, onTop) { if (onTop) focus.requesters[target]?.requestFocus(FocusDirection.Enter) }
    }
}
