/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.home

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.host.ApplicationDetail
import fr.sygix.tsuyu.host.ApplicationsList
import fr.sygix.tsuyu.host.Destination
import fr.sygix.tsuyu.host.DiscoverList
import fr.sygix.tsuyu.host.HelpOverview
import fr.sygix.tsuyu.host.Section
import fr.sygix.tsuyu.host.SettingsBoot
import fr.sygix.tsuyu.host.SettingsDetails
import fr.sygix.tsuyu.host.SettingsLanguage
import fr.sygix.tsuyu.host.SettingsOverview
import fr.sygix.tsuyu.host.SettingsUpdates
import fr.sygix.tsuyu.host.Setup
import fr.sygix.tsuyu.host.homeBlock
import fr.sygix.tsuyu.ui.StopConfirmation
import fr.sygix.tsuyu.ui.scaffold.Chrome
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.Hints
import fr.sygix.tsuyu.ui.scaffold.ScreenFocus
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.TsuyuScaffold
import fr.sygix.tsuyu.ui.scaffold.focusKey
import fr.sygix.tsuyu.ui.scaffold.rememberScreenFocus
import fr.sygix.tsuyu.ui.theme.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

private val HeroAction.key get() = FocusKey("$HERO${name.lowercase()}")
private val appsKey = FocusKey("home-apps")
private fun appKey(uid: Int) = FocusKey("$APP$uid")
private val HomeTile.key get() = FocusKey("home-tile-${name.lowercase()}")
private fun HomeUi.keyOf(focus: HomeFocus) =
    when (focus) {
        HomeFocus.Hero -> action?.key
        HomeFocus.Apps -> appsKey
        is HomeFocus.App -> appKey(focus.uid)
        HomeFocus.Discover -> Section.DISCOVER.homeBlock
    }

@Composable
internal fun HomeScreen(
    ui: HomeUi,
    frame: ScreenFrame,
    onAction: (HeroAction) -> Unit,
    onOpen: (Destination) -> Unit,
    onAskStop: () -> Unit,
    onKeep: () -> Unit,
    onStop: () -> Unit,
    startRequests: Flow<Unit> = emptyFlow(),
) {
    val focus = rememberScreenFocus(frame, ui.keyOf(ui.focus)) { lost ->
        when {
            lost.id.startsWith(HERO) && HeroAction.CANCEL in ui.actions -> HeroAction.CANCEL.key
            lost == appsKey || lost.id.startsWith(APP) -> ui.keyOf(ui.appsFocus)
            else -> ui.keyOf(ui.focus)
        }
    }
    TsuyuScaffold(frame, focus, title = null, hints = Hints(), chrome = Chrome.None) {
        Column { Hub(ui, focus, onAction, onOpen, onAskStop) }
    }
    HeroFocus(ui.action, frame, focus, startRequests)
    if (ui.confirmingStop) StopConfirmation(onKeep, onStop)
}

@Composable
private fun Hub(ui: HomeUi, focus: ScreenFocus, onAction: (HeroAction) -> Unit, onOpen: (Destination) -> Unit, onAskStop: () -> Unit) {
    Header(ui.notice, focus) { onOpen(HelpOverview) }
    Hero(ui, focus, Modifier.padding(top = HubSizes.underHeader, bottom = HubSizes.underHero)) { action ->
        when (action) {
            HeroAction.CONFIGURE -> onOpen(Setup)
            HeroAction.REPAIR, HeroAction.RENEW -> onOpen(SettingsBoot)
            else -> onAction(action)
        }
    }
    HubRow {
        Row(Modifier.width(HubSizes.apps), verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(stringResource(R.string.home_apps), R.drawable.ic_apps)
            SectionLink(R.string.home_all_apps, Section.APPLICATIONS, focus) { onOpen(ApplicationsList) }
        }
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(stringResource(R.string.home_settings), R.drawable.ic_settings)
            SectionLink(R.string.home_all_settings, Section.SETTINGS, focus) { onOpen(SettingsOverview) }
        }
    }
    val tiles = ui.tiles.keys.toList()
    val open: (HomeTile) -> Unit = { tile ->
        when (tile) {
            HomeTile.BOOT -> onOpen(SettingsBoot)
            HomeTile.UPDATES -> onOpen(SettingsUpdates)
            HomeTile.LANGUAGE -> onOpen(SettingsLanguage)
            HomeTile.PAUSE -> if (ui.canStop) onAskStop() else onOpen(SettingsDetails)
        }
    }
    HubRow(Modifier.height(IntrinsicSize.Max).heightIn(min = HubSizes.block)) {
        Apps(ui.apps, focus, Modifier.width(HubSizes.apps).fillMaxHeight(), { onOpen(ApplicationsList) }) { onOpen(ApplicationDetail(it)) }
        Tiles(tiles.take(2), ui, focus, open)
    }
    HubRow(Modifier.padding(top = HubSizes.underApps).height(IntrinsicSize.Max).heightIn(min = HubSizes.block)) {
        DiscoverBanner(
            stringResource(R.string.home_discover),
            ui.catalogCount?.let { pluralStringResource(R.plurals.home_discover_count, it, it) } ?: stringResource(R.string.home_discover_body),
            { onOpen(DiscoverList) },
            Modifier.width(HubSizes.apps).fillMaxHeight().focusKey(focus, Section.DISCOVER.homeBlock),
        )
        Tiles(tiles.drop(2), ui, focus, open)
    }
}

