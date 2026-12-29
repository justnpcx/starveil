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
import androidx.compose.ui.draw.rotate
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
                                val text = viewGroups.joinToString("\n") { groupLine(context, it, state.nowMs) }
                                writeClipboard(context, text, "Starveil DNS log")
                                val n = viewGroups.size
                                val message = if (n == 1) {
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

private data class DnsTabMetrics(
    val boldLayout: Int,
    val regularLayout: Int,
    val boldInkLeft: Int,
    val boldInkRight: Int,
    val regularInkLeft: Int,
    val regularInkRight: Int,
)

/**
 * Tight glyph ink columns of [text] as Compose itself draws it: the label is
 * rendered once into a transparent bitmap at the same style and density and
 * the first/last non-empty pixel columns are the ink box. This matches the
 * on-screen glyphs exactly (side bearings differ from a raw Paint by up to
 * ~1dp across font scales and CJK fallback).
 */
private fun measureInkColumns(
    text: String,
    style: TextStyle,
    measurer: TextMeasurer,
    density: Density,
    ink: Color,
): Pair<IntRange, Int> {
    val inkStyle = style.copy(color = ink)
    val layout = measurer.measure(text, inkStyle, maxLines = 1, softWrap = false)
    val width = layout.size.width.coerceAtLeast(1)
    val height = layout.size.height.coerceAtLeast(1)
    val image = ImageBitmap(width, height)
    CanvasDrawScope().draw(
        density = density,
        layoutDirection = androidx.compose.ui.unit.LayoutDirection.Ltr,
        canvas = Canvas(image),
        size = Size(width.toFloat(), height.toFloat()),
    ) {
        drawText(
            textMeasurer = measurer,
            text = text,
            topLeft = Offset.Zero,
            style = inkStyle,
        )
    }
    val pixels = IntArray(width * height)
    image.readPixels(pixels)
    var minX = -1
    var maxX = -1
    for (y in 0 until height) {
        for (x in 0 until width) {
            val alpha = (pixels[y * width + x] ushr 24) and 0xFF
            if (alpha > 24) {
                if (minX < 0 || x < minX) minX = x
                if (x > maxX) maxX = x
            }
        }
    }
    if (minX < 0) return 0 until 0 to 0
    return minX..maxX to (maxX + 1)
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
    // C (z45③): five plain-text 14sp tabs, same family and size; the selected
    // one is bold with a 2dp theme underline under its own glyph ink width.
    // withWeight swaps the loaded font family too: copying only fontWeight
    // keeps drawing the 400 face (see StarveilFonts).
    val regularStyle = StarveilType.rowSub
        .copy(fontSize = 14.sp, lineHeight = 20.sp)
        .withWeight(FontWeight.Normal)
    val boldStyle = StarveilType.rowSub
        .copy(fontSize = 14.sp, lineHeight = 20.sp)
        .withWeight(FontWeight.SemiBold)
    val inkProbe = StarveilColors.ink
    val metrics = remember(labels, density, inkProbe) {
        labels.map { (_, label) ->
            val (boldInk, boldInkRight) = measureInkColumns(label, boldStyle, measurer, density, inkProbe)
            val (regularInk, regularInkRight) = measureInkColumns(label, regularStyle, measurer, density, inkProbe)
            DnsTabMetrics(
                boldLayout = measurer.measure(label, boldStyle, maxLines = 1, softWrap = false).size.width,
                regularLayout = measurer.measure(label, regularStyle, maxLines = 1, softWrap = false).size.width,
                boldInkLeft = boldInk.firstOrNull() ?: 0,
                boldInkRight = boldInkRight,
                regularInkLeft = regularInk.firstOrNull() ?: 0,
                regularInkRight = regularInkRight,
            )
        }
    }
    // The slot is always as wide as the bold (selected) label so switching
    // views never reflows the row. Positions are solved in pixels from the
    // real glyph ink boxes: the ink gaps are exactly 16dp (and 36dp across the
    // filter|sort split) whichever tab is selected, so the boxes themselves
    // stay put while the bold face and underline change.
    val slots = metrics.map { maxOf(it.boldLayout, it.regularLayout).toFloat() }
    fun insetsFor(index: Int, bold: Boolean): Pair<Float, Float> {
        val m = metrics[index]
        val width = (if (bold) m.boldLayout else m.regularLayout).toFloat()
        val inkLeft = (if (bold) m.boldInkLeft else m.regularInkLeft).toFloat()
        val inkRight = (if (bold) m.boldInkRight else m.regularInkRight).toFloat()
        val slot = slots[index]
        val layoutLeft = (slot - width) / 2f
        val leftInset = layoutLeft + inkLeft
        val rightInset = slot - (layoutLeft + inkRight)
        return leftInset to rightInset
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val densityPx = density.density
        val availablePx = maxWidth.value * densityPx
        val preferredGapPx = StarveilSpacing.dnsTabInkGap.value * densityPx
        val wideExtraPx = StarveilSpacing.dnsTabWideExtra.value * densityPx
        val minGapPx = StarveilSpacing.dnsTabGapMin.value * densityPx
        val insets = labels.indices.map { i -> insetsFor(i, bold = i == selected.ordinal) }
        val insetPairs = (0..3).sumOf { i -> (insets[i].second + insets[i + 1].first).toDouble() }.toFloat()
        val totalAtPreferred = slots.sum() + 4f * preferredGapPx + wideExtraPx - insetPairs
        val baseGapPx: Float? = when {
            totalAtPreferred <= availablePx + 0.5f -> preferredGapPx
            else -> {
                val fitted = (availablePx - slots.sum() - wideExtraPx + insetPairs) / 4f
                if (fitted >= minGapPx) fitted else null
            }
        }
        val baseGap = baseGapPx ?: preferredGapPx
        val slotGaps = List(4) { i ->
            val gap = if (i == 1) baseGap + wideExtraPx else baseGap
            (gap - insets[i].second - insets[i + 1].first).coerceAtLeast(0f)
        }
        val slotLeft = FloatArray(labels.size)
        var running = 0f
        labels.indices.forEach { i ->
            slotLeft[i] = running
            running += slots[i] + (if (i < 4) slotGaps[i] else 0f)
        }
        val inkLeft = labels.indices.map { i -> slotLeft[i] + insets[i].first }
        val inkRight = labels.indices.map { i -> slotLeft[i] + slots[i] - insets[i].second }
        val boundary = List(4) { i -> (inkRight[i] + inkLeft[i + 1]) / 2f }
        val leftPad = labels.indices.map { i ->
            if (i == 0) 0f else (slotLeft[i] - boundary[i - 1]).coerceAtLeast(0f)
        }
        val rightPad = labels.indices.map { i ->
            if (i == labels.lastIndex) 0f else (boundary[i] - (slotLeft[i] + slots[i])).coerceAtLeast(0f)
        }
        val totalPx = slotLeft.last() + slots.last() + rightPad.last()
        val underlineWidths = metrics.map { (it.boldInkRight - it.boldInkLeft).toFloat() }
        fun toDp(px: Float) = (px / densityPx).dp
        if (baseGapPx == null) {
            // Horizontal scroll: all five stay composed, ink gaps keep the
            // preferred 16dp / 36dp split, and selecting a tab scrolls just
            // enough to bring it fully on screen so an adjacent tab (and the
            // wide gap) stays visible whenever the viewport is wider than a
            // tab.
            val outerStarts = labels.indices.map { i -> if (i == 0) 0f else boundary[i - 1] }
            val outerEnds = labels.indices.map { i -> if (i == labels.lastIndex) totalPx else boundary[i] }
            val scrollState = rememberScrollState()
            LaunchedEffect(selected, availablePx) {
                val startPx = outerStarts[selected.ordinal]
                val endPx = outerEnds[selected.ordinal]
                val maxScroll = (totalPx - availablePx).coerceAtLeast(0f)
                val current = scrollState.value.toFloat()
                val target = when {
                    startPx < current -> startPx
                    endPx > current + availablePx -> endPx - availablePx
                    else -> current
                }.coerceIn(0f, maxScroll)
                scrollState.scrollTo(target.toInt())
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
                    .selectableGroup()
                    .testTag("dns-tabs-scroll"),
            ) {
                labels.forEachIndexed { index, (view, label) ->
                    DnsViewTab(
                        view = view,
                        label = label,
                        selected = view == selected,
                        onClick = { onSelect(view) },
                        slotWidth = toDp(slots[index]),
                        leftPad = toDp(leftPad[index]),
                        rightPad = toDp(rightPad[index]),
                        underlineWidth = toDp(underlineWidths[index]),
                        regularStyle = regularStyle,
                        boldStyle = boldStyle,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().selectableGroup().testTag("dns-tabs-row"),
            ) {
                labels.forEachIndexed { index, (view, label) ->
                    DnsViewTab(
                        view = view,
                        label = label,
                        selected = view == selected,
                        onClick = { onSelect(view) },
                        slotWidth = toDp(slots[index]),
                        leftPad = toDp(leftPad[index]),
                        rightPad = toDp(rightPad[index]),
                        underlineWidth = toDp(underlineWidths[index]),
                        regularStyle = regularStyle,
                        boldStyle = boldStyle,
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
    slotWidth: androidx.compose.ui.unit.Dp,
    leftPad: androidx.compose.ui.unit.Dp,
    rightPad: androidx.compose.ui.unit.Dp,
    underlineWidth: androidx.compose.ui.unit.Dp,
    regularStyle: androidx.compose.ui.text.TextStyle,
    boldStyle: androidx.compose.ui.text.TextStyle,
) {
    val interaction = remember { MutableInteractionSource() }
    // Hot zone: split at the midpoint of the adjacent ink boxes, so
    // neighbouring targets meet without overlapping and the layout box never
    // grows the ink gap. Height stays 48dp; the visual band is 40dp.
    Box(
        modifier = Modifier
            .width(slotWidth + leftPad + rightPad)
            .height(StarveilSpacing.touchTarget)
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
        Box(
            modifier = Modifier
                .padding(start = leftPad, end = rightPad)
                .width(slotWidth)
                .height(StarveilSpacing.touchTarget)
                .visualRippleClip(visualHeight = StarveilSpacing.chipHeight),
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
                    style = if (selected) boldStyle else regularStyle,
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
