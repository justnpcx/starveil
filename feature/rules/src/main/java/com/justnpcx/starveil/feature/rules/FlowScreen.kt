package com.justnpcx.starveil.feature.rules

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.justnpcx.starveil.core.ui.components.EmptyState
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilSearchField
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.MonoFamily
import com.justnpcx.starveil.core.ui.theme.StarveilType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Every routing decision the kernel reported, on its own page.
 *
 * The rules page keeps one summary row ("direct N · proxy N"); the list itself
 * is a table, and a table on an overview page is what the overview was
 * supposed to stop being. A data row is 56dp: destination on top, rule under
 * it 4dp apart, time and outcome in fixed columns.
 */
@Composable
fun FlowScreen(
    viewModel: RulesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }

    val records = remember(state.recentFlow, query) {
        val needle = query.trim()
        if (needle.isEmpty()) {
            state.recentFlow
        } else {
            state.recentFlow.filter { record ->
                record.label.contains(needle, ignoreCase = true) ||
                    record.destination.contains(needle, ignoreCase = true) ||
                    record.rule.contains(needle, ignoreCase = true)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        StarveilSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(R.string.rules_flow_search_hint),
            modifier = Modifier.padding(
                start = StarveilSpacing.pageMargin,
                end = StarveilSpacing.pageMargin,
                top = StarveilSpacing.sm,
                bottom = StarveilSpacing.sm,
            ),
        )

        if (records.isEmpty()) {
            val noMatch = state.recentFlow.isNotEmpty()
            EmptyState(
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
                            text = stringResource(R.string.rules_flow_clear_search),
                            onClick = { query = "" },
                        )
                    }
                } else {
                    null
                },
            )
        } else {
            StarveilCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        bottom = StarveilSpacing.navContentInset,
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
            modifier = Modifier.width(StarveilSpacing.pillWidth),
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
            textAlign = TextAlign.End,
            modifier = Modifier.width(StarveilSpacing.touchTarget),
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
