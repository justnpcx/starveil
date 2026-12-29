package com.justnpcx.starveil.feature.logs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.model.AppLogLevel
import com.justnpcx.starveil.core.model.AppLogLine
import com.justnpcx.starveil.core.ui.components.StarveilEmptyState
import com.justnpcx.starveil.core.ui.components.LocalTopBarActions
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilChip
import com.justnpcx.starveil.core.ui.components.StarveilChipRow
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilInlineError
import com.justnpcx.starveil.core.ui.components.StarveilSearchField
import com.justnpcx.starveil.core.ui.components.StarveilSkeletonBlock
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.components.StarveilTopProgress
import com.justnpcx.starveil.core.ui.components.rememberSkeletonAlpha
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.writeClipboard
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

/** How long the export button says "Copied" before reverting. */
private const val COPIED_FEEDBACK_MS = 2_000L

/**
 * Logs — the kernel's log lines, newest first, with a level filter, a text
 * search and a redacted export.
 *
 * The lines are bare on the page: no card, no row rules. A log is a column of
 * text, and boxing it would put an edge between the reader and the only thing
 * on the screen.
 */
@Composable
fun LogsScreen(
    viewModel: LogsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LogsContent(
        state = state,
        onQueryChange = viewModel::setQuery,
        onToggleLevel = viewModel::toggleLevel,
        onRefresh = viewModel::refresh,
        onClearFilters = viewModel::clearFilters,
    )
}

/**
 * The page without its ViewModel: state in, events out. Internal so the
 * layout tests can drive every state (loading / empty / lines / error /
 * no-match) at each font scale without a Hilt graph.
 */