@Composable
private fun HeroFocus(action: HeroAction?, frame: ScreenFrame, focus: ScreenFocus, startRequests: Flow<Unit>) {
    var shown by remember { mutableStateOf(action) }
    LaunchedEffect(action) {
        if (shown == null && action != null && frame.onTop()) focus.request(action.key)
        shown = action
    }
    val current by rememberUpdatedState(action)
    LaunchedEffect(startRequests) { startRequests.collect { current?.let { focus.request(it.key) } } }
}

@Composable
private fun Header(notice: HomeNotice?, focus: ScreenFocus, onHelp: () -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(TsuyuSpacing.xl), Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(TsuyuSpacing.s), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.app_name), color = TsuyuColors.primary, style = TsuyuType.titleL)
            Text(BRAND_JAPANESE, color = TsuyuColors.muted, style = TsuyuType.bodyM)
        }
        Box(Modifier.weight(1f)) {
            when (notice) {
                HomeNotice.AskedAgain ->
                    NoticePill(stringResource(R.string.home_asked_again), R.drawable.ic_error, Tone.Neutral, accent = TsuyuColors.error)
                is HomeNotice.Lost -> NoticePill(stringResource(notice.text), R.drawable.ic_warning, Tone.Sun)
                is HomeNotice.Updated -> NoticePill(stringResource(R.string.home_updated, notice.version), R.drawable.ic_check_circle, Tone.Primary)
                null -> Unit
            }
        }
        RoundIconButton(R.drawable.ic_help, stringResource(R.string.home_help), onHelp, Modifier.focusKey(focus, Section.HELP.homeBlock))
    }
}

@Composable
private fun mascotMotion(ui: HomeUi): Modifier {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    return rememberMascotMotion(ui.cue, lifecycle == Lifecycle.State.RESUMED, ui.hero.look == HeroLook.PAUSED).modifier
}

@Composable
private fun Hero(ui: HomeUi, focus: ScreenFocus, modifier: Modifier, onAction: (HeroAction) -> Unit) {
    val hero = ui.hero
    val tone = when (hero.look) {
        HeroLook.ACTIVE -> Tone.Primary
        HeroLook.PAUSED -> Tone.Night
        HeroLook.STOPPED, HeroLook.TROUBLE -> Tone.Neutral
    }
    StatusHero(
        stringResource(hero.title), modifier.fillMaxWidth().heightIn(min = HubSizes.hero), stringResource(hero.body), tone, large = true,
        badge = if (hero.look == HeroLook.TROUBLE) ({ IconBadge(R.drawable.ic_error, Tone.Error, size = BadgeSize.Action) }) else null,
        art = { HomeMascot(tone = tone, motion = mascotMotion(ui)) },
        actions = if (ui.actions.isEmpty()) null else ({
            FlowRow(horizontalArrangement = Arrangement.spacedBy(TsuyuSpacing.m), verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.s)) {
                ui.actions.forEach { action ->
                    val main = action == ui.action
                    key(action) {
                        ActionButton(
                            if (action == HeroAction.RETURN) stringResource(action.label, ui.caller.orEmpty()) else stringResource(action.label),
                            { onAction(action) },
                            Modifier.widthIn(min = if (main) HubSizes.mainAction else HubSizes.otherAction)
                                .focusKey(focus, action.key, returns = action != HeroAction.ASK_AGAIN),
                            if (main) ActionVariant.Hero else ActionVariant.Primary, action.icon,
                        )
                    }
                }
            }
        }),
        details = if (hero == HomeHero.STOPPING) ({ WaitingLine(stringResource(R.string.home_please_wait), tone) }) else null,
    )
}

