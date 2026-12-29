package com.justnpcx.starveil.feature.settings

import android.content.Context
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.justnpcx.starveil.core.ui.components.StarveilEmptyState
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.StarveilMoreMenu
import com.justnpcx.starveil.core.ui.components.StarveilSnackbarHost
import com.justnpcx.starveil.core.ui.components.visualRippleClip
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.theme.withWeight
import com.justnpcx.starveil.core.ui.util.focusRing
import com.justnpcx.starveil.core.ui.util.writeClipboard
import kotlinx.coroutines.launch
import com.justnpcx.starveil.core.ui.components.InlineChevron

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
    val viewQueries = remember(view, queries) { dnsViewQueries(view, queries) }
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
                                val feed = view == DnsView.ALL || view == DnsView.ANOMALY
                                val text = if (feed) {
                                    viewQueries.joinToString("\n") { entryLine(context, it, state.nowMs) }
                                } else {
                                    viewGroups.joinToString("\n") { groupLine(context, it, state.nowMs) }
                                }
                                writeClipboard(context, text, "Starveil DNS log")
                                val n = if (feed) viewQueries.size else viewGroups.size
                                val message = if (feed) {
                                    if (n == 1) {
                                        context.getString(R.string.dns_log_copied_entries_one)
                                    } else {
                                        context.getString(R.string.dns_log_copied_entries, n)
                                    }
                                } else if (n == 1) {
                                    context.getString(R.string.dns_log_copied_domains_one)
                                } else {
                                    context.getString(R.string.dns_log_copied_domains, n)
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
                    onSelect = { next ->
                        view = next
                        expandedHost = if (next == DnsView.RECENT) {
                            dnsViewGroups(DnsView.RECENT, groups).firstOrNull()?.host
                        } else {
                            null
                        }
                    },
                    modifier = Modifier
                        .padding(horizontal = StarveilSpacing.pageMargin)
                        .testTag("dns-tabs"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.controlStack))
                val feed = view == DnsView.ALL || view == DnsView.ANOMALY
                if (feed) {
                    if (viewQueries.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = StarveilSpacing.pageMargin)
                                .testTag("dns-anomaly-empty"),
                            contentAlignment = Alignment.Center,
                        ) {
                            StarveilEmptyState(
                                title = stringResource(R.string.dns_log_anomaly_empty_title),
                                body = stringResource(R.string.dns_log_anomaly_empty_body),
                                icon = StarveilIcons.Check,
                            )
                        }
                    } else {
                        StarveilCard(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .padding(horizontal = StarveilSpacing.pageMargin)
                                .testTag("dns-list-card"),
                        ) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dns-list"),
                                contentPadding = PaddingValues(bottom = StarveilSpacing.md),
                            ) {
                                itemsIndexed(
                                    items = viewQueries,
                                    key = { index, entry -> "${entry.atMs}-$index-${entry.host}" },
                                ) { index, entry ->
                                    QueryFeedRow(
                                        entry = entry,
                                        nowMs = state.nowMs,
                                        index = index,
                                    )
                                    if (index < viewQueries.lastIndex) {
                                        StarveilDivider(startInset = StarveilSpacing.cardInset)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    StarveilCard(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(horizontal = StarveilSpacing.pageMargin)
                            .testTag("dns-list-card"),
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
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
                        .alignByBaseline()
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
                    modifier = Modifier.alignByBaseline().testTag("dns-conclusion-avg"),
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                InlineChevron(
                    size = StarveilSpacing.chevronRowEnd,
                    expanded = expanded,
                    tint = StarveilColors.ink2,
                    contentDescription = expandLabel,
                    textSize = StarveilType.rowSub.fontSize,
                    modifier = Modifier.alignByBaseline().testTag("dns-conclusion-chevron"),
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
                Column(modifier = Modifier.testTag("dns-conclusion-details")) {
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
    val regularStyle = StarveilType.rowTitle.withWeight(FontWeight.Normal)
    val boldStyle = StarveilType.rowTitleStrong
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widthsPx = remember(labels, density) {
        labels.map { (_, label) ->
            maxOf(
                measurer.measure(label, regularStyle, maxLines = 1, softWrap = false).size.width,
                measurer.measure(label, boldStyle, maxLines = 1, softWrap = false).size.width,
            )
        }
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val availablePx = constraints.maxWidth.toFloat()
        val sumPx = widthsPx.sum().toFloat()
        val minGapPx = with(density) { StarveilSpacing.xs.toPx() }
        val baseGapPx = (availablePx - sumPx) / 4.5f
        if (baseGapPx >= minGapPx) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(StarveilSpacing.controlRowHeight)
                    .selectableGroup()
                    .testTag("dns-tabs-row"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                labels.forEachIndexed { index, (view, label) ->
                    DnsViewTab(
                        view = view,
                        label = label,
                        selected = view == selected,
                        onClick = { onSelect(view) },
                        regularStyle = regularStyle,
                        boldStyle = boldStyle,
                    )
                    if (index < labels.lastIndex) {
                        Spacer(modifier = Modifier.weight(if (index == 1) 1.5f else 1f))
                    }
                }
            }
        } else {
            val scrollState = rememberScrollState()
            val baseGap = StarveilSpacing.dnsTabInkGap
            val wideGap = baseGap * 1.5f
            val densityPx = density.density
            LaunchedEffect(selected, availablePx) {
                val starts = FloatArray(labels.size)
                var x = 0f
                labels.indices.forEach { i ->
                    starts[i] = x
                    x += widthsPx[i] + if (i < labels.lastIndex) {
                        if (i == 1) wideGap.value * densityPx else baseGap.value * densityPx
                    } else {
                        0f
                    }
                }
                val start = starts[selected.ordinal]
                val end = start + widthsPx[selected.ordinal]
                val maxScroll = (x - availablePx).coerceAtLeast(0f)
                val current = scrollState.value.toFloat()
                val target = when {
                    start < current -> start
                    end > current + availablePx -> end - availablePx
                    else -> current
                }.coerceIn(0f, maxScroll)
                scrollState.scrollTo(target.toInt())
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(StarveilSpacing.controlRowHeight)
                    .horizontalScroll(scrollState)
                    .selectableGroup()
                    .testTag("dns-tabs-scroll"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                labels.forEachIndexed { index, (view, label) ->
                    DnsViewTab(
                        view = view,
                        label = label,
                        selected = view == selected,
                        onClick = { onSelect(view) },
                        regularStyle = regularStyle,
                        boldStyle = boldStyle,
                    )
                    if (index < labels.lastIndex) {
                        Spacer(modifier = Modifier.width(if (index == 1) wideGap else baseGap))
                    }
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
    regularStyle: TextStyle,
    boldStyle: TextStyle,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .height(StarveilSpacing.controlRowHeight)
            .focusRing(StarveilSpacing.focusRingRadiusPill, StarveilColors.accent)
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
        DnsTabLabel(
            label = label,
            selected = selected,
            style = if (selected) boldStyle else regularStyle,
            tag = "dns-tab-label-${view.name}",
        )
    }
}

@Composable
private fun DnsTabLabel(
    label: String,
    selected: Boolean,
    style: TextStyle,
    tag: String,
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val accent = StarveilColors.accent
    Text(
        text = label,
        style = style,
        color = if (selected) StarveilColors.ink else StarveilColors.ink2,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Visible,
        modifier = Modifier
            .drawBehind {
                if (!selected) return@drawBehind
                val result = layout ?: return@drawBehind
                val baseline = result.getLineBaseline(0)
                val w = StarveilSpacing.controlUnderlineWidth.toPx()
                val h = StarveilSpacing.controlUnderlineHeight.toPx()
                val gap = StarveilSpacing.controlUnderlineGap.toPx()
                val radius = StarveilSpacing.controlUnderlineCorner.toPx()
                drawRoundRect(
                    color = accent,
                    topLeft = Offset((size.width - w) / 2f, baseline + gap - h),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(radius, radius),
                )
            }
            .testTag(tag),
        onTextLayout = { layout = it },
    )
}

@Composable
private fun DomainGroupRow(
    group: DnsDomainGroup,
    nowMs: Long,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val countText = if (group.count == 1) {
        stringResource(R.string.dns_log_count_times_one)
    } else {
        stringResource(R.string.dns_log_count_times, group.count)
    }
    val avgText = if (group.avgMs == null) {
        stringResource(R.string.dns_log_avg_none)
    } else {
        stringResource(R.string.dns_log_avg, group.avgMs)
    }
    val recentText = stringResource(R.string.dns_log_row_recent, group.lastDurationMs)
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.secondaryRowHeight)
                .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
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
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiddleEllipsisText(
                        text = group.host,
                        style = StarveilType.rowTitle,
                        color = StarveilColors.ink,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .testTag("dns-domain-name-${group.host}"),
                        isolate = true,
                        fillWidth = false,
                    )
                    Text(
                        text = " · $countText",
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.testTag("dns-domain-count-${group.host}"),
                    )
                }
                Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                Text(
                    text = avgText,
                    style = StarveilType.rowSub.copy(
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    ),
                    color = StarveilColors.ink,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.alignByBaseline().testTag("dns-domain-avg-${group.host}"),
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                InlineChevron(
                    size = StarveilSpacing.chevronRowEnd,
                    expanded = expanded,
                    tint = StarveilColors.ink2,
                    contentDescription = stringResource(
                        if (expanded) R.string.dns_log_collapse else R.string.dns_log_expand,
                    ),
                    textSize = StarveilType.rowSub.fontSize,
                    modifier = Modifier.alignByBaseline().testTag("dns-domain-chevron-${group.host}"),
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = recentText,
                    style = StarveilType.tech,
                    color = StarveilColors.ink2,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.testTag("dns-domain-recent-${group.host}"),
                )
                if (group.hasFailure) {
                    Text(
                        text = " · " + stringResource(R.string.dns_log_failed),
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
private fun QueryFeedRow(
    entry: DnsEntry,
    nowMs: Long,
    index: Int,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .padding(
                horizontal = StarveilSpacing.cardInset,
                vertical = StarveilSpacing.xs,
            )
            .testTag("dns-query-row-$index"),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = entry.host,
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .testTag("dns-query-host-$index"),
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            Text(
                text = stringResource(R.string.dns_log_duration, entry.durationMs),
                style = StarveilType.rowSub.copy(
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                color = StarveilColors.ink,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.testTag("dns-query-duration-$index"),
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = dnsStamp(entry.atMs, nowMs),
                style = StarveilType.tech,
                color = StarveilColors.ink2,
                modifier = Modifier.testTag("dns-query-stamp-$index"),
            )
            if (entry.outcome == DnsOutcome.FAILED) {
                Text(
                    text = " · " + stringResource(R.string.dns_log_failed),
                    style = StarveilType.tech,
                    color = StarveilColors.err,
                    modifier = Modifier.testTag("dns-query-failed-$index"),
                )
            }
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
            text = stringResource(R.string.dns_log_recent_5),
            style = StarveilType.tech,
            color = StarveilColors.ink2,
            modifier = Modifier.testTag("dns-expanded-recent-label-${group.host}"),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.xxs))
        group.entries.take(5).forEachIndexed { index, entry ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = StarveilSpacing.xxs)
                    .testTag("dns-expanded-row-${group.host}-$index"),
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

private fun entryLine(context: Context, entry: DnsEntry, nowMs: Long): String {
    val duration = context.getString(R.string.dns_log_duration, entry.durationMs)
    val failed = if (entry.outcome == DnsOutcome.FAILED) " · " + context.getString(R.string.dns_log_failed) else ""
    return "${entry.host} · $duration · ${dnsStamp(entry.atMs, nowMs)}$failed"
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
