package com.justnpcx.starveil.feature.settings

import com.justnpcx.starveil.core.ui.components.StarveilDialog
import androidx.compose.ui.platform.testTag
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilGroupHeading
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilDialogActions
import com.justnpcx.starveil.core.ui.components.StarveilPillAction
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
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
                top = StarveilSpacing.secondaryTitleToContent,
                bottom = StarveilSpacing.navContentInset,
            ),
    ) {
        StarveilGroupHeading(
            name = stringResource(R.string.diagnostics_hits_title),
            countText = "",
            a11y = stringResource(R.string.diagnostics_hits_title),
            modifier = Modifier.testTag("rulehits-first-group"),
        )
        Spacer(modifier = Modifier.height(StarveilSpacing.groupLabelToCard))
        StarveilCard(modifier = Modifier.fillMaxWidth()) {
            if (state.hits.isEmpty()) {
                Text(
                    text = stringResource(R.string.diagnostics_hits_top_empty),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier.padding(StarveilSpacing.cardInset),
                )
            } else {
                SectionCaption(stringResource(R.string.diagnostics_hits_top_title))
                state.hits.forEachIndexed { index, hit ->
                    if (index > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                    HitDataRow(
                        ruleText = hit.ruleText,
                        sub = hit.outbound,
                        count = hit.count,
                    )
                }
            }

            if (state.knownLabels.isNotEmpty()) {
                StarveilDivider(startInset = StarveilSpacing.cardInset)
                SectionCaption(stringResource(R.string.diagnostics_hits_zero_title))
                if (state.zeroHit.isEmpty()) {
                    Text(
                        text = stringResource(R.string.diagnostics_hits_zero_empty),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                        modifier = Modifier.padding(
                            start = StarveilSpacing.cardInset,
                            end = StarveilSpacing.cardInset,
                            bottom = StarveilSpacing.md,
                        ),
                    )
                } else {
                    state.zeroHit.forEachIndexed { index, label ->
                        if (index > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                        HitDataRow(ruleText = label, sub = null, count = null)
                    }
                }
            }

            if (state.unmapped.isNotEmpty()) {
                StarveilDivider(startInset = StarveilSpacing.cardInset)
                SectionCaption(stringResource(R.string.diagnostics_hits_unmapped_title))
                state.unmapped.forEachIndexed { index, hit ->
                    if (index > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                    HitDataRow(
                        ruleText = hit.ruleText,
                        sub = hit.outbound,
                        count = hit.count,
                    )
                }
            }

            if (state.hits.isNotEmpty()) {
                StarveilDivider(startInset = StarveilSpacing.cardInset)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.secondaryRowHeight)
                        .padding(horizontal = StarveilSpacing.cardInset),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StarveilPillAction(
                        text = stringResource(R.string.diagnostics_hits_reset),
                        onClick = { confirmReset = true },
                    )
                }
            }
        }

        state.windowStart?.let { start ->
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            Text(
                text = stringResource(R.string.diagnostics_hits_scope) + " " +
                    stringResource(R.string.diagnostics_hits_since, windowLabel(start)),
                style = StarveilType.tech,
                color = StarveilColors.ink2,
            )
        }
    }

    if (confirmReset) {
        StarveilDialog(
            containerColor = StarveilColors.card,
            shape = StarveilShapes.dialog,
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.diagnostics_hits_reset_confirm_title)) },
            text = { Text(stringResource(R.string.diagnostics_hits_reset_confirm_body)) },
            confirmButton = {
                StarveilDialogActions(
                    confirmLabel = stringResource(R.string.diagnostics_hits_reset),
                    onConfirm = {
                        confirmReset = false
                        viewModel.resetHits()
                    },
                    dismissLabel = stringResource(R.string.settings_cancel),
                    onDismiss = { confirmReset = false },
                    destructive = true,
                )
            },
        )
    }
}

@Composable
private fun SectionCaption(text: String) {
    Text(
        text = text,
        style = StarveilType.rowSub,
        color = StarveilColors.ink2,
        modifier = Modifier.padding(
            start = StarveilSpacing.cardInset,
            end = StarveilSpacing.cardInset,
            top = StarveilSpacing.md,
            bottom = StarveilSpacing.sm,
        ),
    )
}

/** One 56dp data row: rule text on top, outbound under it, count fixed right. */
@Composable
private fun HitDataRow(ruleText: String, sub: String?, count: Long?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                // Raw kernel text on purpose: this list must be able to show a
                // count whose rule no longer exists.
                text = ruleText,
                style = StarveilType.rowSub,
                color = StarveilColors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (sub != null) {
                Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
                Text(
                    text = sub,
                    style = StarveilType.footnote,
                    color = StarveilColors.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (count != null) {
            Spacer(modifier = Modifier.width(StarveilSpacing.md))
            Text(
                text = stringResource(
                    if (count == 1L) R.string.diagnostics_hits_count_one else R.string.diagnostics_hits_count,
                    count,
                ),
                style = StarveilType.rowSub.copy(fontFeatureSettings = "tnum"),
                color = StarveilColors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = StarveilSpacing.pillWidth),
            )
        }
    }
}
