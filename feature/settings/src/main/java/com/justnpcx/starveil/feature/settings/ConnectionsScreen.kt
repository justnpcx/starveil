package com.justnpcx.starveil.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.model.ConnectionDetail
import com.justnpcx.starveil.core.ui.components.EmptyState
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilChip
import com.justnpcx.starveil.core.ui.components.StarveilChipRow
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.LocalTopBarActions
import com.justnpcx.starveil.core.ui.components.MiddleEllipsisText
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.StarveilSnackbarHost
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import java.util.Locale
import com.justnpcx.starveil.core.ui.components.StarveilTextButton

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
                StarveilTextButton(onClick = { confirmCloseAll = true }) {
                    Text(stringResource(R.string.connections_close_all))
                }
            }
        } else {
            null
        }
    }

    // A refused close is said out loud: a button that appears to do nothing is
    // indistinguishable from a frozen screen.
    LaunchedEffect(Unit) {
        viewModel.closeFailed.collect {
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
            // The same row component the node list uses: one geometry, one set
            // of edge fades, one place to change it. The row used to be a plain
            // scrolling Row padded from the inside, which put its first chip on
            // the page margin but let the last one be cut by the screen edge.
            StarveilChipRow {
                StarveilChip(
                    label = stringResource(R.string.connections_filter_active),
                    selected = state.filters.onlyActive,
                    onClick = { viewModel.setOnlyActive(true) },
                )
                StarveilChip(
                    label = stringResource(R.string.connections_filter_all),
                    selected = !state.filters.onlyActive,
                    onClick = { viewModel.setOnlyActive(false) },
                )
                FilterMenu(
                    label = stringResource(R.string.connections_filter_app),
                    value = state.filters.app,
                    options = state.apps,
                    display = { appLabels[it] ?: it },
                    onSelect = viewModel::setApp,
                )
                FilterMenu(
                    label = stringResource(R.string.connections_filter_node),
                    value = state.filters.node,
                    options = state.nodes,
                    display = { state.nodeNameByTag[it] ?: it },
                    onSelect = viewModel::setNode,
                )
                FilterMenu(
                    label = stringResource(R.string.connections_filter_rule),
                    value = state.filters.rule,
                    options = state.rules,
                    display = { if (it.isBlank()) stringResource(R.string.connections_rule_none) else it },
                    onSelect = viewModel::setRule,
                )
            }

            Spacer(modifier = Modifier.height(StarveilSpacing.md))

            when {
                state.total == 0 -> Empty(
                    title = stringResource(R.string.connections_empty_title),
                    body = stringResource(R.string.connections_empty_body),
                )

                state.rows.isEmpty() -> Empty(
                    title = stringResource(R.string.connections_no_matches_title),
                    body = stringResource(R.string.connections_no_matches_body),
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
                        .height(
                            StarveilSpacing.rowHeight * state.rows.size.coerceAtMost(10) +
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
                                StarveilDivider(startInset = StarveilSpacing.lg)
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
                skipPartiallyExpanded = false,
            ),
            containerColor = StarveilColors.card,
            shape = com.justnpcx.starveil.core.ui.theme.StarveilShapes.sheet,
        ) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = StarveilSpacing.pageMargin)
                    .padding(bottom = StarveilSpacing.xl),
            ) {
                Text(
                    text = row.label.ifBlank { row.destination },
                    style = StarveilType.title,
                    color = StarveilColors.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                DetailLine(
                    stringResource(R.string.connections_detail_app),
                    appLabels[row.appPackage].orEmpty().ifBlank { "—" },
                )
                DetailLine(
                    stringResource(R.string.connections_detail_destination),
                    row.destination,
                )
                DetailLine(
                    stringResource(R.string.connections_detail_rule),
                    row.rule.ifBlank { stringResource(R.string.connections_rule_none) },
                )
                DetailLine(
                    stringResource(R.string.connections_detail_route),
                    if (row.outboundType.lowercase() in setOf("direct", "block")) {
                        outcomeLabel(row)
                    } else {
                        outcomeLabel(row) + " · " + (state.nodeNameByTag[row.outbound] ?: row.outbound)
                    },
                )
                DetailLine(
                    stringResource(R.string.connections_detail_traffic),
                    stringResource(
                        R.string.connections_metrics,
                        formatBytes(row.totalBytes),
                        ConnectionsFormat.duration(row.durationMs(state.nowMs)),
                    ),
                )
                DetailLine(
                    stringResource(R.string.connections_detail_started),
                    ConnectionsFormat.clock(row.startedAtMs, state.nowMs),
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
            onDismissRequest = { confirmCloseAll = false },
            title = { Text(stringResource(R.string.connections_close_all_confirm_title)) },
            text = { Text(stringResource(R.string.connections_close_all_confirm_body)) },
            confirmButton = {
                StarveilTextButton(
                    onClick = {
                        confirmCloseAll = false
                        viewModel.closeAll()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.connections_close_all),
                        color = StarveilColors.accent,
                    )
                }
            },
            dismissButton = {
                StarveilTextButton(onClick = { confirmCloseAll = false }) {
                    Text(text = stringResource(R.string.settings_cancel))
                }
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Exact, not a floor: the 48dp close target plus padding was
            // making a "56dp" row 64dp, which clipped the second line once
            // the card was sized from the row count.
            .height(StarveilSpacing.rowHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(
                start = StarveilSpacing.lg,
                end = StarveilSpacing.sm,
                // 4dp, not 8: the 48dp close target plus 8 would make the
                // row 64dp and clip the second line at the card's edge.
                top = StarveilSpacing.xs,
                bottom = StarveilSpacing.xs,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // When the app is known it names the row; when attribution is
                // missing, the destination (sniffed domain or address) is the
                // subject — never a wall of "Unknown app".
                MiddleEllipsisText(
                    text = appLabel.ifBlank {
                        row.label.ifBlank { row.destination }
                    }.ifBlank { "—" },
                    style = StarveilType.body,
                    color = StarveilColors.ink,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                Text(
                    text = stringResource(
                        if (row.open) R.string.connections_status_open
                        else R.string.connections_status_closed,
                    ),
                    style = StarveilType.techSmall,
                    color = if (row.open) StarveilColors.ok else StarveilColors.ink2,
                    maxLines = 1,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(StarveilSpacing.statusColumn),
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = outcomeLabel(row),
                    style = StarveilType.techSmall,
                    color = outcomeColour(row),
                    maxLines = 1,
                )
                // A direct or blocked connection has no node; printing the
                // outbound tag there read "Direct · direct".
                val showNode = row.outboundType.lowercase() !in setOf("direct", "block")
                if (showNode) {
                    Spacer(modifier = Modifier.width(StarveilSpacing.xs))
                    Text(
                        text = "· " + nodeLabel,
                        style = StarveilType.techSmall,
                        color = StarveilColors.ink2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                Text(
                    text = formatBytes(row.totalBytes),
                    style = StarveilType.techSmall.copy(fontFeatureSettings = "tnum"),
                    color = StarveilColors.ink2,
                    maxLines = 1,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(StarveilSpacing.pillWidth),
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

@Composable
private fun outcomeLabel(row: ConnectionDetail): String = when (row.outboundType.lowercase()) {
    "direct" -> stringResource(R.string.connections_outcome_direct)
    "block" -> stringResource(R.string.connections_outcome_block)
    else -> stringResource(R.string.connections_outcome_proxy)
}

@Composable
private fun outcomeColour(row: ConnectionDetail): androidx.compose.ui.graphics.Color =
    when (row.outboundType.lowercase()) {
        "direct" -> StarveilColors.ok
        "block" -> StarveilColors.errText
        else -> StarveilColors.accent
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
            style = StarveilType.label,
            color = StarveilColors.ink2,
            modifier = Modifier.width(StarveilSpacing.detailLabel),
        )
        Text(
            text = value.ifBlank { "—" },
            style = StarveilType.label,
            color = StarveilColors.ink,
            modifier = Modifier.weight(1f),
        )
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
private fun FilterMenu(
    label: String,
    value: String?,
    options: List<String>,
    display: @Composable (String) -> String,
    onSelect: (String?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        StarveilChip(
            label = if (value == null) label else display(value),
            selected = value != null,
            onClick = { open = true },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.connections_filter_any)) },
                onClick = {
                    open = false
                    onSelect(null)
                },
            )
            options.forEach { option ->
                DropdownMenuItem(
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
private fun Empty(title: String, body: String) {
    EmptyState(
        title = title,
        body = body,
        modifier = Modifier.padding(vertical = StarveilSpacing.xl),
        centered = true,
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

