/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.discovery

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import androidx.tv.material3.Text
import fr.sygix.tsuyu.R
import fr.sygix.tsuyu.ui.theme.*
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun DiscoveryScreen(ui: DiscoveryUi, actions: DiscoveryActions, openPage: (CatalogApp) -> Unit, back: () -> Unit) {
    TsuyuTheme {
        Box(
            Modifier.fillMaxSize().background(TsuyuColors.background)
                .padding(horizontal = 40.dp, vertical = TsuyuSpacing.vertical).testTag("screen-discovery"),
        ) {
            key(ui.page) {
                when (val page = ui.page) {
                    DiscoveryPage.List -> CatalogList(ui, actions)
                    DiscoveryPage.Sources -> SourceList(ui, actions)
                    DiscoveryPage.Add -> AddSource(ui, actions, back)
                    is DiscoveryPage.Source -> SourceDetails(ui, page.repository, actions, back)
                    is DiscoveryPage.Details -> EntryDetails(ui, page.entry, actions, openPage)
                    is DiscoveryPage.Qr -> QrPage(ui, page.entry, back)
                }
            }
        }
    }
}

@Composable
private fun CatalogList(ui: DiscoveryUi, actions: DiscoveryActions) {
    val list = rememberLazyListState()
    val restore = remember { FocusRequester() }
    val official = ui.sources.first()
    val manage = "discovery-manage"
    val groups = remember(ui.sources) { ui.sources.map { it to it.entries } }
    val last = groups.asReversed().firstNotNullOfOrNull { (_, entries) -> entries.lastOrNull()?.id } ?: manage
    val focusModifier: (String) -> Modifier = { id ->
        Modifier.testTag(id).then(if (id == ui.focus) Modifier.focusRequester(restore) else Modifier)
            .onFocusChanged { if (it.isFocused && !ui.reading) actions.listFocused(id) }
            .columnFocus(first = id == official.refreshId, last = id == last)
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.gap)) {
        Box(Modifier.padding(horizontal = 8.dp)) { DiscoveryHeading(stringResource(R.string.discovery_title)) }
        LazyColumn(
            state = list,
            verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.actionGap),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 8.dp),
        ) {
            item(official.refreshId) {
                TvAction(stringResource(R.string.discovery_refresh), { actions.refresh(official.repository) },
                    focusModifier(official.refreshId).widthIn(max = 360.dp).fillMaxWidth())
            }
            item(manage) {
                TvAction(stringResource(R.string.discovery_sources), actions::openSources,
                    focusModifier(manage).widthIn(max = 360.dp).fillMaxWidth())
            }
            if (ui.storageUnavailable) {
                item("storage-error") { ProblemMessage(CatalogProblem.STORAGE) }
            }
            groups.forEach { (source, entries) ->
                item("status-${source.repository.id}") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        DiscoveryText(sourceLabel(source.repository), strong = true)
                        SourceStatus(source, ui.reading)
                    }
                }
                items(entries, key = { it.id }) { entry ->
                    EntryRow(entry, focusModifier(entry.id).fillMaxWidth()) { actions.openDetails(entry) }
                }
            }
        }
    }
    val activeFocus = ui.focus
    LaunchedEffect(ui.focusRevision, ui.reading) {
        if (ui.reading) return@LaunchedEffect
        val keys = listOf(official.refreshId, manage) +
            (if (ui.storageUnavailable) listOf("storage-error") else emptyList()) +
            groups.flatMap { (source, entries) -> listOf("status-${source.repository.id}") + entries.map { it.id } }
        val index = keys.indexOf(activeFocus)
        if (index >= 0) {
            if (list.layoutInfo.visibleItemsInfo.none { it.key == activeFocus }) list.scrollToItem(index)
            restore.requestFocus(FocusDirection.Enter)
        }
    }
}

