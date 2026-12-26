package com.justnpcx.starveil.feature.settings

import android.content.Context
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.data.geo.DnsEntry
import com.justnpcx.starveil.core.data.geo.DnsOutcome
import com.justnpcx.starveil.core.ui.components.LocalTopBarActions
import com.justnpcx.starveil.core.ui.components.MiddleEllipsisText
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilDialogActions
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilDropdownMenuItem
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.StarveilMoreMenu
import com.justnpcx.starveil.core.ui.components.StarveilSnackbarHost
import com.justnpcx.starveil.core.ui.components.visualRippleClip
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.writeClipboard
import kotlinx.coroutines.launch

/**
 * E1: the per-query DNS log, grouped by domain with five views.
 *
 * E0 branch 3: the ring behind this page is fed by the DoH probe that
 * resolves node hostnames, not by the tunnel's DNS. The page says so in the
 * conclusion bar, and fields the probe does not record (resolver, cache hit,
 * fallback, misrouting) are hidden rather than faked. Anomalies are the one
 * measurable thing: a single query at 400 ms or more.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DnsLogScreen(
    viewModel: DnsLogViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var view by remember { mutableStateOf(DnsView.ALL) }
    var expandedHost by remember { mutableStateOf<String?>(null) }
    var explainOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var previewText by remember { mutableStateOf<String?>(null) }

    val queries = remember(state.entries, state.nowMs) { dnsQueries(state.entries, state.nowMs) }
    val groups = remember(queries) { dnsGroups(queries) }
    val viewGroups = remember(view, groups) { dnsViewGroups(view, groups) }
    val viewEntries = remember(view, queries) { dnsViewEntries(view, queries) }
    val avgMs = remember(queries) { dnsAverage(queries) }

    // The page's actions live in the shell's bar: one ⋯ at the end edge,
    // aligned by C3, holding copy / clear / export.
    val topBar = LocalTopBarActions.current
    DisposableEffect(topBar) {
        onDispose { topBar?.content = null }
    }
    SideEffect {
        topBar?.content = if (queries.isEmpty()) {
            null
        } else {
            {
                Box {
                    StarveilIconAction(
                        icon = StarveilIcons.More,
                        contentDescription = stringResource(R.string.dns_log_more),
                        onClick = { menuOpen = true },
                        modifier = Modifier.testTag("dnslog-more"),
                    )
                    StarveilMoreMenu(
                        expanded = menuOpen,
                        onDismissRequest = {
                            menuOpen = false
                            confirmClear = false
                        },
                    ) {
                        StarveilDropdownMenuItem(
                            text = { Text(stringResource(R.string.dns_log_copy_view)) },
                            onClick = {
                                menuOpen = false
                                val text = if (view == DnsView.RECENT) {
                                    viewEntries.joinToString("\n") { entryLine(context, it, state.nowMs) }
                                } else {
                                    viewGroups.joinToString("\n") { groupLine(context, it, state.nowMs) }
                                }
                                writeClipboard(context, text, "Starveil DNS log")
                                val n = if (view == DnsView.RECENT) viewEntries.size else viewGroups.size
                                val message = if (view == DnsView.RECENT) {
                                    if (n == 1) {
                                        context.getString(R.string.dns_log_copied_entries_one)
                                    } else {
                                        context.getString(R.string.dns_log_copied_entries, n)
                                    }
                                } else {
                                    if (n == 1) {
                                        context.getString(R.string.dns_log_copied_domains_one)
                                    } else {
                                        context.getString(R.string.dns_log_copied_domains, n)
                                    }
                                }
                                scope.launch {
                                    snackbar.currentSnackbarData?.dismiss()
                                    snackbar.showSnackbar(message)
                                }
                            },
                        )
                        if (!confirmClear) {
                            StarveilDropdownMenuItem(
                                text = { Text(stringResource(R.string.dns_log_clear_all)) },
                                onClick = { confirmClear = true },
                            )
                        } else {
                            StarveilDropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.dns_log_clear_confirm),
                                        color = StarveilColors.err,
                                    )
                                },
                                onClick = {
                                    menuOpen = false
                                    confirmClear = false
                                    viewModel.clear()
                                },
                            )
                            StarveilDropdownMenuItem(
                                text = { Text(stringResource(R.string.dns_log_cancel)) },
                                onClick = { confirmClear = false },
                            )
                        }
                        StarveilDropdownMenuItem(
                            text = { Text(stringResource(R.string.dns_log_export_text)) },
                            onClick = {
                                menuOpen = false
                                previewText = dnsViewGroups(DnsView.ALL, groups)
                                    .joinToString("\n") { groupLine(context, it, state.nowMs) }
                            },
                        )
                        StarveilDropdownMenuItem(
                            text = { Text(stringResource(R.string.dns_log_export_json)) },
                            onClick = {
                                menuOpen = false
                                previewText = dnsExportJson(groups)
                            },
                        )
                    }
                }
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { StarveilSnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(top = StarveilSpacing.secondaryTitleToContent),
        ) {
            ConclusionBar(
                queryCount = queries.size,
                avgMs = avgMs,
                expanded = explainOpen,
                onToggle = { explainOpen = !explainOpen },
                modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin),
            )
            if (queries.isEmpty()) {
                Spacer(modifier = Modifier.height(StarveilSpacing.controlStack))
                Text(
                    text = stringResource(R.string.dns_log_empty_body),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier
                        .padding(horizontal = StarveilSpacing.pageMargin)
                        .testTag("dns-empty-body"),
                )
            } else {
                Spacer(modifier = Modifier.height(StarveilSpacing.controlStack))
                DnsViewTabs(
                    selected = view,
                    onSelect = {
                        view = it
                        expandedHost = null
                    },
                    modifier = Modifier
                        .padding(horizontal = StarveilSpacing.pageMargin)
                        .testTag("dns-tabs"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.controlStack))
                StarveilCard(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = StarveilSpacing.pageMargin)
                        .testTag("dns-list-card"),
                ) {
                    if (view == DnsView.RECENT) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("dns-list"),
                            contentPadding = PaddingValues(bottom = StarveilSpacing.md),
                        ) {
                            itemsIndexed(
                                items = viewEntries,
                                key = { _, entry -> "${entry.atMs}-${entry.host}-${entry.durationMs}-${entry.outcome}" },
                            ) { index, entry ->
                                RecentEntryRow(entry = entry, nowMs = state.nowMs)
                                if (index < viewEntries.lastIndex) {
                                    StarveilDivider(startInset = StarveilSpacing.cardInset)
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("dns-list"),
                            contentPadding = PaddingValues(bottom = StarveilSpacing.md),
                        ) {
                            itemsIndexed(
                                items = viewGroups,
                                key = { _, group -> group.host },
                            ) { index, group ->
                                DomainGroupRow(
                                    group = group,
                                    nowMs = state.nowMs,
                                    expanded = expandedHost == group.host,
                                    onToggle = {
                                        expandedHost = if (expandedHost == group.host) null else group.host
                                    },
                                )
                                if (index < viewGroups.lastIndex) {
                                    StarveilDivider(startInset = StarveilSpacing.cardInset)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    previewText?.let { text ->
        AlertDialog(
            containerColor = StarveilColors.card,
            shape = StarveilShapes.dialog,
            onDismissRequest = { previewText = null },
            title = { Text(stringResource(R.string.dns_log_preview_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = text,
                        style = StarveilType.mono,
                        color = StarveilColors.ink2,
                    )
                }
            },
            confirmButton = {
                StarveilDialogActions(
                    confirmLabel = stringResource(R.string.dns_log_copy),
                    onConfirm = {
                        writeClipboard(context, text, "Starveil DNS log")
                        previewText = null
                    },
                    dismissLabel = stringResource(R.string.dns_log_cancel),
                    onDismiss = { previewText = null },
                )
            },
        )
    }
}

@Composable
private fun ConclusionBar(
    queryCount: Int,
    avgMs: Long?,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val expandLabel = stringResource(if (expanded) R.string.dns_log_collapse else R.string.dns_log_expand)
    StarveilCard(
        modifier = modifier.testTag("dns-conclusion"),
        onClick = onToggle,
        block = true,
    ) {
        Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (queryCount == 0) {
                        stringResource(R.string.dns_log_empty)
                    } else if (queryCount == 1) {
                        stringResource(R.string.dns_log_conclusion_queries_one)
                    } else {
                        stringResource(R.string.dns_log_conclusion_queries, queryCount)
                    },
                    style = StarveilType.rowTitle,
                    color = StarveilColors.ink,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dns-conclusion-text"),
                )
                Text(
                    text = if (avgMs == null) {
                        stringResource(R.string.dns_log_avg_none)
                    } else {
                        stringResource(R.string.dns_log_avg, avgMs)
                    },
                    style = StarveilType.rowSub.copy(
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    ),
                    color = StarveilColors.ink,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.testTag("dns-conclusion-avg"),
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                Icon(
                    imageVector = StarveilIcons.ChevronDown,
                    contentDescription = expandLabel,
                    tint = StarveilColors.ink2,
                    modifier = Modifier
                        .size(StarveilSpacing.dnsChevronSize)
                        .rotate(if (expanded) 180f else 0f)
                        .testTag("dns-conclusion-chevron"),
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.xs))
            Text(
                text = stringResource(R.string.dns_log_scope),
                style = StarveilType.tech,
                color = StarveilColors.ink2,
                modifier = Modifier.testTag("dns-probe-note"),
            )
            Text(
                text = stringResource(R.string.dns_log_missing),
                style = StarveilType.tech,
                color = StarveilColors.ink2,
                modifier = Modifier.testTag("dns-missing-note"),
            )
            if (expanded) {
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Text(
                    text = stringResource(R.string.dns_log_explain_avg),
                    style = StarveilType.tech,
                    color = StarveilColors.ink2,
                )
                Text(
                    text = stringResource(R.string.dns_log_explain_slow),
                    style = StarveilType.tech,
                    color = StarveilColors.ink2,
                )
                Text(
                    text = stringResource(R.string.dns_log_explain_probe),
                    style = StarveilType.tech,
                    color = StarveilColors.ink2,
                )
                Text(
                    text = stringResource(R.string.dns_log_footer),
                    style = StarveilType.tech,
                    color = StarveilColors.ink2,
                )
            }
        }
    }
}

@Composable
private fun DnsViewTabs(
    selected: DnsView,
    onSelect: (DnsView) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = listOf(
        DnsView.ALL to stringResource(R.string.dns_log_view_all),
        DnsView.ANOMALY to stringResource(R.string.dns_log_view_anomaly),
        DnsView.RECENT to stringResource(R.string.dns_log_view_recent),
        DnsView.MOST to stringResource(R.string.dns_log_view_most),
        DnsView.SLOWEST to stringResource(R.string.dns_log_view_slowest),
    )
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val measureStyle = StarveilType.rowTitle.copy(fontWeight = FontWeight.SemiBold)
    val labelWidths = labels.map { (_, label) ->
        with(density) {
            measurer.measure(label, measureStyle, maxLines = 1, softWrap = false).size.width.toDp()
        }
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val naturalWidth = labelWidths.fold(0f) { acc, width -> acc + width.value } +
            StarveilSpacing.lg.value * labels.size
        val scroll = naturalWidth > maxWidth.value + 0.5f
        if (scroll) {
            val listState = rememberLazyListState()
            LaunchedEffect(selected) {
                listState.scrollToItem(selected.ordinal)
            }
            LazyRow(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dns-tabs-scroll"),
            ) {
                itemsIndexed(labels, key = { _, item -> item.first.name }) { index, (view, label) ->
                    DnsViewTab(
                        view = view,
                        label = label,
                        selected = view == selected,
                        onClick = { onSelect(view) },
                        underlineWidth = labelWidths[index],
                        modifier = Modifier.widthIn(min = labelWidths[index] + StarveilSpacing.lg),
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.none),
            ) {
                labels.forEachIndexed { index, (view, label) ->
                    DnsViewTab(
                        view = view,
                        label = label,
                        selected = view == selected,
                        onClick = { onSelect(view) },
                        underlineWidth = labelWidths[index],
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DnsViewTab(
    view: DnsView,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    underlineWidth: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(StarveilSpacing.touchTarget)
            .visualRippleClip(visualHeight = StarveilSpacing.chipHeight)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Tab,
                onClick = onClick,
            )
            .testTag("dns-tab-${view.name}"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(StarveilSpacing.chipHeight)
                .testTag("dns-tab-visual-${view.name}"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = StarveilType.rowTitle.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = if (selected) StarveilColors.ink else StarveilColors.ink2,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("dns-tab-label-${view.name}"),
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .width(underlineWidth)
                        .height(StarveilSpacing.xxs)
                        .background(StarveilColors.accent)
                        .testTag("dns-tab-underline-${view.name}"),
                )
            }
        }
    }
}

@Composable
private fun DomainGroupRow(
    group: DnsDomainGroup,
    nowMs: Long,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.secondaryRowHeight)
                .clickable(
                    role = Role.Button,
                    onClick = onToggle,
                )
                .padding(
                    start = StarveilSpacing.cardInset,
                    end = StarveilSpacing.cardInset,
                    top = StarveilSpacing.xs,
                    bottom = StarveilSpacing.xs,
                )
                .testTag("dns-domain-${group.host}"),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MiddleEllipsisText(
                    text = group.host,
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dns-domain-name-${group.host}"),
                    isolate = true,
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                Text(
                    text = if (group.avgMs == null) {
                        stringResource(R.string.dns_log_avg_none)
                    } else {
                        stringResource(R.string.dns_log_avg, group.avgMs)
                    },
                    style = StarveilType.rowSub.copy(
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    ),
                    color = StarveilColors.ink,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.testTag("dns-domain-avg-${group.host}"),
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                Icon(
                    imageVector = StarveilIcons.ChevronDown,
                    contentDescription = stringResource(
                        if (expanded) R.string.dns_log_collapse else R.string.dns_log_expand,
                    ),
                    tint = StarveilColors.ink2,
                    modifier = Modifier
                        .size(StarveilSpacing.dnsChevronSize)
                        .rotate(if (expanded) 180f else 0f)
                        .testTag("dns-domain-chevron-${group.host}"),
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xxs),
            ) {
                Text(
                    text = if (group.count == 1) {
                        stringResource(R.string.dns_log_count_times_one)
                    } else {
                        stringResource(R.string.dns_log_count_times, group.count)
                    },
                    style = StarveilType.tech,
                    color = StarveilColors.ink2,
                    modifier = Modifier.testTag("dns-domain-count-${group.host}"),
                )
                Text(
                    text = "·",
                    style = StarveilType.tech,
                    color = StarveilColors.ink2,
                )
                Text(
                    text = if (group.slowestMs == null) {
                        stringResource(R.string.dns_log_avg_none)
                    } else {
                        stringResource(R.string.dns_log_slowest, group.slowestMs)
                    },
                    style = StarveilType.tech,
                    color = StarveilColors.ink2,
                    modifier = Modifier.testTag("dns-domain-slowest-${group.host}"),
                )
                Text(
                    text = "·",
                    style = StarveilType.tech,
                    color = StarveilColors.ink2,
                )
                Text(
                    text = stringResource(R.string.dns_log_last, dnsStamp(group.lastAtMs, nowMs)),
                    style = StarveilType.tech,
                    color = StarveilColors.ink2,
                    modifier = Modifier.testTag("dns-domain-last-${group.host}"),
                )
                if (group.hasFailure) {
                    Text(
                        text = "·",
                        style = StarveilType.tech,
                        color = StarveilColors.ink2,
                    )
                    Text(
                        text = stringResource(R.string.dns_log_failed),
                        style = StarveilType.tech,
                        color = StarveilColors.err,
                        modifier = Modifier.testTag("dns-domain-failed-${group.host}"),
                    )
                }
            }
        }
        if (expanded) {
            ExpandedDomainDetails(group = group, nowMs = nowMs)
        }
    }
}

@Composable
private fun ExpandedDomainDetails(group: DnsDomainGroup, nowMs: Long) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = StarveilSpacing.cardInset,
                end = StarveilSpacing.cardInset,
                bottom = StarveilSpacing.md,
            )
            .testTag("dns-expanded-${group.host}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.md),
        ) {
            StatCell(
                label = stringResource(R.string.dns_log_cell_avg),
                value = group.avgMs?.let { stringResource(R.string.dns_log_duration, it) }
                    ?: stringResource(R.string.dns_log_avg_none),
                modifier = Modifier
                    .weight(1f)
                    .testTag("dns-cell-avg-${group.host}"),
                valueTag = "dns-cell-avg-value-${group.host}",
            )
            StatCell(
                label = stringResource(R.string.dns_log_cell_fastest),
                value = group.fastestMs?.let { stringResource(R.string.dns_log_duration, it) }
                    ?: stringResource(R.string.dns_log_avg_none),
                modifier = Modifier
                    .weight(1f)
                    .testTag("dns-cell-fastest-${group.host}"),
                valueTag = "dns-cell-fastest-value-${group.host}",
            )
            StatCell(
                label = stringResource(R.string.dns_log_cell_slowest),
                value = group.slowestMs?.let { stringResource(R.string.dns_log_duration, it) }
                    ?: stringResource(R.string.dns_log_avg_none),
                modifier = Modifier
                    .weight(1f)
                    .testTag("dns-cell-slowest-${group.host}"),
                valueTag = "dns-cell-slowest-value-${group.host}",
            )
        }
        if (group.allCached) {
            Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
            Text(
                text = stringResource(R.string.dns_log_all_cached),
                style = StarveilType.tech,
                color = StarveilColors.ink2,
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
        Text(
            text = stringResource(R.string.dns_log_recent_10),
            style = StarveilType.tech,
            color = StarveilColors.ink2,
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
        group.entries.take(10).forEach { entry ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = StarveilSpacing.xxs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dnsStamp(entry.atMs, nowMs),
                    style = StarveilType.tech.copy(fontFeatureSettings = "tnum"),
                    color = StarveilColors.ink2,
                    modifier = Modifier.widthIn(min = StarveilSpacing.detailLabel),
                )
                Text(
                    text = stringResource(R.string.dns_log_duration, entry.durationMs),
                    style = StarveilType.tech.copy(fontFeatureSettings = "tnum"),
                    color = StarveilColors.ink,
                    modifier = Modifier.weight(1f),
                )
                if (entry.outcome == DnsOutcome.FAILED) {
                    Text(
                        text = stringResource(R.string.dns_log_failed),
                        style = StarveilType.tech,
                        color = StarveilColors.err,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueTag: String? = null,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = StarveilType.tech,
            color = StarveilColors.ink2,
        )
        Text(
            text = value,
            style = StarveilType.rowSub.copy(
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            color = StarveilColors.ink,
            modifier = if (valueTag != null) Modifier.testTag(valueTag) else Modifier,
        )
    }
}

@Composable
private fun RecentEntryRow(entry: DnsEntry, nowMs: Long) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.xs)
            .testTag("dns-recent-${entry.atMs}-${entry.host}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = dnsStamp(entry.atMs, nowMs),
            style = StarveilType.tech.copy(fontFeatureSettings = "tnum"),
            color = StarveilColors.ink2,
            modifier = Modifier.widthIn(min = StarveilSpacing.detailLabel),
        )
        MiddleEllipsisText(
            text = entry.host,
            style = StarveilType.rowSub,
            color = StarveilColors.ink,
            modifier = Modifier
                .weight(1f)
                .testTag("dns-recent-host-${entry.host}"),
            isolate = true,
        )
        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
        Text(
            text = stringResource(R.string.dns_log_duration, entry.durationMs),
            style = StarveilType.rowSub.copy(
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            color = if (entry.outcome == DnsOutcome.FAILED) StarveilColors.err else StarveilColors.ink,
            maxLines = 1,
            softWrap = false,
        )
        if (entry.outcome == DnsOutcome.FAILED) {
            Spacer(modifier = Modifier.width(StarveilSpacing.xs))
            Text(
                text = stringResource(R.string.dns_log_failed),
                style = StarveilType.tech,
                color = StarveilColors.err,
            )
        }
    }
}

private fun groupLine(context: Context, group: DnsDomainGroup, nowMs: Long): String {
    val avg = group.avgMs?.let { context.getString(R.string.dns_log_avg, it) }
        ?: context.getString(R.string.dns_log_avg_none)
    val count = if (group.count == 1) {
        context.getString(R.string.dns_log_count_times_one)
    } else {
        context.getString(R.string.dns_log_count_times, group.count)
    }
    val slow = group.slowestMs?.let { context.getString(R.string.dns_log_slowest, it) }
        ?: context.getString(R.string.dns_log_avg_none)
    val last = context.getString(R.string.dns_log_last, dnsStamp(group.lastAtMs, nowMs))
    val failed = if (group.hasFailure) " · " + context.getString(R.string.dns_log_failed) else ""
    return "${group.host} · $count · $avg · $slow · $last$failed"
}

private fun entryLine(context: Context, entry: DnsEntry, nowMs: Long): String {
    val failed = if (entry.outcome == DnsOutcome.FAILED) {
        " · " + context.getString(R.string.dns_log_failed)
    } else {
        ""
    }
    return "${dnsStamp(entry.atMs, nowMs)} · ${entry.host} · ${entry.durationMs} ms$failed"
}
