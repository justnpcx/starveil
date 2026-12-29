package com.justnpcx.starveil.feature.rules

import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.model.FlowOutcome
import com.justnpcx.starveil.core.model.FlowRecord
import com.justnpcx.starveil.core.ui.components.StarveilEmptyState
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilChip
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.components.StarveilSearchField
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.MonoFamily
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The ring capacity in the kernel flow log. The page never asks for more than
 * the kernel keeps, and says so in the footer.
 */
private const val FLOW_VISIBLE_LIMIT = 100

/** C2: the outcome filter on the flow page; "all" means no filter. */
private enum class FlowFilter(val labelRes: Int, val outcome: FlowOutcome?) {
    ALL(R.string.rules_flow_filter_all, null),
    DIRECT(R.string.rules_action_direct, FlowOutcome.DIRECT),
    PROXY(R.string.rules_action_proxy, FlowOutcome.PROXY),
    BLOCK(R.string.rules_action_block, FlowOutcome.BLOCK),
}

/**
 * Every routing decision the kernel reported, on its own page.
 *
 * C2: search stays, with a four-way outcome filter on top (equal-width chips,
 * 36dp capsule / 48dp target, selected = accentStrong with white text). The
 * filter and the search combine; a no-match state clears both. The footer says
 * the list is the latest 100 only, in every state. Per-app filtering is not
 * offered because FlowRecord carries no app field (declared out of scope).
 */
@Composable
fun FlowScreen(
    viewModel: RulesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var filterName by rememberSaveable { mutableStateOf(FlowFilter.ALL.name) }
    val filter = FlowFilter.valueOf(filterName)

    val records = remember(state.recentFlow, query, filter) {
        filterFlow(state.recentFlow, query, filter.outcome)
    }
    val empty = flowEmpty(state.recentFlow.isNotEmpty(), records.size)
    val noMatch = empty == FlowEmpty.NO_MATCH

    Column(modifier = Modifier.fillMaxSize()) {
        StarveilSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(R.string.rules_flow_search_hint),
            modifier = Modifier.padding(
                start = StarveilSpacing.pageMargin,
                end = StarveilSpacing.pageMargin,
                top = StarveilSpacing.secondaryTitleToContent,
                bottom = StarveilSpacing.controlStack,
            ).testTag("flow-search"),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    bottom = StarveilSpacing.controlStack,
                ),
            horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
        ) {
            FlowFilter.entries.forEach { candidate ->
                StarveilChip(
                    label = stringResource(candidate.labelRes),
                    selected = filter == candidate,
                    onClick = { filterName = candidate.name },
                    fillWidth = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (records.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                StarveilEmptyState(
                    modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin),
                    title = stringResource(
                        if (!noMatch) {
                            R.string.rules_flow_empty_title
                        } else {
                            R.string.rules_flow_no_match_title
                        },
                    ),
                    body = stringResource(
                        if (!noMatch) {
                            R.string.rules_flow_empty
                        } else {
                            R.string.rules_flow_no_match_body
                        },
                    ),
                    icon = if (noMatch) {
                        StarveilIcons.Search
                    } else {
                        StarveilIcons.Activity
                    },
                    action = if (noMatch) {
                        {
                            StarveilPillAction(
                                text = stringResource(R.string.rules_flow_clear_filters),
                                onClick = {
                                    query = ""
                                    filterName = FlowFilter.ALL.name
                                },
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        } else {
            StarveilCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        bottom = StarveilSpacing.sm,
                    ),
            ) {
                LazyColumn {
                    itemsIndexed(records, key = { _, record -> record.connectionId }) { index, record ->
                        FlowDetailRow(record)
                        if (index < records.lastIndex) {
                            StarveilDivider(startInset = StarveilSpacing.cardInset)
                        }
                    }
                }
            }
        }

        // Always present, including the empty and no-match states.
        Text(
            text = stringResource(R.string.rules_flow_limit_footer, FLOW_VISIBLE_LIMIT),
            style = StarveilType.footnote,
            color = StarveilColors.ink2,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    bottom = StarveilSpacing.sm,
                ),
        )
    }
}

/** C2: which empty state the flow page is in, if any. */
internal enum class FlowEmpty { NONE, NO_RECORDS, NO_MATCH }

internal fun flowEmpty(hasRecords: Boolean, filteredSize: Int): FlowEmpty = when {
    !hasRecords -> FlowEmpty.NO_RECORDS
    filteredSize == 0 -> FlowEmpty.NO_MATCH
    else -> FlowEmpty.NONE
}

/** C2: the filter and search combine; an outcome filter is optional. */
internal fun filterFlow(
    records: List<FlowRecord>,
    query: String,
    outcome: FlowOutcome?,
): List<FlowRecord> {
    val needle = query.trim()
    return records.filter { record ->
        (outcome == null || record.outcome == outcome) &&
            (
                needle.isEmpty() ||
                    record.label.contains(needle, ignoreCase = true) ||
                    record.destination.contains(needle, ignoreCase = true) ||
                    record.rule.contains(needle, ignoreCase = true)
                )
    }
}

/** One 56dp data row: time, destination/rule (main + sub), outcome. */
@Composable
private fun FlowDetailRow(record: FlowRecord) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = FLOW_DETAIL_TIME.format(
                Instant.ofEpochMilli(record.createdAtMs).atZone(ZoneId.systemDefault()),
            ),
            style = StarveilType.tech,
            fontFamily = MonoFamily,
            color = StarveilColors.ink2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(min = StarveilSpacing.pillWidth),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = record.label,
                style = StarveilType.rowSub,
                color = StarveilColors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
            Text(
                text = record.rule.ifBlank {
                    stringResource(R.string.rules_flow_default_rule)
                },
                style = StarveilType.footnote,
                color = StarveilColors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
        // The outcome is a fixed word in a fixed slot: a row that elided
        // "block" would be a row that hid the answer.
        Text(
            text = stringResource(record.outcome.labelRes()),
            style = StarveilType.tech,
            color = record.outcome.colour(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = StarveilSpacing.touchTarget),
        )
    }
}

@Composable
private fun FlowOutcome.labelRes(): Int = when (this) {
    FlowOutcome.PROXY -> R.string.rules_action_proxy
    FlowOutcome.DIRECT -> R.string.rules_action_direct
    FlowOutcome.BLOCK -> R.string.rules_action_block
}

@Composable
private fun FlowOutcome.colour(): androidx.compose.ui.graphics.Color = when (this) {
    FlowOutcome.PROXY -> StarveilColors.selInk
    FlowOutcome.DIRECT -> StarveilColors.ok
    FlowOutcome.BLOCK -> StarveilColors.err
}

private val FLOW_DETAIL_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
