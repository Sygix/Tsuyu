/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.scaffold

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.Text
import androidx.tv.material3.rememberDrawerState
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.Section
import fr.sygix.tsuyu.ui.theme.HintBar
import fr.sygix.tsuyu.ui.theme.Rail
import fr.sygix.tsuyu.ui.theme.RailEntry
import fr.sygix.tsuyu.ui.theme.TsuyuColors
import fr.sygix.tsuyu.ui.theme.TsuyuSpacing
import fr.sygix.tsuyu.ui.theme.TsuyuTheme
import fr.sygix.tsuyu.ui.theme.TsuyuType
import kotlinx.coroutines.launch

enum class Chrome { None, Full, Dimmed }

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
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val railOpen = chrome == Chrome.Full && drawer.currentValue == DrawerValue.Open
    val scroll = rememberScrollState()
    val screen = remember { FocusRequester() }
    val opener = remember { frame.opener }
    val onTop = frame.onTop()
    val open = rememberUpdatedState(railOpen)

    LaunchedEffect(focus, onTop, chrome) {
        var waiting = true
        if (onTop) snapshotFlow { focus.target to focus.requested }.collect { (target, requested) ->
            when {
                target == null -> {
                    waiting = true
                    if (chrome == Chrome.Full) {
                        drawer.setValue(DrawerValue.Open)
                        screen.requestFocus()
                    }
                }
                waiting || !open.value || requested != null -> {
                    waiting = false
                    focus.enter(target)
                }
            }
        }
    }
    BackHandler(railOpen && onTop && focus.target != null) { focus.target?.let(focus::enter) }

    TsuyuTheme {
        Box(modifier.fillMaxSize().background(TsuyuColors.background).focusRequester(screen).onKeyEvent {
            val leaving = railOpen && it.type == KeyEventType.KeyDown && it.key == Key.DirectionRight
            if (leaving) focus.target?.let(focus::enter)
            leaving
        }) {
            if (chrome == Chrome.None) {
                ScrollingContent(focus, scroll, chrome, title, subtitle, content)
            } else {
                Rail(
                    entries = railEntries(),
                    selected = frame.section,
                    onSelect = { section ->
                        focus.forget()
                        frame.onSection(section)
                        if (frame.onTop()) focus.target?.let(focus::enter)
                    },
                    state = drawer,
                    enabled = chrome == Chrome.Full,
                ) { ScrollingContent(focus, scroll, chrome, title, subtitle, content) }
                HintBar(
                    when {
                        railOpen -> railHints(if (focus.target == null) backLabel(opener) else stringResource(R.string.hint_close_menu))
                        else -> contentHints(hints, chrome, focus.requesters.size > 1 || scroll.maxValue > 0, hints.back ?: backLabel(opener))
                    },
                    Modifier.align(Alignment.BottomStart).padding(
                        start = if (railOpen) TsuyuSpacing.railEnd else TsuyuSpacing.contentStart,
                        bottom = TsuyuSpacing.safeVertical,
                    ),
                )
            }
        }
    }
}

@Composable
private fun ScrollingContent(
    focus: ScreenFocus,
    scroll: ScrollState,
    chrome: Chrome,
    title: String?,
    subtitle: String?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val manager = LocalFocusManager.current
    val chromed = chrome != Chrome.None

    fun move(direction: FocusDirection): Boolean {
        val down = direction == FocusDirection.Down
        val hidden = focus.hidden(down)
        if (hidden <= 0f && manager.moveFocus(direction)) return true
        if (if (down) !scroll.canScrollForward else !scroll.canScrollBackward) return false
        val step = scroll.viewportSize / 2f
        val distance = if (hidden > 0f) minOf(hidden, step) else step
        scope.launch { scroll.animateScrollBy(if (down) distance else -distance) }
        return true
    }

    Column(
        Modifier.fillMaxSize().then(if (chromed) Modifier.padding(bottom = TsuyuSpacing.hintArea) else Modifier)
            .onGloballyPositioned { focus.viewport = it }
            .onKeyEvent {
                when {
                    it.type != KeyEventType.KeyDown -> false
                    it.key == Key.DirectionDown -> move(FocusDirection.Down)
                    it.key == Key.DirectionUp -> move(FocusDirection.Up)
                    else -> false
                }
            }
            .focusProperties {
                onEnter = {
                    if (requestedFocusDirection == FocusDirection.Up || requestedFocusDirection == FocusDirection.Down) cancelFocusChange()
                }
                onExit = {
                    when (requestedFocusDirection) {
                        FocusDirection.Up, FocusDirection.Down, FocusDirection.Right -> cancelFocusChange()
                        FocusDirection.Left -> if (chrome != Chrome.Full) cancelFocusChange()
                    }
                }
            }
            .focusGroup()
            .testTag("screen-content")
            .verticalScroll(scroll)
            .padding(
                start = if (chromed) TsuyuSpacing.contentStart else TsuyuSpacing.safeHorizontal,
                end = TsuyuSpacing.safeHorizontal,
                top = TsuyuSpacing.safeVertical,
                bottom = if (chromed) TsuyuSpacing.l else TsuyuSpacing.safeVertical,
            ),
        verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.l),
    ) {
        if (title != null) {
            Column(verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.xs)) {
                Text(title, Modifier.testTag("screen-title"), color = TsuyuColors.text, style = TsuyuType.headline)
                if (subtitle != null) Text(subtitle, color = TsuyuColors.muted, style = TsuyuType.labelL)
            }
        }
        content()
    }
}

@Composable
private fun railEntries() = listOf(
    RailEntry(Section.HOME, stringResource(R.string.rail_home), R.drawable.ic_home),
    RailEntry(Section.APPLICATIONS, stringResource(R.string.rail_applications), R.drawable.ic_apps),
    RailEntry(Section.DISCOVER, stringResource(R.string.rail_discover), R.drawable.ic_explore),
    RailEntry(Section.SETTINGS, stringResource(R.string.rail_settings), R.drawable.ic_settings),
    RailEntry(Section.HELP, stringResource(R.string.rail_help), R.drawable.ic_help),
)
