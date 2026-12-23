/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ui.scaffold

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val FRAMES_BEFORE_RAIL = 3
private val confirmKeys = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter)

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

class ScreenRows(internal val state: LazyListState, internal val items: LazyListScope.() -> Unit)

@Composable
fun TsuyuScaffold(
    frame: ScreenFrame,
    focus: ScreenFocus,
    title: String?,
    hints: Hints,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    chrome: Chrome = Chrome.Full,
    compact: Boolean = false,
    rows: ScreenRows? = null,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val railOpen by remember(chrome) { derivedStateOf { chrome == Chrome.Full && drawer.currentValue == DrawerValue.Open } }
    val scroll = rememberScrollState()
    val screen = remember { FocusRequester() }
    val opener = remember { frame.opener }
    val onTop = frame.onTop()
    var railEntry by remember { mutableStateOf<Section?>(null) }
    val empty by remember(focus) { derivedStateOf { focus.target == null } }
    val canBrowse by remember(focus) { derivedStateOf { focus.requesters.size > 1 || scroll.maxValue > 0 } }
    val contentBack = remember { ContentBack() }

    BackHandler(onTop && (railOpen && !empty || contentBack.handled || onBack != null)) {
        when {
            !frame.onTop() -> frame.onBack()
            railOpen && !empty -> focus.enter()
            contentBack.handled -> contentBack.press()
            else -> onBack?.invoke()
        }
    }

    TsuyuTheme {
        Box(modifier.fillMaxSize().background(TsuyuColors.background).focusRequester(screen).onPreviewKeyEvent {
            if (railEntry == null && it.type == KeyEventType.KeyDown && it.key in confirmKeys) focus.chosen()
            false
        }.onKeyEvent {
            val leaving = railOpen && it.type == KeyEventType.KeyDown && it.key == Key.DirectionRight
            if (leaving) focus.enter()
            leaving
        }) {
            val scrolling = @Composable {
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides contentBack) {
                    ScrollingContent(focus, scroll, rows, chrome, title, subtitle, compact, content)
                }
            }
            if (chrome == Chrome.None) {
                scrolling()
            } else {
                Rail(
                    entries = unchanged(railEntries()),
                    selected = frame.section,
                    onSelect = { section ->
                        frame.onSection(section)
                        if (section == frame.section && frame.onTop()) {
                            focus.forget()
                            focus.enter()
                        }
                    },
                    state = drawer,
                    enabled = chrome == Chrome.Full,
                    onFocused = { railEntry = it },
                    content = scrolling,
                )
                HintBar(
                    unchanged(
                        when {
                            railOpen -> railHints(if (empty) backLabel(opener) else stringResource(R.string.hint_close_menu))
                            else -> contentHints(hints, chrome, canBrowse, hints.back ?: backLabel(opener))
                        },
                    ),
                    Modifier.align(Alignment.BottomStart).padding(
                        start = if (railOpen) TsuyuSpacing.railEnd else TsuyuSpacing.contentStart,
                        bottom = TsuyuSpacing.safeVertical,
                    ),
                )
            }
        }
    }
    LaunchedEffect(focus, onTop, chrome) {
        var waiting = true
        if (onTop) snapshotFlow { Triple(focus.target, focus.requested, focus.target?.let(focus.requesters::get)) }.collectLatest { (target, requested) ->
            when {
                target == null -> {
                    waiting = true
                    focus.emptied()
                    repeat(FRAMES_BEFORE_RAIL) { withFrameNanos { } }
                    if (chrome == Chrome.Full && railEntry == null) {
                        drawer.setValue(DrawerValue.Open)
                        screen.requestFocus()
                    }
                }
                chrome == Chrome.Full && railEntry != null && railEntry != frame.section -> waiting = false
                waiting || railEntry == null || requested != null -> {
                    waiting = false
                    focus.enter()
                }
            }
        }
    }
}

@Composable
private fun <T> unchanged(value: T) = remember(value) { value }

@Composable
private fun ScrollingContent(
    focus: ScreenFocus,
    scroll: ScrollState,
    rows: ScreenRows?,
    chrome: Chrome,
    title: String?,
    subtitle: String?,
    compact: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val manager = LocalFocusManager.current
    val chromed = chrome != Chrome.None
    val scrollable: ScrollableState = rows?.state ?: scroll
    val revealing = rememberRevealingScroll(scrollable)
    var topFocused by remember { mutableStateOf(false) }

    fun showTitle() {
        val room = focus.roomBelowFirst() - revealing.outline
        if (topFocused && room > 0f) scope.launch { scrollable.animateScrollBy(-room) }
    }

    fun move(direction: FocusDirection): Boolean {
        val down = direction == FocusDirection.Down
        val hidden = focus.hidden(down)
        if (hidden <= 0f && manager.moveFocus(direction)) {
            if (!down) showTitle()
            return true
        }
        if (if (down) !scrollable.canScrollForward else !scrollable.canScrollBackward) return false
        val step = (rows?.state?.layoutInfo?.viewportSize?.height ?: scroll.viewportSize) / 2f
        val distance = if (hidden > 0f) minOf(hidden, step) else step
        scope.launch { scrollable.animateScrollBy(if (down) distance else -distance) }
        return true
    }

    val area = Modifier.fillMaxSize().then(if (chromed) Modifier.padding(bottom = TsuyuSpacing.hintArea) else Modifier)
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
    val padding = PaddingValues(
        start = if (chromed) TsuyuSpacing.contentStart else TsuyuSpacing.safeHorizontal,
        end = TsuyuSpacing.safeHorizontal,
        top = TsuyuSpacing.safeVertical,
        bottom = if (chromed) TsuyuSpacing.l else TsuyuSpacing.safeVertical,
    )
    val top: @Composable ColumnScope.() -> Unit = {
        if (title != null) {
            Column(
                Modifier.heightIn(min = if (compact) TsuyuSpacing.headerCompact else TsuyuSpacing.header).padding(top = TsuyuSpacing.titleTop),
                Arrangement.spacedBy(TsuyuSpacing.titleGap),
            ) {
                Text(title, Modifier.testTag("screen-title"), color = TsuyuColors.text, style = TsuyuType.headline)
                if (subtitle != null) Text(subtitle, color = TsuyuColors.muted, style = TsuyuType.labelL)
            }
        }
        content()
    }
    val topFocus = Modifier.onFocusChanged { topFocused = it.hasFocus }
    CompositionLocalProvider(LocalBringIntoViewSpec provides revealing) {
        if (rows == null) {
            Column(topFocus.then(area).verticalScroll(scroll).padding(padding), Arrangement.spacedBy(TsuyuSpacing.l), content = top)
        } else {
            LazyColumn(area, rows.state, padding, verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.m)) {
                item("screen-top") {
                    Column(topFocus.padding(bottom = TsuyuSpacing.xs), Arrangement.spacedBy(TsuyuSpacing.l), content = top)
                }
                rows.items(this)
            }
        }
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
