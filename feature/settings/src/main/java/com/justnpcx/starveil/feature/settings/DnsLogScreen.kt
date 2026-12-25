package com.justnpcx.starveil.feature.settings

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.data.geo.DnsEntry
import com.justnpcx.starveil.core.data.geo.DnsOutcome
import com.justnpcx.starveil.core.ui.components.LocalTopBarActions
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.theme.MonoFamily
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.writeClipboard
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import com.justnpcx.starveil.core.ui.components.StarveilDialogActions
import com.justnpcx.starveil.core.ui.components.StarveilPillAction

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

/**
 * The per-query DNS log.
 *
 * The first thing on the page is what this is not: the ring is fed by the
 * GeoIP DoH probe that resolves node hostnames, not by the tunnel's DNS. A
 * small sample of probe timings says nothing about how the tunnel resolves,
 * and the note exists so the numbers cannot be read as if it did.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DnsLogScreen(
    viewModel: DnsLogViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var previewing by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    // The export is the page's own action, so it goes in the shell's bar
    // rather than in a second header of its own.
    val topBar = LocalTopBarActions.current
    DisposableEffect(topBar) {
        onDispose { topBar?.content = null }
    }
    // "Copied" is a 1.5s acknowledgement, not a new permanent label.
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_500)
            copied = false
        }
    }
    // Re-assigned every composition: the first frame's sample count used to
    // leave the export disabled after samples arrived.
    SideEffect {
        topBar?.content = {
            StarveilPillAction(
                text = stringResource(
                    if (copied) R.string.dns_log_copied else R.string.dns_log_export,
                ),
                onClick = { previewing = true },
                enabled = state.snapshot.samples > 0,
            )
        }
    }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            StarveilCard(
                modifier = Modifier.padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.titleToContent,
                ),
            ) {
                Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                    if (state.snapshot.samples == 0) {
                        Text(
                            text = stringResource(R.string.dns_log_empty),
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink2,
                        )
                    } else {
                        Text(
                            text = stringResource(
                                R.string.dns_log_stats,
                                state.snapshot.samples,
                                state.snapshot.p50Ms,
                                state.snapshot.p95Ms,
                                state.snapshot.fallbackPct,
                                state.snapshot.cacheHitPct,
                            ),
                            style = StarveilType.mono,
                            color = StarveilColors.ink,
                        )
                        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                        // No refresh button: the view model ticks every two
                        // seconds while the page is open, so the one control
                        // that mattered was the one that clears.
                        StarveilPillAction(
                            text = stringResource(R.string.dns_log_clear),
                            onClick = viewModel::clear,
                        )
                    }
                }
            }
            // The scope is a group footnote now: one quiet line, not an
            // orange paragraph above the data it explains.
            Text(
                text = stringResource(R.string.dns_log_scope),
                style = StarveilType.tech,
                color = StarveilColors.ink2,
                modifier = Modifier.padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.sm,
                ),
            )

            Spacer(modifier = Modifier.height(StarveilSpacing.md))

            if (state.entries.isEmpty()) {
                Text(
                    text = stringResource(R.string.dns_log_empty_body),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin),
                )
            } else {
                StarveilCard(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = StarveilSpacing.pageMargin),
                ) {
                    LazyColumn(contentPadding = PaddingValues(bottom = StarveilSpacing.md)) {
                        items(state.entries, key = { "${it.atMs}-${it.host}-${it.durationMs}" }) { entry ->
                            EntryRow(entry)
                            if (entry != state.entries.last()) {
                                StarveilDivider(startInset = StarveilSpacing.cardInset)
                            }
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.dns_log_footer),
                style = StarveilType.tech,
                color = StarveilColors.ink2,
                modifier = Modifier.padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.md,
                    bottom = StarveilSpacing.xl,
                ),
            )
        }
    }

    if (previewing) {
        AlertDialog(
            containerColor = StarveilColors.card,
            shape = StarveilShapes.dialog,
            onDismissRequest = { previewing = false },
            title = { Text(stringResource(R.string.dns_log_preview_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = state.exportText,
                        style = StarveilType.mono,
                        color = StarveilColors.ink2,
                    )
                }
            },
            confirmButton = {
                StarveilDialogActions(
                    confirmLabel = stringResource(R.string.dns_log_copy),
                    onConfirm = {
                        writeClipboard(context, state.exportText, "Starveil DNS log")
                        previewing = false
                        copied = true
                    },
                    dismissLabel = stringResource(R.string.dns_log_cancel),
                    onDismiss = { previewing = false },
                )
            },
        )
    }
}

@Composable
private fun EntryRow(entry: DnsEntry) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .padding(horizontal = StarveilSpacing.cardInset, vertical = StarveilSpacing.xs),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = TIME_FORMAT.format(
                    Instant.ofEpochMilli(entry.atMs).atZone(ZoneId.systemDefault()),
                ),
                style = StarveilType.tech,
                fontFamily = MonoFamily,
                color = StarveilColors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(min = StarveilSpacing.pillWidth),
            )
            Text(
                text = entry.host.ifBlank { stringResource(R.string.dns_log_literal) },
                style = StarveilType.rowSub,
                color = StarveilColors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.dns_log_duration, entry.durationMs),
                style = StarveilType.numInline.copy(fontFeatureSettings = "tnum"),
                color = StarveilColors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = StarveilSpacing.pillWidth),
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = entry.resolver.ifBlank { stringResource(R.string.dns_log_resolver_unknown) },
                style = StarveilType.tech,
                color = StarveilColors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = outcomeLabel(entry.outcome),
                style = StarveilType.tech,
                color = when (entry.outcome) {
                    DnsOutcome.DOH, DnsOutcome.CACHE -> StarveilColors.ok
                    DnsOutcome.LITERAL -> StarveilColors.ink2
                    DnsOutcome.FALLBACK -> StarveilColors.warn
                    DnsOutcome.FAILED -> StarveilColors.err
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = StarveilSpacing.outcomeColumn),
            )
        }
    }
}

@Composable
private fun outcomeLabel(outcome: DnsOutcome): String = stringResource(
    when (outcome) {
        DnsOutcome.DOH -> R.string.dns_log_outcome_doh
        DnsOutcome.FALLBACK -> R.string.dns_log_outcome_fallback
        DnsOutcome.CACHE -> R.string.dns_log_outcome_cache
        DnsOutcome.LITERAL -> R.string.dns_log_outcome_literal
        DnsOutcome.FAILED -> R.string.dns_log_outcome_failed
    },
)
