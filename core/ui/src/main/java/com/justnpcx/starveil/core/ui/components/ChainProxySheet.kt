package com.justnpcx.starveil.core.ui.components

import com.justnpcx.starveil.core.ui.components.StarveilSheet

import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.justnpcx.starveil.core.model.ChainFrontExclusion
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.chainFrontCandidates
import com.justnpcx.starveil.core.model.chainFrontExclusion
import com.justnpcx.starveil.core.ui.R
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.focusRing

/**
 * The single chain editor used by both the node menu and the node editor.
 *
 * S1: there is no empty, loading or error state here — the sheet always has
 * "No front node" and the direct line, and it reads profiles the page already
 * loaded. Rows are single-line with middle ellipses; a long press expands the
 * row in place so the full name and subline are readable without TalkBack.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChainProxySheet(
    exit: Profile,
    all: List<Profile>,
    groupNames: Map<Long, String>,
    onPick: (Profile?) -> Unit,
    onDismiss: () -> Unit,
) {
    val current = exit.frontNodeKey?.let { key -> all.firstOrNull { it.nodeKey == key } }
    val candidates = chainFrontCandidates(exit, all)
    // D (z45④): every sheet opens fully expanded, never at the half anchor.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    StarveilSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .testTag("sheet-chain")
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = StarveilSpacing.lg)
        ) {
            Text(
                text = stringResource(R.string.core_chain_title),
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                modifier = Modifier.padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.sm,
                ),
            )
            MiddleEllipsisText(
                text = stringResource(R.string.core_chain_exit, exit.name),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        top = StarveilSpacing.xs,
                        bottom = StarveilSpacing.sm,
                    ),
            )
            MiddleEllipsisText(
                text = if (current == null) {
                    stringResource(R.string.core_chain_direct)
                } else {
                    stringResource(R.string.core_chain_path, current.name, exit.name)
                },
                style = StarveilType.tech,
                color = StarveilColors.ink,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        bottom = StarveilSpacing.sm,
                    ),
            )

            ChainRow(
                title = stringResource(R.string.core_chain_none),
                selected = current == null,
                onClick = { onPick(null) },
            )
            if (candidates.isEmpty()) {
                Text(
                    text = stringResource(R.string.core_chain_no_candidates),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier.padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        top = StarveilSpacing.sm,
                        bottom = StarveilSpacing.md,
                    ),
                )
            }
            LazyColumn(modifier = Modifier.weight(1f, fill = false).testTag("sheet-chain-list")) {
                items(candidates) { candidate ->
                    ChainRow(
                        title = candidate.name,
                        subtitle = chainCandidateSegments(candidate, groupNames),
                        selected = candidate.nodeKey == exit.frontNodeKey,
                        onClick = { onPick(candidate) },
                    )
                }
                items(all.filter { chainFrontExclusion(exit, it) != null }) { candidate ->
                    val reason = when (chainFrontExclusion(exit, candidate)) {
                        ChainFrontExclusion.SELF -> R.string.core_chain_excluded_self
                        ChainFrontExclusion.ALREADY_CHAINED -> R.string.core_chain_excluded_chained
                        null -> return@items
                    }
                    ChainRow(
                        title = candidate.name,
                        subtitle = chainCandidateSegments(candidate, groupNames) +
                            SublineSegment(
                                text = stringResource(reason),
                                style = StarveilType.rowSub,
                                color = StarveilColors.ink2,
                                role = SublineRole.TARGET,
                            ),
                        enabled = false,
                        onClick = {},
                    )
                }
            }
            if (current != null) {
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                ChainRow(
                    title = stringResource(R.string.core_chain_clear),
                    destructive = true,
                    onClick = { onPick(null) },
                )
            }
        }
    }
}

@Composable
private fun chainCandidateSegments(
    candidate: Profile,
    groupNames: Map<Long, String>,
): List<SublineSegment> {
    val group = groupNames[candidate.groupId] ?: stringResource(R.string.core_chain_ungrouped)
    val latency = if (candidate.latencyMs >= 0) {
        stringResource(R.string.core_chain_latency, candidate.latencyMs)
    } else {
        stringResource(R.string.core_chain_latency_untested)
    }
    return listOf(
        SublineSegment(group, StarveilType.rowSub, StarveilColors.ink2, role = SublineRole.PRIMARY),
        SublineSegment(latency, StarveilType.rowSub, StarveilColors.ink2, role = SublineRole.SHORT),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChainRow(
    title: String,
    subtitle: List<SublineSegment> = emptyList(),
    selected: Boolean = false,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = when {
        destructive -> StarveilColors.err
        enabled -> StarveilColors.selInk
        else -> StarveilColors.ink2
    }
    var expanded by remember { mutableStateOf(false) }
    Column {
        StarveilDivider(startInset = StarveilSpacing.pageMargin, endInset = StarveilSpacing.pageMargin)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.secondaryRowHeight)
                .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
                .combinedClickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = { expanded = !expanded },
                )
                .padding(horizontal = StarveilSpacing.pageMargin),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected || destructive) {
                Icon(
                    imageVector = if (destructive) StarveilIcons.Close else StarveilIcons.Check,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(StarveilSpacing.glyph20),
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            }
            Column(modifier = Modifier.weight(1f)) {
                if (expanded) {
                    Text(
                        text = title,
                        style = StarveilType.rowSub,
                        color = if (enabled) StarveilColors.ink else StarveilColors.ink2,
                    )
                    if (subtitle.isNotEmpty()) {
                        Text(
                            text = subtitle.joinToString(" · ") { it.text },
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink2,
                            modifier = Modifier.padding(top = StarveilSpacing.xxs),
                        )
                    }
                } else {
                    MiddleEllipsisText(
                        text = title,
                        style = StarveilType.rowSub,
                        color = if (enabled) StarveilColors.ink else StarveilColors.ink2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (subtitle.isNotEmpty()) {
                        SegmentedSubline(
                            segments = subtitle,
                            separator = " · ",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