@Composable
private fun EntryRow(entry: CatalogEntry, modifier: Modifier, open: () -> Unit) {
    TvAction(open, modifier) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(TsuyuSpacing.gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(3f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        entry.app.name, modifier = Modifier.weight(1f, fill = false),
                        fontSize = TsuyuType.action, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text("· ${categoryLabel(entry.app.category)}", fontSize = TsuyuType.supporting)
                }
                Text(entry.app.summary, fontSize = TsuyuType.supporting, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Column(Modifier.weight(2f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(sourceLabel(entry.repository), fontSize = TsuyuType.supporting, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(entry.app.domain, fontSize = TsuyuType.supporting, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SourceList(ui: DiscoveryUi, actions: DiscoveryActions) {
    val added = ui.sources.filterNot(CatalogSource::official)
    val add = "discovery-add"
    val controls = listOf(add) + added.map { it.sourceId }
    val focus = remember(controls) { controls.associateWith { FocusRequester() } }
    DiscoveryColumn {
        DiscoveryHeading(stringResource(R.string.discovery_sources))
        DiscoveryText(stringResource(R.string.discovery_sources_body))
        TvAction(
            stringResource(R.string.discovery_add), actions::openAdd,
            Modifier.widthIn(max = 360.dp).fillMaxWidth().actionFocus(add, focus),
        )
        SupportingPanel {
            DiscoveryText(sourceLabel(CatalogRepository.official), strong = true)
            SourceStatus(ui.sources.first(), ui.reading)
        }
        added.forEach { source ->
            key(source.repository) {
                TvAction({ actions.openSource(source.repository) },
                    Modifier.fillMaxWidth().actionFocus(source.sourceId, focus)) {
                    Text(sourceLabel(source.repository), fontSize = TsuyuType.action, modifier = Modifier.weight(1f))
                }
            }
        }
    }
    LaunchedEffect(ui.focusRevision, controls) { (focus[ui.focus] ?: focus.getValue(add)).requestFocus(FocusDirection.Enter) }
}

@Composable
private fun SourceDetails(ui: DiscoveryUi, repository: CatalogRepository, actions: DiscoveryActions, back: () -> Unit) {
    val source = ui.sources.firstOrNull { it.repository == repository } ?: return
    DiscoveryColumn {
        DiscoveryHeading(sourceLabel(repository))
        Row(horizontalArrangement = Arrangement.spacedBy(TsuyuSpacing.gutter), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1.2f), verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.gap)) {
                SourceStatus(source, ui.reading)
                if (!source.official) DiscoveryText(stringResource(R.string.discovery_community_note))
            }
            ActionColumn(ui, Modifier.weight(1f), buildList {
                add(DiscoveryAction(source.refreshId, R.string.refresh) { actions.refresh(repository) })
                if (!source.official) add(DiscoveryAction("discovery-remove", R.string.discovery_remove) { actions.remove(repository) })
                add(DiscoveryAction("discovery-source-back", R.string.discovery_back, back))
            })
        }
    }
}

@Composable
private fun AddSource(ui: DiscoveryUi, actions: DiscoveryActions, back: () -> Unit) {
    val input = "discovery-input"
    val confirm = "discovery-confirm"
    val cancel = "discovery-cancel"
    val focus = remember { listOf(input, confirm, cancel).associateWith { FocusRequester() } }
    var editingFocused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val shape = RoundedCornerShape(TsuyuSpacing.panelRadius)
    DiscoveryColumn {
        DiscoveryHeading(stringResource(R.string.discovery_add))
        DiscoveryText(stringResource(R.string.discovery_add_body))
        BasicTextField(
            value = ui.input,
            onValueChange = actions::setInput,
            modifier = Modifier.fillMaxWidth().actionFocus(input, focus)
                .onFocusChanged { editingFocused = it.isFocused }
                .onPreviewKeyEvent { event ->
                    when (event.key) {
                        Key.DirectionCenter -> {
                            if (event.type == KeyEventType.KeyUp && !ui.adding) keyboard?.show()
                            true
                        }
                        Key.DirectionDown -> {
                            if (event.type == KeyEventType.KeyDown) {
                                keyboard?.hide()
                                focus.getValue(confirm).requestFocus(FocusDirection.Enter)
                            }
                            true
                        }
                        else -> false
                    }
                }
                .background(TsuyuColors.surface, shape)
                .border(2.dp, if (editingFocused) TsuyuColors.primary else TsuyuColors.outline, shape)
                .padding(16.dp),
            readOnly = ui.adding,
            singleLine = true,
            textStyle = TextStyle(color = TsuyuColors.text, fontSize = TsuyuType.action),
            cursorBrush = SolidColor(TsuyuColors.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { keyboard?.hide(); focus.getValue(confirm).requestFocus(FocusDirection.Enter) }),
            decorationBox = { field ->
                Box {
                    if (ui.input.isEmpty()) DiscoveryText(stringResource(R.string.discovery_repo_hint))
                    field()
                }
            },
        )
        if (ui.adding) LoadingList()
        if (ui.storageUnavailable) ProblemMessage(CatalogProblem.STORAGE)
        ui.problem?.let { ProblemMessage(it) }
        ui.issue?.let { IssueMessage(it) }
        TvAction(stringResource(R.string.discovery_confirm), {
            keyboard?.hide()
            actions.confirm()
        }, Modifier.widthIn(max = 360.dp).fillMaxWidth().actionFocus(confirm, focus))
        TvAction(stringResource(R.string.cancel), { keyboard?.hide(); back() },
            Modifier.widthIn(max = 360.dp).fillMaxWidth().actionFocus(cancel, focus))
    }
    LaunchedEffect(ui.focusRevision) { focus[ui.focus]?.requestFocus(FocusDirection.Enter) }
}

@Composable
private fun EntryDetails(
    ui: DiscoveryUi, entry: CatalogEntry, actions: DiscoveryActions, openPage: (CatalogApp) -> Unit,
) {
    val identity = "discovery-identity"
    val open = "discovery-open"
    val qr = "discovery-show-qr"
    val description = "discovery-description"
    val focus = remember { listOf(identity, open, qr, description).associateWith { FocusRequester() } }
    DisposableEffect(Unit) { onDispose(actions::identityDisposed) }
    DiscoveryColumn {
        DiscoveryHeading(entry.app.name)
        ReadablePanel(Modifier.actionFocus(identity, focus).onGloballyPositioned { coordinates ->
            if (!ui.identitySeen && coordinates.boundsInWindow().height + 1 >= coordinates.size.height) {
                actions.identityVisible(entry)
            }
        }) {
            DiscoveryText(sourceLabel(entry.repository), strong = true)
            Text(
                stringResource(R.string.discovery_domain, entry.app.domain),
                fontSize = TsuyuType.body, color = TsuyuColors.text,
                modifier = Modifier.testTag("discovery-domain"),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(TsuyuSpacing.gutter), modifier = Modifier.fillMaxWidth()) {
            ReadablePanel(Modifier.weight(1.2f).focusProperties {
                up = focus.getValue(identity)
                right = focus.getValue(open)
            }.actionFocus(description, focus)) {
                Text(
                    categoryLabel(entry.app.category), fontSize = TsuyuType.supporting,
                    color = TsuyuColors.secondary, modifier = Modifier.testTag("discovery-category"),
                )
                DiscoveryText(entry.app.summary)
                if (entry.repository != CatalogRepository.official) DiscoveryText(stringResource(R.string.discovery_community_note))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.actionGap)) {
                TvAction(stringResource(R.string.discovery_open), {
                    if (ui.identitySeen) openPage(entry.app) else focus.getValue(identity).requestFocus(FocusDirection.Enter)
                }, Modifier.fillMaxWidth().focusProperties { left = focus.getValue(description) }.actionFocus(open, focus))
                TvAction(stringResource(R.string.discovery_qr), { actions.openQr(entry) },
                    Modifier.fillMaxWidth().focusProperties {
                        down = FocusRequester.Cancel
                        left = focus.getValue(description)
                    }.actionFocus(qr, focus))
                ui.issue?.let { IssueMessage(it) }
            }
        }
    }
    LaunchedEffect(ui.focusRevision) { focus[ui.focus]?.requestFocus(FocusDirection.Enter) }
}

@Composable
private fun ReadablePanel(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    var focused by remember { mutableStateOf(false) }
    SupportingPanel(
        modifier.onFocusChanged { focused = it.isFocused }
            .border(2.dp, if (focused) TsuyuColors.primary else androidx.compose.ui.graphics.Color.Transparent,
                RoundedCornerShape(TsuyuSpacing.panelRadius))
            .focusable(),
        content,
    )
}

@Composable
private fun QrPage(ui: DiscoveryUi, entry: CatalogEntry, back: () -> Unit) {
    DiscoveryColumn {
        DiscoveryHeading(entry.app.name)
        Row(horizontalArrangement = Arrangement.spacedBy(TsuyuSpacing.gutter), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.gap)) {
                DiscoveryText(stringResource(R.string.discovery_qr_body))
                DiscoveryText(stringResource(R.string.discovery_domain, entry.app.domain), strong = true)
                ui.issue?.let { IssueMessage(it) }
                ActionColumn(ui, Modifier.widthIn(max = 360.dp), listOf(
                    DiscoveryAction("discovery-qr-back", R.string.discovery_back, back),
                ))
            }
            val bitmap = ui.qr
            if (bitmap == null) {
                if (ui.issue == null) LoadingList()
            } else {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Image(
                        remember(bitmap) { bitmap.asImageBitmap() },
                        stringResource(R.string.discovery_domain, entry.app.domain),
                        Modifier.size(240.dp).testTag("discovery-qr-image"),
                    )
                }
            }
        }
    }
}

private data class DiscoveryAction(val id: String, val label: Int, val run: () -> Unit)

@Composable
private fun ActionColumn(ui: DiscoveryUi, modifier: Modifier, actions: List<DiscoveryAction>) {
    val ids = actions.map { it.id }
    val focus = remember(ids) { ids.associateWith { FocusRequester() } }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.actionGap)) {
        actions.forEach { action ->
            key(action.id) {
                TvAction(stringResource(action.label), action.run, Modifier.fillMaxWidth().actionFocus(action.id, focus))
            }
        }
    }
    LaunchedEffect(ui.focusRevision) { focus[ui.focus]?.requestFocus(FocusDirection.Enter) }
}

