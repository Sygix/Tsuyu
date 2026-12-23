/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.scaffold.FocusKey
import fr.sygix.tsuyu.ui.scaffold.Hints
import fr.sygix.tsuyu.ui.scaffold.ScreenFocus
import fr.sygix.tsuyu.ui.scaffold.ScreenFrame
import fr.sygix.tsuyu.ui.scaffold.TsuyuScaffold
import fr.sygix.tsuyu.ui.scaffold.focusKey
import fr.sygix.tsuyu.ui.scaffold.rememberScreenFocus
import fr.sygix.tsuyu.ui.theme.ActionButton
import fr.sygix.tsuyu.ui.theme.AppHeader
import fr.sygix.tsuyu.ui.theme.AppState
import fr.sygix.tsuyu.ui.theme.InfoPanel
import fr.sygix.tsuyu.ui.theme.LoadingVisual
import fr.sygix.tsuyu.ui.theme.NoticePanel
import fr.sygix.tsuyu.ui.theme.QrCard
import fr.sygix.tsuyu.ui.theme.ScreenMessage
import fr.sygix.tsuyu.ui.theme.SplitContent
import fr.sygix.tsuyu.ui.theme.TsuyuColors
import fr.sygix.tsuyu.ui.theme.TsuyuShapes
import fr.sygix.tsuyu.ui.theme.TsuyuSpacing
import fr.sygix.tsuyu.ui.theme.TsuyuType
import fr.sygix.tsuyu.ui.theme.appTone
import fr.sygix.tsuyu.ui.theme.severityOf
import fr.sygix.tsuyu.ui.theme.tsuyuFocus
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

internal val DetailAction.key get() = FocusKey("discover-detail-$name")

@Composable
internal fun DiscoverDetailScreen(
    ui: DiscoverDetailUi,
    frame: ScreenFrame,
    model: DiscoverDetailViewModel,
    launch: (CatalogApp) -> Boolean,
    openQr: () -> Unit,
    gone: () -> Unit,
) {
    val focus = rememberScreenFocus(frame, DetailAction.OPEN.key)
    EntryScaffold(ui, frame, focus, null, null, Hints(stringResource(R.string.hint_choose)), gone) { page ->
        val app = page.entry.app
        AppHeader(app.name, stringResource(app.category.label), appTone(app.packageName))
        SplitContent(
            main = {
                Text(app.summary, color = TsuyuColors.text, style = TsuyuType.bodyL)
                key(page.entry.identity) { IdentityPanel(page, focus, model::identityVisible) }
            },
            side = {
                ActionButton(
                    stringResource(R.string.discovery_open), { model.open(launch)?.let { focus.request(it.key) } },
                    Modifier.fillMaxWidth().focusKey(focus, DetailAction.OPEN.key), icon = R.drawable.ic_open_in_new,
                )
                ActionButton(
                    stringResource(R.string.discovery_qr), openQr,
                    Modifier.fillMaxWidth().focusKey(focus, DetailAction.QR.key), icon = R.drawable.ic_qr_code_2,
                )
                if (page.openFailed) NoticePanel(stringResource(R.string.discovery_open_error), severityOf(AppState.ActionFailed))
            },
        )
    }
}

@Composable
private fun IdentityPanel(page: DiscoverDetailUi.Page, focus: ScreenFocus, visible: (Identity, Int, IntRange) -> Unit) {
    val entry = page.entry
    val official = entry.repository == CatalogRepository.official
    val source = remember { MutableInteractionSource() }
    InfoPanel(
        Modifier.focusKey(focus, DetailAction.IDENTITY.key, page.identityReachable)
            .focusProperties { focus.requesters[DetailAction.OPEN.key]?.let { right = it } }.tsuyuFocus(source, TsuyuShapes.banner)
            .focusable(page.identityReachable, source).testTag("discover-identity")
            .onGloballyPositioned { it.shownRows()?.let { rows -> visible(entry.identity, it.size.height, rows) } },
        tone = null,
    ) {
        Fact(
            stringResource(R.string.discovery_source),
            if (official) stringResource(R.string.discovery_official) else stringResource(R.string.discovery_community, entry.repository.id),
        )
        Fact(stringResource(R.string.discovery_site_label), entry.app.domain)
        if (!official) Text(stringResource(R.string.discovery_community_note), color = TsuyuColors.sun, style = TsuyuType.labelM)
    }
}

private fun LayoutCoordinates.shownRows(): IntRange? {
    val shown = boundsInWindow()
    val top = positionInWindow().y
    if (shown.width.roundToInt() < size.width) return null
    return (shown.top - top).roundToInt() until (shown.bottom - top).roundToInt()
}

@Composable
internal fun Fact(label: String, value: String, color: Color = TsuyuColors.text) = Column(verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.xs)) {
    Text(label, color = TsuyuColors.muted, style = TsuyuType.labelM)
    Text(value, color = color, style = TsuyuType.bodyL)
}

@Composable
internal fun DiscoverQrScreen(ui: DiscoverDetailUi, frame: ScreenFrame, dispatcher: CoroutineDispatcher = Dispatchers.Default, gone: () -> Unit) {
    val qr = FocusKey("discover-qr")
    val focus = rememberScreenFocus(frame, qr)
    EntryScaffold(
        ui, frame, focus, (ui as? DiscoverDetailUi.Page)?.entry?.app?.name, stringResource(R.string.discovery_qr),
        Hints(), gone,
    ) { page ->
        val site = stringResource(R.string.discovery_site, page.entry.app.domain)
        var failed by remember { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(TsuyuSpacing.xxl), verticalAlignment = Alignment.CenterVertically) {
            QrCard(page.entry.app.page.toASCIIString(), site, Modifier.focusKey(focus, qr), dispatcher) { failed = true }
            Column(Modifier.weight(1f), Arrangement.spacedBy(TsuyuSpacing.l)) {
                if (failed) NoticePanel(stringResource(R.string.discovery_qr_error), severityOf(AppState.ActionFailed))
                else Text(stringResource(R.string.discovery_qr_body), color = TsuyuColors.text, style = TsuyuType.titleM)
                Text(site, color = TsuyuColors.muted, style = TsuyuType.bodyL)
            }
        }
    }
}

@Composable
private fun EntryScaffold(
    ui: DiscoverDetailUi,
    frame: ScreenFrame,
    focus: ScreenFocus,
    title: String?,
    subtitle: String?,
    hints: Hints,
    gone: () -> Unit,
    content: @Composable (DiscoverDetailUi.Page) -> Unit,
) {
    if (ui == DiscoverDetailUi.Gone && frame.onTop()) LaunchedEffect(Unit) { gone() }
    TsuyuScaffold(frame, focus, title, hints, subtitle = subtitle) {
        when (ui) {
            is DiscoverDetailUi.Page -> content(ui)
            DiscoverDetailUi.Loading -> ScreenMessage(stringResource(R.string.discovery_loading), visual = { LoadingVisual() })
            DiscoverDetailUi.Gone -> Unit
        }
    }
}
