package com.justnpcx.starveil.feature.settings

import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.model.ConnectionDetail
import com.justnpcx.starveil.core.ui.components.EmptyState
import com.justnpcx.starveil.core.ui.components.SegmentedSubline
import com.justnpcx.starveil.core.ui.components.SublineRole
import com.justnpcx.starveil.core.ui.components.SublineSegment
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilChip
import com.justnpcx.starveil.core.ui.components.StarveilInlineError
import com.justnpcx.starveil.core.ui.components.StarveilSegmented
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilSkeletonBlock
import com.justnpcx.starveil.core.ui.components.StarveilTopProgress
import com.justnpcx.starveil.core.ui.components.rememberSkeletonAlpha
import com.justnpcx.starveil.core.ui.components.LocalTopBarActions
import com.justnpcx.starveil.core.ui.components.MiddleEllipsisText
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.StarveilSnackbarHost
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.util.focusRing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import java.util.Locale
import com.justnpcx.starveil.core.ui.components.StarveilDialogActions
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.components.StarveilDropdownMenuItem

/**
 * The live connection table.
 *
 * One row per connection the kernel is carrying, plus the recent ones it
 * finished. Every field is the kernel's own: app, destination, rule, outbound,
 * bytes, duration. Latency belongs to the node, not to a connection, so it is
 * shown where a node is chosen rather than guessed into this table.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionsScreen(
    viewModel: ConnectionsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var confirmCloseAll by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<ConnectionDetail?>(null) }

    // "Close all" is a page action, so it lives in the shell's bar: the
    // paragraph that used to sit above the filters was an instruction manual
    // for a table that explains itself.
    val topBar = LocalTopBarActions.current
    DisposableEffect(topBar) {
        onDispose { topBar?.content = null }
    }
    SideEffect {
        topBar?.content = if (state.rows.any { it.open }) {
            {
                StarveilPillAction(
                    text = stringResource(R.string.connections_close_all),
                    onClick = { confirmCloseAll = true },
                )
            }
        } else {
            null
        }
    }

    // A refused close is said out loud: a button that appears to do nothing is
    // indistinguishable from a frozen screen.
    LaunchedEffect(Unit) {
        viewModel.closeFailed.collect {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(context.getString(R.string.connections_close_failed))
        }
    }

    // Package labels are resolved once per distinct package, not per row: a
    // busy tunnel repeats the same five packages hundreds of times.
    val appLabels = remember(state.apps) {
        val manager = context.packageManager
        state.apps.associateWith { pkg ->
            runCatching {
                val info = manager.getApplicationInfo(pkg, 0)
                manager.getApplicationLabel(info).toString()
            }.getOrNull()
        }
    }

    // No bar of its own: the shell draws the title and the arrow back.
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        snackbarHost = { StarveilSnackbarHost(snackbar) },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Always occupies its 2dp slot (S1: no jump when a refresh runs).
            StarveilTopProgress(visible = state.refreshing)
            ConnectionsFiltersSection(
                state = state,
                appLabels = appLabels,
                onOnlyActive = viewModel::setOnlyActive,
                onApp = viewModel::setApp,
                onNode = viewModel::setNode,
                onRule = viewModel::setRule,
            )

            Spacer(modifier = Modifier.height(StarveilSpacing.md))

            if (state.error && state.total > 0) {
                StarveilInlineError(
                    message = stringResource(R.string.connections_error),
                    onRetry = viewModel::refresh,
                    retrying = state.refreshing,
                    modifier = Modifier.padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        bottom = StarveilSpacing.sm,
                    ),
                )
            }

            when {
                state.loading && state.total == 0 -> ConnectionsLoadingState()

                // Failed with no cache: the sentence and its retry are the
                // content, never a fake "no connections" empty state.
                state.error && state.total == 0 -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = StarveilSpacing.pageMargin),
                ) {
                    StarveilInlineError(
                        message = stringResource(R.string.connections_error),
                        onRetry = viewModel::refresh,
                        retrying = state.refreshing,
                    )
                }

                // One sentence, no second action (S1: 连接=一句说明无按钮).
                state.total == 0 -> Empty(
                    title = stringResource(R.string.connections_empty_title),
                    body = stringResource(R.string.connections_empty_body),
                    icon = StarveilIcons.Activity,
                )

                state.rows.isEmpty() -> Empty(
                    title = stringResource(R.string.connections_no_matches_title),
                    body = stringResource(R.string.connections_no_matches_body),
                    icon = StarveilIcons.Filter,
                    action = {
                        StarveilPillAction(
                            text = stringResource(R.string.connections_clear_filter),
                            onClick = viewModel::clearFilters,
                        )
                    },
                )

                else -> StarveilCard(
                    modifier = Modifier
                        // Padding first, then the card's own height: the other
                        // order made the 24dp bottom padding eat into the card
                        // and clipped the last row's second line.
                        .padding(
                            start = StarveilSpacing.pageMargin,
                            end = StarveilSpacing.pageMargin,
                            bottom = StarveilSpacing.xl,
                        )
                        // The card is as tall as its rows, not as tall as the
                        // page: a two-row table in a full-height card is a
                        // screen of empty paper.
                        .heightIn(
                            min = StarveilSpacing.secondaryRowHeight * state.rows.size.coerceAtMost(10) +
                                StarveilSpacing.md,
                        ),
                ) {
                    // No bottom content padding: the card's height is the
                    // rows' height, and padding inside the list made the last
                    // row taller than the card and clipped its second line.
                    LazyColumn {
                        items(state.rows, key = { it.id }) { row ->
                            ConnectionRow(
                                row = row,
                                nowMs = state.nowMs,
                                appLabel = appLabels[row.appPackage].orEmpty(),
                                nodeLabel = state.nodeNameByTag[row.outbound] ?: row.outbound,
                                onClick = { detail = row },
                                onClose = if (row.open) {
                                    { viewModel.closeConnection(row.id) }
                                } else {
                                    null
                                },
                            )
                            if (row != state.rows.last()) {
                                StarveilDivider(startInset = StarveilSpacing.cardInset)
                            }
                        }
                    }
                }
            }
        }
    }

    // The row's full facts, on a sheet: the rule name is the one field long
    // enough to blow up a list row, so it lives here rather than in the table.
    detail?.let { row ->
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { detail = null },
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
            ),
            containerColor = StarveilColors.card,
            shape = com.justnpcx.starveil.core.ui.theme.StarveilShapes.sheet,
        ) {
            Column(
                modifier = Modifier
                    .testTag("sheet-connection-detail")
                    .navigationBarsPadding()
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(horizontal = StarveilSpacing.pageMargin)
                    .padding(bottom = StarveilSpacing.lg)
            ) {
                Text(
                    text = ConnectionsFormat.hostText(
                        row.domain,
                        row.destination,
                        stringResource(R.string.connections_unknown_destination),
                    ),
                    style = StarveilType.dialogTitle,
                    color = StarveilColors.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                DetailLine(
                    stringResource(R.string.connections_detail_app),
                    ConnectionsFormat.appText(
                        appLabels[row.appPackage].orEmpty(),
                        row.appPackage,
                        stringResource(R.string.connections_app_system),
                    ),
                )
                DetailLine(
                    stringResource(R.string.connections_detail_destination),
                    ConnectionsFormat.destinationText(row.destination),
                )
                DetailLine(
                    stringResource(R.string.connections_detail_rule),
                    row.rule.ifBlank { stringResource(R.string.connections_rule_none) },
                )
                val detailNode = (state.nodeNameByTag[row.outbound] ?: row.outbound).trim()
                val detailOutcome = outcomeLabel(row)
                DetailLine(
                    stringResource(R.string.connections_detail_route),
                    buildList {
                        if (detailOutcome != null) add(detailOutcome)
                        if (showNode(row) && detailNode.isNotEmpty()) add(detailNode)
                    }.joinToString(" · "),
                )
                val unknown = stringResource(R.string.connections_unknown_value)
                val durationText = ConnectionsFormat.duration(row.durationMs(state.nowMs))
                    .takeUnless { it == "—" } ?: unknown
                val clockText = ConnectionsFormat.clock(row.startedAtMs, state.nowMs)
                    .takeUnless { it == "—" } ?: unknown
                DetailLine(
                    stringResource(R.string.connections_detail_traffic),
                    stringResource(
                        R.string.connections_metrics,
                        formatBytes(row.totalBytes),
                        durationText,
                    ),
                )
                DetailLine(
                    stringResource(R.string.connections_detail_started),
                    clockText,
                )
                DetailLine(
                    stringResource(R.string.connections_detail_protocol),
                    listOf(row.protocol, row.network).filter { it.isNotBlank() }.joinToString(" · "),
                )
            }
        }
    }

    // Confirmed, not one tap: closing every connection interrupts whatever is
    // in flight, and the page offers it while the tunnel looks busiest.
    if (confirmCloseAll) {
        AlertDialog(
            containerColor = StarveilColors.card,
            shape = StarveilShapes.dialog,
            onDismissRequest = { confirmCloseAll = false },
            title = { Text(stringResource(R.string.connections_close_all_confirm_title)) },
            text = { Text(stringResource(R.string.connections_close_all_confirm_body)) },
            confirmButton = {
                StarveilDialogActions(
                    confirmLabel = stringResource(R.string.connections_close_all),
                    onConfirm = {
                        confirmCloseAll = false
                        viewModel.closeAll()
                    },
                    dismissLabel = stringResource(R.string.settings_cancel),
                    onDismiss = { confirmCloseAll = false },
                    destructive = true,
                )
            },
        )
    }
}

/**
 * One connection: when, who, where, which rule, which node, how much, how long.
 *
 * Three lines rather than a table of eight columns: a phone is 1080 px wide and
 * a table that needs a horizontal scroll hides exactly the column someone
 * opened the screen to read.
 */