private fun Modifier.actionFocus(id: String, requesters: Map<String, FocusRequester>): Modifier {
    val order = requesters.keys.toList()
    val index = order.indexOf(id)
    return testTag(id).focusRequester(requesters.getValue(id)).focusProperties {
        up = order.getOrNull(index - 1)?.let(requesters::getValue) ?: FocusRequester.Cancel
        down = order.getOrNull(index + 1)?.let(requesters::getValue) ?: FocusRequester.Cancel
        left = FocusRequester.Cancel
        right = FocusRequester.Cancel
    }
}

private fun Modifier.columnFocus(first: Boolean, last: Boolean) = focusProperties {
    if (first) up = FocusRequester.Cancel
    if (last) down = FocusRequester.Cancel
    left = FocusRequester.Cancel
    right = FocusRequester.Cancel
}

@Composable
private fun DiscoveryColumn(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.gap),
    content = content,
)

@Composable
private fun DiscoveryHeading(title: String) {
    Column(verticalArrangement = Arrangement.spacedBy(TsuyuSpacing.gap)) {
        BrandHeader(home = false)
        Text(title, fontSize = TsuyuType.title, lineHeight = TsuyuType.titleLine, color = TsuyuColors.text)
    }
}

@Composable
private fun DiscoveryText(text: String, strong: Boolean = false) =
    Text(text, fontSize = TsuyuType.body, color = if (strong) TsuyuColors.text else TsuyuColors.secondary)