@Composable
internal fun LogsContent(
    state: LogsUiState,
    onQueryChange: (String) -> Unit,
    onToggleLevel: (AppLogLevel) -> Unit,
    onRefresh: () -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    // The button itself carries the confirmation, so a copy needs no extra
    // banner. The counter lets a second tap restart the timer.
    var copySignal by remember { mutableIntStateOf(0) }
    var showCopied by remember { mutableStateOf(false) }
    LaunchedEffect(copySignal) {
        if (copySignal == 0) return@LaunchedEffect
        showCopied = true
        delay(COPIED_FEEDBACK_MS)
        showCopied = false
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Always occupies its slot; a refresh over cached lines runs here.
        StarveilTopProgress(visible = state.refreshing)
        // The copy action belongs in the shell's bar, next to the title it
        // exports: a row of its own only pushed the list down.
        val topBar = LocalTopBarActions.current
        DisposableEffect(topBar) {
            onDispose { topBar?.content = null }
        }
        // Re-assigned every composition: a bar filled once captured the first
        // frame's empty list and stayed disabled after lines arrived.
        SideEffect {
            topBar?.content = {
                StarveilPillAction(
                    text = stringResource(
                        if (showCopied) R.string.logs_copied else R.string.logs_copy,
                    ),
                    onClick = {
                        writeClipboard(context, exportText(state.lines), "Starveil logs")
                        copySignal++
                    },
                    enabled = state.lines.isNotEmpty(),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    // The 2dp progress slot above already sits at the top of
                    // the page; the search field's top lands on the secondary
                    // 12dp line (A z45①).
                    top = StarveilSpacing.secondaryTitleToContent - StarveilSpacing.topProgressHeight,
                    bottom = StarveilSpacing.controlStack,
                ),
        ) {
            StarveilSearchField(
                value = state.query,
                onValueChange = onQueryChange,
                placeholder = stringResource(R.string.logs_search_hint),
                modifier = Modifier.testTag("logs-search"),
            )
        }

        // Five chips: at fontScale 1.0 they share one equal-width row (328dp
        // available, 4dp gaps, 62.4dp each). From fontScale 1.3 they scroll
        // horizontally at their intrinsic width so DEBUG/WARN/ERROR are never
        // truncated, and the selected chip is scrolled into view.
        val fontScale = LocalDensity.current.fontScale
        if (fontScale >= 1.3f) {
            LogLevelChipsScrolling(
                levelFilter = state.levelFilter,
                onToggle = onToggleLevel,
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("logs-chips")
                    .padding(horizontal = StarveilSpacing.pageMargin),
                horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
            ) {
                StarveilChip(
                    label = stringResource(R.string.logs_filter_all),
                    selected = state.levelFilter == null,
                    onClick = { state.levelFilter?.let(onToggleLevel) },
                    modifier = Modifier.weight(1f).testTag("log-chip-all"),
                    fillWidth = true,
                )
                AppLogLevel.entries.forEach { level ->
                    StarveilChip(
                        label = level.name,
                        selected = state.levelFilter == level,
                        onClick = { onToggleLevel(level) },
                        modifier = Modifier.weight(1f).testTag("log-chip-${level.name}"),
                        fillWidth = true,
                    )
                }
            }
        }

        val (timeColumnWidth, levelColumnWidth) = rememberLogColumnWidths()

        if (state.error && state.totalLines > 0) {
            StarveilInlineError(
                message = stringResource(R.string.logs_error),
                onRetry = onRefresh,
                retrying = state.refreshing,
                modifier = Modifier.padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    bottom = StarveilSpacing.sm,
                ),
            )
        }

        when {
            state.loading && state.totalLines == 0 -> LogsLoadingState(timeColumnWidth, levelColumnWidth)

            // Failed with no cache: the sentence and its retry are the page,
            // never a fake "no logs" empty state.
            state.error && state.totalLines == 0 -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("logs-error")
                    .padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        top = StarveilSpacing.sm,
                    ),
            ) {
                StarveilInlineError(
                    message = stringResource(R.string.logs_error),
                    onRetry = onRefresh,
                    retrying = state.refreshing,
                )
            }

            state.isEmpty -> StarveilEmptyState(
                modifier = Modifier
                    .padding(horizontal = StarveilSpacing.pageMargin)
                    .testTag("logs-empty"),
                title = stringResource(R.string.logs_empty_title),
                body = stringResource(R.string.logs_empty_body),
                icon = StarveilIcons.Terminal,
                action = {
                    StarveilButton(
                        text = stringResource(R.string.logs_refresh),
                        onClick = onRefresh,
                        secondary = true,
                    )
                },
            )

            // Lines exist but the filter hides them — say so, rather than
            // reusing the "nothing yet" copy, which would be a lie.
            state.hasNoMatches -> StarveilEmptyState(
                modifier = Modifier
                    .padding(horizontal = StarveilSpacing.pageMargin)
                    .testTag("logs-nomatch"),
                title = stringResource(R.string.logs_no_matches_title),
                body = stringResource(R.string.logs_no_matches_body),
                icon = StarveilIcons.Search,
                action = {
                    StarveilPillAction(
                        text = stringResource(R.string.logs_clear_filter),
                        onClick = onClearFilters,
                    )
                },
            )

            else -> {
                // A reader who has scrolled into the log keeps their place:
                // new lines arrive at the top, so the index they are reading
                // moves by exactly that many.
                val listState = rememberLazyListState()
                var previousCount by remember { mutableIntStateOf(state.lines.size) }
                LaunchedEffect(state.lines.size) {
                    val added = state.lines.size - previousCount
                    previousCount = state.lines.size
                    if (added > 0 && listState.firstVisibleItemIndex > 0) {
                        listState.scrollToItem(listState.firstVisibleItemIndex + added)
                    }
                }
                LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().testTag("logs-list"),
                // No row rules and no spacing between lines: the line height is
                // the rhythm, and a divider every 19dp would be a stripe.
                contentPadding = PaddingValues(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.controlStack,
                    bottom = StarveilSpacing.xxl,
                ),
            ) {
                // Keyed on the line's own id. A key built from the timestamp and
                // the text is not unique — sing-box can log the same line twice
                // in one millisecond — and a duplicate key throws.
                    itemsIndexed(state.lines, key = { _, line -> line.seq }) { index, line ->
                        LogRow(line, timeColumnWidth, levelColumnWidth)
                        if (index < state.lines.lastIndex) {
                            StarveilDivider(startInset = 0.dp, endInset = 0.dp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * The first read's placeholder: the same three columns as a log line, static
 * (S1: one static skeleton everywhere, no shimmer).
 */
@Composable
private fun LogsLoadingState(
    timeColumnWidth: Dp,
    levelColumnWidth: Dp,
) {
    val alpha = rememberSkeletonAlpha()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("logs-loading")
            .padding(
                start = StarveilSpacing.pageMargin,
                end = StarveilSpacing.pageMargin,
                top = StarveilSpacing.sm,
            ),
    ) {
        repeat(8) { index ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = StarveilSpacing.xs),
                horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StarveilSkeletonBlock(
                    alpha = alpha,
                    modifier = Modifier
                        .width(timeColumnWidth)
                        .height(StarveilSpacing.skeletonLineHeight),
                )
                StarveilSkeletonBlock(
                    alpha = alpha,
                    modifier = Modifier
                        .width(levelColumnWidth)
                        .height(StarveilSpacing.skeletonLineHeight),
                )
                StarveilSkeletonBlock(
                    alpha = alpha,
                    modifier = Modifier
                        .weight(if (index % 3 == 0) 0.62f else 1f)
                        .height(StarveilSpacing.skeletonLineHeight),
                )
            }
        }
    }
}

/**
 * One line, in three fixed columns: time, level, message.
 *
 * The time is the narrowest column and never grows (HH:mm:ss, monospace); the
 * level is one letter in its own slot so a WARN row does not shift the text
 * column; the message owns the rest and is the only thing allowed to wrap,
 * with its continuation lines starting at the same left edge. A data row on
 * this page is a log line, not a table cell: wrapping is the point.
 */
@Composable
private fun LogRow(
    line: AppLogLine,
    timeColumnWidth: Dp,
    levelColumnWidth: Dp,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = StarveilSpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = TIME_FORMAT.format(Instant.ofEpochMilli(line.timestampMs).atZone(ZoneId.systemDefault())),
            style = StarveilType.mono,
            color = StarveilColors.ink2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(timeColumnWidth),
        )
        Text(
            // The level is a letter, not a badge: a coloured block behind a
            // one-character label is a stripe of colour down the page.
            text = line.level.name.take(1),
            style = StarveilType.mono,
            color = line.level.colour(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(levelColumnWidth),
        )
        Text(
            text = line.message,
            style = StarveilType.mono,
            color = StarveilColors.ink2,
            modifier = Modifier
                .weight(1f)
                .widthIn(min = StarveilSpacing.logMessageColumnMin),
        )
    }
}

/** E3: time and level columns are max(fixed minimum, measured text width). */
@Composable
private fun rememberLogColumnWidths(): Pair<Dp, Dp> {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = StarveilType.mono
    val timeWidth = remember(density, style) {
        with(density) {
            maxOf(
                StarveilSpacing.logTimeColumn,
                measurer.measure("00:00:00", style, maxLines = 1, softWrap = false).size.width.toDp(),
            )
        }
    }
    val levelWidth = remember(density, style) {
        with(density) {
            val widest = AppLogLevel.entries.maxOf {
                measurer.measure(it.name.take(1), style, maxLines = 1, softWrap = false).size.width
            }
            maxOf(StarveilSpacing.logLevelColumn, widest.toDp())
        }
    }
    return timeWidth to levelWidth
}

/** E3: large-font chip row — intrinsic widths, horizontal scroll, edge fade. */
@Composable
private fun LogLevelChipsScrolling(
    levelFilter: AppLogLevel?,
    onToggle: (AppLogLevel) -> Unit,
) {
    val listState = rememberLazyListState()
    val fontScale = LocalDensity.current.fontScale
    val selectedIndex = if (levelFilter == null) 0 else levelFilter.ordinal + 1
    LaunchedEffect(selectedIndex, fontScale) {
        listState.scrollToItem(selectedIndex)
    }
    Box(modifier = Modifier.fillMaxWidth().testTag("logs-chips")) {
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth().testTag("logs-chips-row"),
            contentPadding = PaddingValues(
                horizontal = StarveilSpacing.pageMargin,
            ),
            horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
        ) {
            item {
                StarveilChip(
                    label = stringResource(R.string.logs_filter_all),
                    selected = levelFilter == null,
                    onClick = { levelFilter?.let(onToggle) },
                    modifier = Modifier.testTag("log-chip-all"),
                )
            }
            items(AppLogLevel.entries) { level ->
                StarveilChip(
                    label = level.name,
                    selected = levelFilter == level,
                    onClick = { onToggle(level) },
                    modifier = Modifier.testTag("log-chip-${level.name}"),
                )
            }
        }
        // The fades sit in a matchParentSize layer, so they take the row's
        // measured height without making the Box claim the rest of the page:
        // a fillMaxHeight overlay as a direct child sized the Box to the
        // Column's remaining height, and the content below got 0dp.
        Box(modifier = Modifier.matchParentSize()) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(StarveilSpacing.pageMargin)
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            listOf(StarveilColors.bg, Color.Transparent),
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(StarveilSpacing.pageMargin)
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, StarveilColors.bg),
                        ),
                    ),
            )
        }
    }
}

/**
 * The lines as plain text, oldest first — what a log file looks like. The
 * caller passes the currently visible lines (already filtered), so what is
 * copied is what is on screen.
 *
 * Redaction happens before a line reaches the stream, so this cannot export a
 * credential even if the kernel printed one.
 */
private fun exportText(lines: List<AppLogLine>): String =
    lines.asReversed().joinToString("\n") { line ->
        val time = TIME_FORMAT.format(Instant.ofEpochMilli(line.timestampMs).atZone(ZoneId.systemDefault()))
        "$time ${line.level.name.take(1)} ${line.message}"
    }

/** The level as a word colour: DEBUG dim, INFO secondary, WARN amber, ERROR red. */
@Composable
private fun AppLogLevel.colour(): Color = when (this) {
    AppLogLevel.DEBUG -> StarveilColors.ink2
    AppLogLevel.INFO -> StarveilColors.ink2
    AppLogLevel.WARN -> StarveilColors.warn
    AppLogLevel.ERROR -> StarveilColors.err
}
