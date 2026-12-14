package com.justnpcx.starveil.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilGroupHeader
import com.justnpcx.starveil.core.ui.components.StarveilTextAction
import com.justnpcx.starveil.core.ui.components.StarveilTextButton
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType

/**
 * Which rules actually matched, and which never did — the detail page.
 *
 * The diagnostics page keeps one summary row (the busiest rule and its count);
 * the ranking, the rules that never fired and the counts whose rule is gone
 * live here. A count without its window is not a fact about anything, so the
 * window is stated under the card rather than implied.
 */
@Composable
fun RuleHitsScreen(
    viewModel: RuleTestViewModel = hiltViewModel(),
) {
    val state by viewModel.ruleHitsState.collectAsStateWithLifecycle()
    var confirmReset by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = StarveilSpacing.pageMargin,
                end = StarveilSpacing.pageMargin,
                bottom = StarveilSpacing.navContentInset,
            ),
    ) {
        StarveilGroupHeader(
            text = stringResource(R.string.diagnostics_hits_title),
            horizontalInset = StarveilSpacing.none,
        )
        StarveilCard(modifier = Modifier.fillMaxWidth()) {
            if (state.hits.isEmpty()) {
                Text(
                    text = stringResource(R.string.diagnostics_hits_top_empty),
                    style = StarveilType.label,
                    color = StarveilColors.ink2,
                    modifier = Modifier.padding(StarveilSpacing.lg),
                )
            } else {
                Column(
                    modifier = Modifier.padding(
                        start = StarveilSpacing.lg,
                        end = StarveilSpacing.lg,
                        top = StarveilSpacing.md,
                        bottom = StarveilSpacing.md,
                    ),
                    verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                ) {
                    Text(
                        text = stringResource(R.string.diagnostics_hits_top_title),
                        style = StarveilType.label,
                        color = StarveilColors.ink2,
                    )
                    state.hits.forEach { hit ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                // Raw kernel text on purpose: this list must be
                                // able to show a count whose rule no longer
                                // exists.
                                text = hit.ruleText,
                                style = StarveilType.tech,
                                color = StarveilColors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = hit.outbound,
                                style = StarveilType.techSmall,
                                color = StarveilColors.ink2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End,
                                modifier = Modifier
                                    .width(StarveilSpacing.pillWidth)
                                    .padding(horizontal = StarveilSpacing.xs),
                            )
                            Text(
                                text = hit.count.toString(),
                                style = StarveilType.tech.copy(fontFeatureSettings = "tnum"),
                                color = StarveilColors.ink,
                                maxLines = 1,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(StarveilSpacing.touchTarget),
                            )
                        }
                    }
                }
            }

            if (state.knownLabels.isNotEmpty()) {
                StarveilDivider(startInset = StarveilSpacing.lg)
                Column(
                    modifier = Modifier.padding(
                        start = StarveilSpacing.lg,
                        end = StarveilSpacing.lg,
                        top = StarveilSpacing.md,
                        bottom = StarveilSpacing.md,
                    ),
                    verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
                ) {
                    Text(
                        text = stringResource(R.string.diagnostics_hits_zero_title),
                        style = StarveilType.label,
                        color = StarveilColors.ink2,
                    )
                    if (state.zeroHit.isEmpty()) {
                        Text(
                            text = stringResource(R.string.diagnostics_hits_zero_empty),
                            style = StarveilType.label,
                            color = StarveilColors.ink2,
                        )
                    } else {
                        state.zeroHit.forEach { label ->
                            Text(
                                text = label,
                                style = StarveilType.tech,
                                color = StarveilColors.ink2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            if (state.unmapped.isNotEmpty()) {
                StarveilDivider(startInset = StarveilSpacing.lg)
                Column(
                    modifier = Modifier.padding(
                        start = StarveilSpacing.lg,
                        end = StarveilSpacing.lg,
                        top = StarveilSpacing.md,
                        bottom = StarveilSpacing.md,
                    ),
                    verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
                ) {
                    Text(
                        text = stringResource(R.string.diagnostics_hits_unmapped_title),
                        style = StarveilType.label,
                        color = StarveilColors.ink2,
                    )
                    state.unmapped.forEach { hit ->
                        Text(
                            text = stringResource(
                                R.string.diagnostics_hits_row,
                                hit.ruleText,
                                hit.outbound,
                                hit.count,
                            ),
                            style = StarveilType.tech,
                            color = StarveilColors.ink2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (state.hits.isNotEmpty()) {
                StarveilDivider(startInset = StarveilSpacing.lg)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = StarveilSpacing.lg,
                            end = StarveilSpacing.md,
                            top = StarveilSpacing.xs,
                            bottom = StarveilSpacing.xs,
                        ),
                ) {
                    StarveilTextAction(
                        text = stringResource(R.string.diagnostics_hits_reset),
                        onClick = { confirmReset = true },
                        horizontalPadding = StarveilSpacing.sm,
                    )
                }
            }
        }

        state.windowStart?.let { start ->
            Text(
                text = stringResource(R.string.diagnostics_hits_scope) + " " +
                    stringResource(R.string.diagnostics_hits_since, windowLabel(start)),
                style = StarveilType.tech,
                color = StarveilColors.ink2,
                modifier = Modifier.padding(top = StarveilSpacing.xs),
            )
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.diagnostics_hits_reset_confirm_title)) },
            text = { Text(stringResource(R.string.diagnostics_hits_reset_confirm_body)) },
            confirmButton = {
                StarveilTextButton(
                    onClick = {
                        confirmReset = false
                        viewModel.resetHits()
                    },
                ) {
                    Text(stringResource(R.string.diagnostics_hits_reset))
                }
            },
            dismissButton = {
                StarveilTextButton(onClick = { confirmReset = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }
}