@Composable
private fun ConnectionRow(
    row: ConnectionDetail,
    nowMs: Long,
    appLabel: String,
    nodeLabel: String,
    onClick: () -> Unit,
    /** Non-null only for a row that is still open: closed rows cannot be. */
    onClose: (() -> Unit)?,
) {
    val host = ConnectionsFormat.hostText(
        row.domain,
        row.destination,
        stringResource(R.string.connections_unknown_destination),
    )
    val app = ConnectionsFormat.appText(
        appLabel,
        row.appPackage,
        stringResource(R.string.connections_app_system),
    )
    val showNode = showNode(row)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(
                start = StarveilSpacing.cardInset,
                end = StarveilSpacing.sm,
                top = StarveilSpacing.xs,
                bottom = StarveilSpacing.xs,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            MiddleEllipsisText(
                text = host,
                style = StarveilType.rowSub,
                color = StarveilColors.ink,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val outcome = outcomeLabel(row)
                val nodeText = if (showNode) nodeLabel.trim() else ""
                // Structured subline: the status word stays whole, app and node
                // give up width first (S1).
                SegmentedSubline(
                    segments = buildList {
                        add(SublineSegment(app, StarveilType.tech, StarveilColors.ink2, role = SublineRole.PRIMARY))
                        if (outcome != null) {
                            add(
                                SublineSegment(
                                    text = outcome,
                                    style = StarveilType.tech,
                                    color = outcomeColour(row),
                                    role = SublineRole.SHORT,
                                    wideIsPrimary = true,
                                ),
                            )
                        }
                        if (nodeText.isNotEmpty()) {
                            add(SublineSegment(nodeText, StarveilType.tech, StarveilColors.ink2, role = SublineRole.TARGET))
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                Text(
                    text = formatBytes(row.totalBytes),
                    style = StarveilType.tech.copy(
                        fontFeatureSettings = "tnum",
                        letterSpacing = 0.sp,
                    ),
                    color = StarveilColors.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(min = StarveilSpacing.pillWidth),
                )
            }
        }
        // The close slot is always reserved: a row that grows when its button
        // appears pushes every row below it.
        if (onClose != null) {
            StarveilIconAction(
                icon = StarveilIcons.Close,
                contentDescription = stringResource(R.string.connections_close_action),
                onClick = onClose,
                tint = StarveilColors.ink2,
            )
        } else {
            Spacer(modifier = Modifier.size(StarveilSpacing.touchTarget))
        }
    }
}
private fun showNode(row: ConnectionDetail): Boolean =
    row.outboundType.lowercase() !in setOf("direct", "block")

@Composable
private fun outcomeLabel(row: ConnectionDetail): String? = when {
    row.outboundType.isBlank() -> null
    row.outboundType.lowercase() == "direct" -> stringResource(R.string.connections_outcome_direct)
    row.outboundType.lowercase() == "block" -> stringResource(R.string.connections_outcome_block)
    else -> stringResource(R.string.connections_outcome_proxy)
}

@Composable
private fun outcomeColour(row: ConnectionDetail): androidx.compose.ui.graphics.Color =
    when (row.outboundType.lowercase()) {
        "direct" -> StarveilColors.ok
        "block" -> StarveilColors.err
        else -> StarveilColors.selInk
    }

/** One label/value pair on the detail sheet. The value may wrap. */
@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = StarveilSpacing.xs),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = StarveilType.rowSub,
            color = StarveilColors.ink2,
            modifier = Modifier.widthIn(min = StarveilSpacing.detailLabel),
        )
        Text(
            text = value.ifBlank { stringResource(R.string.connections_unknown_value) },
            style = StarveilType.rowSub,
            color = StarveilColors.ink,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * The live/all switch and the three filters.
 *
 * At 1.0/1.3 the three filters share one equal-width row. From fontScale 1.5
 * they move to a FlowRow at their own width: three equal columns at 2.0 left
 * each label ~100dp, and "App: any / Node: any / Rule: any" all collapsed to
 * "App:..." before the menu could even be opened.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ConnectionsFiltersSection(
    state: ConnectionsUiState,
    appLabels: Map<String, String?>,
    onOnlyActive: (Boolean) -> Unit,
    onApp: (String?) -> Unit,
    onNode: (String?) -> Unit,
    onRule: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val largeFont = LocalDensity.current.fontScale >= 1.5f
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = StarveilSpacing.pageMargin,
                end = StarveilSpacing.pageMargin,
                // The 2dp progress slot above is part of the secondary 12dp
                // title-to-content gap (A z45①).
                top = StarveilSpacing.secondaryTitleToContent - StarveilSpacing.topProgressHeight,
            ),
    ) {
        StarveilSegmented(
            options = listOf(
                stringResource(R.string.connections_filter_active),
                stringResource(R.string.connections_filter_all),
            ),
            selectedIndex = if (state.filters.onlyActive) 0 else 1,
            onSelect = { index -> onOnlyActive(index == 0) },
            modifier = Modifier.testTag("connections-filter-segmented"),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.controlStack))
        val appMenu: @Composable (Modifier, Boolean) -> Unit = { m, fill ->
            FilterMenu(
                label = stringResource(R.string.connections_filter_app),
                value = state.filters.app,
                options = state.apps,
                display = { appLabels[it] ?: it },
                onSelect = onApp,
                modifier = m,
                fillWidth = fill,
            )
        }
        val nodeMenu: @Composable (Modifier, Boolean) -> Unit = { m, fill ->
            FilterMenu(
                label = stringResource(R.string.connections_filter_node),
                value = state.filters.node,
                options = state.nodes,
                display = { state.nodeNameByTag[it] ?: it },
                onSelect = onNode,
                modifier = m,
                fillWidth = fill,
            )
        }
        val ruleMenu: @Composable (Modifier, Boolean) -> Unit = { m, fill ->
            FilterMenu(
                label = stringResource(R.string.connections_filter_rule),
                value = state.filters.rule,
                options = state.rules,
                display = { if (it.isBlank()) stringResource(R.string.connections_rule_none) else it },
                onSelect = onRule,
                modifier = m,
                fillWidth = fill,
            )
        }
        if (largeFont) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
            ) {
                appMenu(Modifier, false)
                nodeMenu(Modifier, false)
                ruleMenu(Modifier, false)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
            ) {
                appMenu(Modifier.weight(1f), true)
                nodeMenu(Modifier.weight(1f), true)
                ruleMenu(Modifier.weight(1f), true)
            }
        }
    }
}