private val HeroAction.icon
    get() = when (this) {
        HeroAction.CONFIGURE -> R.drawable.ic_arrow_forward
        HeroAction.START, HeroAction.RESUME -> R.drawable.ic_play_arrow
        HeroAction.CANCEL -> R.drawable.ic_close
        HeroAction.REPAIR -> R.drawable.ic_build
        HeroAction.RENEW -> R.drawable.ic_key
        HeroAction.RETURN -> R.drawable.ic_arrow_back
        HeroAction.REFRESH, HeroAction.CHECK_STOP, HeroAction.ASK_AGAIN, HeroAction.RETRY, HeroAction.RETRY_STOP -> R.drawable.ic_refresh
    }

@Composable
private fun RowScope.SectionLink(label: Int, section: Section, focus: ScreenFocus, onClick: () -> Unit) {
    Box(Modifier.weight(1f), Alignment.CenterEnd) {
        ActionButton(stringResource(label), onClick, Modifier.focusKey(focus, section.homeBlock), ActionVariant.Text, R.drawable.ic_arrow_forward)
    }
}

@Composable
private fun Apps(apps: HomeApps, focus: ScreenFocus, modifier: Modifier, onAll: () -> Unit, onApp: (Int) -> Unit) {
    when (apps) {
        is HomeApps.Cards -> Row(modifier, Arrangement.spacedBy(TsuyuSpacing.xl)) {
            apps.apps.forEach { app ->
                AppCard(
                    app.names.joinToString(), stringResource(app.access), { onApp(app.uid) }, appTone(app.packageName),
                    Modifier.weight(1f).fillMaxHeight().focusKey(focus, appKey(app.uid)),
                )
            }
            repeat(MAX_CARDS - apps.apps.size) { Spacer(Modifier.weight(1f)) }
        }
        HomeApps.Message.LOADING -> {
            val source = remember { MutableInteractionSource() }
            PlainSurface(onAll, modifier.focusKey(focus, appsKey), true, TsuyuShapes.card, TsuyuGradients.panel, source) {
                AppsMessage(HomeApps.Message.LOADING, Modifier.fillMaxHeight())
            }
        }
        is HomeApps.Message -> AppsMessage(apps, modifier)
    }
}

@Composable
private fun AppsMessage(message: HomeApps.Message, modifier: Modifier) =
    BlockMessage(stringResource(message.title), stringResource(message.body), R.drawable.ic_apps, modifier)

@Composable
private fun RowScope.Tiles(tiles: List<HomeTile>, ui: HomeUi, focus: ScreenFocus, onOpen: (HomeTile) -> Unit) {
    Row(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(TsuyuSpacing.m)) {
        tiles.forEach { tile ->
            val stops = tile == HomeTile.PAUSE && ui.canStop
            HubTile(tile, ui, Modifier.weight(1f).fillMaxHeight().focusKey(focus, tile.key, returns = !stops)) { onOpen(tile) }
        }
    }
}

@Composable
private fun HubTile(tile: HomeTile, ui: HomeUi, modifier: Modifier, onClick: () -> Unit) {
    val status = ui.tiles.getValue(tile)
    Tile(
        stringResource(tile.label),
        ui.language?.nativeName?.takeIf { tile == HomeTile.LANGUAGE } ?: stringResource(status.text),
        onClick,
        when (tile) {
            HomeTile.BOOT -> R.drawable.ic_restart_alt
            HomeTile.UPDATES -> R.drawable.ic_system_update
            HomeTile.LANGUAGE -> R.drawable.ic_translate
            HomeTile.PAUSE -> R.drawable.ic_pause
        },
        when (status.look) {
            TileLook.OFF -> Tone.Neutral
            TileLook.NIGHT -> Tone.Night
            TileLook.ON -> when (tile) {
                HomeTile.BOOT -> Tone.Sun
                HomeTile.UPDATES -> Tone.Primary
                HomeTile.LANGUAGE -> Tone.Mint
                HomeTile.PAUSE -> Tone.Lilac
            }
        },
        modifier, severityOf(status.state),
    )
}

@Composable
private fun HubRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(TsuyuSpacing.xl), Alignment.CenterVertically, content)
}

private const val HERO = "home-hero-"
private const val APP = "home-app-"
private const val MAX_CARDS = 3
private const val BRAND_JAPANESE = "梅雨"