@Composable
private fun categoryLabel(category: CatalogCategory) = stringResource(when (category) {
    CatalogCategory.TOOLS -> R.string.discovery_category_tools
    CatalogCategory.PERSONALIZATION -> R.string.discovery_category_personalization
})

@Composable
private fun sourceLabel(repository: CatalogRepository) = stringResource(
    if (repository == CatalogRepository.official) R.string.discovery_official else R.string.discovery_community,
    repository.id,
)

@Composable
private fun SourceStatus(source: CatalogSource, reading: Boolean) {
    if (source.loading || reading) LoadingList()
    source.snapshot?.let {
        val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.ROOT
        val date = remember(locale, it.updatedAt) {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(it.updatedAt))
        }
        Text(stringResource(R.string.discovery_last_refresh, date), fontSize = TsuyuType.supporting, color = TsuyuColors.secondary)
        if (it.apps.isEmpty()) DiscoveryText(stringResource(R.string.discovery_empty))
        if (source.problem != null) DiscoveryText(stringResource(R.string.discovery_unavailable))
        else DiscoveryText(stringResource(R.string.discovery_cached))
    }
    source.problem?.let { ProblemMessage(it) }
}

@Composable
private fun LoadingList() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        DiscoveryText(stringResource(R.string.discovery_loading))
        OperationProgress(Modifier.widthIn(max = 360.dp))
    }
}

@Composable
private fun ProblemMessage(problem: CatalogProblem) {
    val label = when (problem) {
        CatalogProblem.NETWORK -> R.string.discovery_network
        CatalogProblem.TIMEOUT -> R.string.discovery_timeout
        CatalogProblem.RATE_LIMIT -> R.string.discovery_rate_limit
        CatalogProblem.NOT_PUBLIC -> R.string.discovery_not_public
        CatalogProblem.RESPONSE -> R.string.discovery_response
        CatalogProblem.FEED -> R.string.discovery_feed
        CatalogProblem.STORAGE -> R.string.discovery_storage
    }
    StatusSurface(stringResource(label), StatusKind.ATTENTION, Modifier.testTag("discovery-problem"))
}

@Composable
private fun IssueMessage(issue: DiscoveryIssue) {
    val label = when (issue) {
        DiscoveryIssue.INVALID -> R.string.discovery_invalid
        DiscoveryIssue.DUPLICATE -> R.string.discovery_duplicate
        DiscoveryIssue.SOURCE_LIMIT -> R.string.discovery_limit
        DiscoveryIssue.OPEN -> R.string.discovery_open_error
        DiscoveryIssue.QR -> R.string.discovery_qr_error
    }
    StatusSurface(stringResource(label), StatusKind.ATTENTION, Modifier.testTag("discovery-issue"))
}