/**
 * A filter as a chip that opens its values.
 *
 * A chip rather than a dropdown row of its own: three dropdown rows would take
 * a third of the screen before the first connection, and the values are only
 * interesting once there is something to narrow.
 */
@Composable
internal fun FilterMenu(
    label: String,
    value: String?,
    options: List<String>,
    display: @Composable (String) -> String,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        StarveilChip(
            label = if (value == null) label else display(value),
            selected = value != null,
            onClick = { open = true },
            fillWidth = fillWidth,
            trailingIcon = com.justnpcx.starveil.core.ui.icons.StarveilIcons.ChevronDown,
        )
        com.justnpcx.starveil.core.ui.components.StarveilMoreMenu(
            expanded = open,
            onDismissRequest = { open = false },
            // The anchor is the full-width chip, not a 48dp icon: Material's
            // default start alignment is right for a wide anchor.
            anchorWidth = com.justnpcx.starveil.core.ui.theme.StarveilSpacing.menuWidth,
        ) {
            StarveilDropdownMenuItem(
                text = { Text(stringResource(R.string.connections_filter_any)) },
                onClick = {
                    open = false
                    onSelect(null)
                },
            )
            options.forEach { option ->
                StarveilDropdownMenuItem(
                    text = { Text(display(option), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        open = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun ConnectionsLoadingState() {
    val alpha = rememberSkeletonAlpha()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = StarveilSpacing.pageMargin),
    ) {
        StarveilCard {
            repeat(6) { index ->
                if (index > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.secondaryRowHeight)
                        .padding(horizontal = StarveilSpacing.cardInset),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        StarveilSkeletonBlock(
                            alpha = alpha,
                            modifier = Modifier
                                .fillMaxWidth(if (index % 2 == 0) 0.52f else 0.38f)
                                .height(StarveilSpacing.skeletonTitleHeight),
                        )
                        Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
                        StarveilSkeletonBlock(
                            alpha = alpha,
                            modifier = Modifier
                                .fillMaxWidth(0.78f)
                                .height(StarveilSpacing.skeletonLineHeight),
                        )
                    }
                    Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                    StarveilSkeletonBlock(
                        alpha = alpha,
                        modifier = Modifier
                            .width(StarveilSpacing.pillWidth)
                            .height(StarveilSpacing.skeletonLineHeight),
                    )
                }
            }
        }
    }
}

@Composable
private fun Empty(
    title: String,
    body: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
) {
    EmptyState(
        title = title,
        body = body,
        icon = icon,
        centered = true,
        action = action,
    )
}


private val BYTE_UNITS = listOf("B", "KB", "MB", "GB")

private fun formatBytes(bytes: Long): String {
    // The counters are sums of deltas the kernel reports; a negative total is
    // not a size, and "‑1 B" would read as a corrupted row rather than as the
    // missing data it is.
    if (bytes <= 0L) return "0 B"
    var value = bytes.toDouble()
    for ((index, unit) in BYTE_UNITS.withIndex()) {
        val last = index == BYTE_UNITS.lastIndex
        if (value < 1024 || last) {
            return if (index == 0) {
                "${value.toLong()} $unit"
            } else {
                String.format(Locale.US, "%.1f %s", value, unit)
            }
        }
        value /= 1024
    }
    return "$bytes B"
}

