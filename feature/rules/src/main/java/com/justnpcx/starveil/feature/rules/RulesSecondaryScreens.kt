package com.justnpcx.starveil.feature.rules

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.model.CountryFlags
import com.justnpcx.starveil.core.model.MatcherKind
import com.justnpcx.starveil.core.model.formatRuleHits
import com.justnpcx.starveil.core.model.isolateBidiToken
import com.justnpcx.starveil.core.model.notation
import com.justnpcx.starveil.core.model.notationEllipsis
import com.justnpcx.starveil.core.model.ruleNotation
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.Rule
import com.justnpcx.starveil.core.model.RuleAction
import com.justnpcx.starveil.core.model.SiteLock
import com.justnpcx.starveil.core.model.normalizeSiteLockTarget
import com.justnpcx.starveil.core.ui.components.AppearOnFirstShow
import com.justnpcx.starveil.core.ui.components.CountryCodeBadge
import com.justnpcx.starveil.core.ui.components.EmptyState
import com.justnpcx.starveil.core.ui.components.LocalTopBarActions
import com.justnpcx.starveil.core.ui.components.MiddleEllipsisText
import com.justnpcx.starveil.core.ui.components.NodeChoiceList
import com.justnpcx.starveil.core.ui.components.SegmentedSubline
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilChip
import com.justnpcx.starveil.core.ui.components.StarveilDialogActions
import com.justnpcx.starveil.core.ui.components.StarveilDialogCloseButton
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilDropdownMenuItem
import com.justnpcx.starveil.core.ui.components.StarveilEntryRow
import com.justnpcx.starveil.core.ui.components.StarveilGroupHeader
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.StarveilMoreMenu
import com.justnpcx.starveil.core.ui.components.StarveilSwitch
import com.justnpcx.starveil.core.ui.components.StarveilTextField
import com.justnpcx.starveil.core.ui.components.SublineRole
import com.justnpcx.starveil.core.ui.components.SublineSegment
import com.justnpcx.starveil.core.ui.components.SwipeDeleteGhostHost
import com.justnpcx.starveil.core.ui.components.SwipeDeleteRow
import com.justnpcx.starveil.core.ui.components.rememberAppearance
import com.justnpcx.starveil.core.ui.components.rememberSwipeDeleteGhost
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import com.justnpcx.starveil.core.ui.util.focusRing
import kotlinx.coroutines.delay

/** How long a freshly created rule stays highlighted. */
private const val HIGHLIGHT_MS = 1200L

/**
 * C2: the effective-rules breakdown, one page per category group.
 *
 * Five categories read from the same [EffectiveBreakdown] the index row counts
 * from. An empty category is omitted entirely — no empty header, no "none"
 * line. Detail lines are rowSub (no 11sp mono long sentences).
 */
@Composable
fun RulesEffectiveScreen(
    viewModel: RulesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val breakdown = state.breakdown()
    val context = LocalContext.current
    val notCounted = stringResource(R.string.rules_effective_not_counted)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = StarveilSpacing.pageMargin,
                end = StarveilSpacing.pageMargin,
                top = StarveilSpacing.secondaryTitleToContent,
            ),
        verticalArrangement = Arrangement.spacedBy(StarveilSpacing.groupGap),
    ) {
        if (breakdown.presetRules.isNotEmpty()) {
            EffectiveSection(
                title = stringResource(R.string.rules_effective_group_preset),
                lines = breakdown.presetRules.map { preset ->
                    EffectiveLine(
                        text = stringResource(
                            when (preset) {
                                PresetRule.ADS -> R.string.rules_effective_ads
                                PresetRule.LAN_DIRECT -> R.string.rules_effective_lan
                                PresetRule.DOMESTIC_NAMES -> R.string.rules_effective_domestic_names
                                PresetRule.DOMESTIC_ADDRESSES -> R.string.rules_effective_domestic_addresses
                            },
                        ),
                        counted = true,
                    )
                },
                notCountedLabel = notCounted,
            )
        }
        if (breakdown.packsCounted.isNotEmpty() || breakdown.packsNotCounted.isNotEmpty()) {
            val lines = (breakdown.packsCounted.map { it to true } +
                breakdown.packsNotCounted.map { it to false }).map { (id, counted) ->
                val action = stringResource(
                    if (com.justnpcx.starveil.core.data.ruleset.RulePacks.byId(id)?.action ==
                        com.justnpcx.starveil.core.model.RulePackAction.REJECT
                    ) {
                        R.string.rules_pack_action_reject
                    } else {
                        R.string.rules_pack_action_proxy
                    },
                )
                EffectiveLine(
                    text = stringResource(
                        R.string.rules_effective_pack,
                        isolateBidiToken(packTitle(context, id)),
                        action,
                    ),
                    counted = counted,
                )
            }
            EffectiveSection(
                title = stringResource(R.string.rules_effective_group_pack),
                lines = lines,
                notCountedLabel = notCounted,
            )
        }
        if (breakdown.siteLocks.isNotEmpty()) {
            EffectiveSection(
                title = stringResource(R.string.rules_effective_group_site_lock),
                lines = breakdown.siteLocks.map { lock ->
                    EffectiveLine(
                        text = stringResource(
                            R.string.rules_effective_pack,
                            isolateBidiToken(lock.domains.joinToString(", ")),
                            lock.nodeName,
                        ),
                        counted = true,
                    )
                },
                notCountedLabel = notCounted,
            )
        }
        if (breakdown.rules.isNotEmpty()) {
            EffectiveSection(
                title = stringResource(R.string.rules_effective_group_self),
                lines = breakdown.rules.map { rule ->
                    EffectiveLine(
                        text = notationActionLine(
                            notation = rule.matcher.notation(),
                            action = actionLabel(rule.action),
                        ),
                        counted = rule.enabled,
                    )
                },
                notCountedLabel = notCounted,
            )
        }
        if (breakdown.perAppApps.isNotEmpty()) {
            EffectiveSection(
                title = stringResource(R.string.rules_effective_group_per_app),
                lines = breakdown.perAppApps.map { app ->
                    EffectiveLine(text = app, counted = true)
                },
                notCountedLabel = notCounted,
            )
        }
        Spacer(modifier = Modifier.height(StarveilSpacing.lg))
    }
}

private data class EffectiveLine(val text: String, val counted: Boolean)

/**
 * R-05: a rule line in the effective breakdown. Only the notation segment is
 * isolated (the action stays outside, so RTL reads value then action with the
 * value on the right); storage/notation mapping is untouched.
 */
internal fun notationActionLine(notation: String, action: String): String =
    isolateBidiToken(notation) + " → " + action

/**
 * R-05: the "· not counted" suffix rides inside its own isolate so RTL cannot
 * split or reorder it away from the line, while the action segment stays
 * outside the notation isolate.
 */
internal fun notCountedLine(line: String, notCountedLabel: String): String =
    line + " " + isolateBidiToken("· $notCountedLabel")

@Composable
private fun EffectiveSection(
    title: String,
    lines: List<EffectiveLine>,
    notCountedLabel: String,
) {
    Column(
        modifier = Modifier.testTag("effective-section"),
        verticalArrangement = Arrangement.spacedBy(StarveilSpacing.groupLabelToCard),
    ) {
    StarveilGroupHeader(
        text = title,
        horizontalInset = StarveilSpacing.none,
    )
    StarveilCard {
        lines.forEachIndexed { index, line ->
            if (index > 0) {
                StarveilDivider(startInset = StarveilSpacing.cardInset)
            }
            Text(
                text = if (line.counted) line.text else notCountedLine(line.text, notCountedLabel),
                style = StarveilType.rowSub,
                color = if (line.counted) StarveilColors.ink2 else StarveilColors.disabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = StarveilSpacing.cardInset,
                        end = StarveilSpacing.cardInset,
                        top = StarveilSpacing.sm,
                        bottom = StarveilSpacing.sm,
                    ),
            )
        }
    }
    }
}

/**
 * C2: the custom-rules list, moved off the index page.
 *
 * The add door is the top-bar +; the list keeps swipe-delete + undo snapshot,
 * focus return to the neighbour after delete, and the new-rule highlight. The
 * fallback row is pinned at the end and opens its own read-only page; it is
 * never numbered and never swipe-deleted.
 */
@Composable
fun RulesCustomScreen(
    onOpenRuleEditor: (Long) -> Unit = {},
    viewModel: RulesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val highlight by viewModel.highlight.collectAsStateWithLifecycle()
    val restoredEvent by viewModel.restoredEvent.collectAsStateWithLifecycle()
    val view = LocalView.current
    val context = LocalContext.current
    val focusRequesters = remember { mutableStateMapOf<Long, FocusRequester>() }
    val emptyFocus = remember { FocusRequester() }
    var pendingFocus by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(restoredEvent) {
        restoredEvent?.let { pendingFocus = it.id }
    }
    LaunchedEffect(pendingFocus, state.rules, focusRequesters.size, state.isEmpty) {
        val id = pendingFocus ?: return@LaunchedEffect
        if (id == -1L) {
            if (state.isEmpty) {
                emptyFocus.requestFocus()
                pendingFocus = null
            }
        } else {
            val requester = focusRequesters[id] ?: return@LaunchedEffect
            requester.requestFocus()
            pendingFocus = null
        }
    }
    fun deleteRule(rule: Rule) {
        val ids = state.rules.map { it.id }
        val index = ids.indexOf(rule.id)
        val next = ids.getOrNull(index + 1) ?: ids.getOrNull(index - 1)
        view.announceForAccessibility(
            context.getString(com.justnpcx.starveil.core.ui.R.string.core_deleted, rule.matcher.value),
        )
        pendingFocus = next ?: -1L
        viewModel.deleteWithUndo(rule)
    }
    LaunchedEffect(highlight) {
        if (highlight != null) {
            delay(HIGHLIGHT_MS)
            viewModel.clearHighlight()
        }
    }
    var showMarket by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Rule?>(null) }
    val appearance = rememberAppearance()
    val swipeGhost = rememberSwipeDeleteGhost()
    val topBar = LocalTopBarActions.current
    val currentOpenEditor by rememberUpdatedState(onOpenRuleEditor)
    SideEffect {
        topBar?.content = {
            StarveilIconAction(
                icon = StarveilIcons.Add,
                contentDescription = stringResource(R.string.rules_add),
                onClick = { currentOpenEditor(0L) },
            )
        }
    }
    DisposableEffect(topBar) {
        onDispose { topBar?.content = null }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = StarveilSpacing.pageMargin,
                top = StarveilSpacing.secondaryTitleToContent,
                end = StarveilSpacing.pageMargin,
                bottom = StarveilSpacing.navContentInset,
            ),
            verticalArrangement = Arrangement.spacedBy(StarveilSpacing.none),
        ) {
            item(key = "custom-content") {
                if (state.isEmpty) {
                    Column {
                        StarveilCard(modifier = Modifier.testTag("rules-custom-first-card")) {
                            EmptyState(
                                modifier = Modifier
                                    .focusRequester(emptyFocus)
                                    .focusable(),
                                title = stringResource(R.string.rules_empty_title),
                                body = stringResource(R.string.rules_empty_body),
                                icon = StarveilIcons.Shield,
                                centered = true,
                                action = {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                                    ) {
                                        StarveilButton(
                                            text = stringResource(R.string.add_row_new_rule),
                                            confirm = true,
                                            onClick = { onOpenRuleEditor(0L) },
                                        )
                                        StarveilButton(
                                            text = stringResource(R.string.add_row_market),
                                            secondary = true,
                                            onClick = { showMarket = true },
                                        )
                                    }
                                },
                            )
                        }
                        Spacer(modifier = Modifier.height(StarveilSpacing.cardGap))
                        FallbackCard(
                            preset = state.preset,
                            action = state.fallbackAction(),
                        )
                        Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                        FallbackFootnote(preset = state.preset)
                    }
                } else {
                    // One card for the user's rules. The rows are plain
                    // children of the card's Column: animateBounds inside
                    // a LazyColumn item rewrote row placement during
                    // scroll and made the whole card vanish mid-fling.
                    StarveilCard(modifier = Modifier.testTag("rules-custom-first-card")) {
                        state.rules.forEachIndexed { index, rule ->
                            if (index > 0) {
                                StarveilDivider(startInset = StarveilSpacing.cardInset)
                            }
                            key(rule.id) {
                                AppearOnFirstShow(
                                    key = "r-" + rule.id,
                                    index = index,
                                    seen = appearance,
                                    play = true,
                                ) {
                                    val rowFocus = remember(rule.id) { FocusRequester() }
                                    DisposableEffect(rule.id) {
                                        focusRequesters[rule.id] = rowFocus
                                        onDispose { focusRequesters.remove(rule.id) }
                                    }
                                    SwipeDeleteRow(
                                        onDelete = { deleteRule(rule) },
                                        deleteLabel = stringResource(
                                            com.justnpcx.starveil.core.ui.R.string.core_delete,
                                        ),
                                        ghost = swipeGhost,
                                    ) {
                                        RuleRow(
                                            modifier = Modifier.focusRequester(rowFocus),
                                            rule = rule,
                                            position = index + 1,
                                            hits = state.hitsFor(rule),
                                            highlighted = rule.id == highlight,
                                            canMoveUp = index > 0,
                                            canMoveDown = index < state.rules.lastIndex,
                                            onToggle = { viewModel.setEnabled(rule, it) },
                                            onEdit = { onOpenRuleEditor(rule.id) },
                                            onDelete = { pendingDelete = rule },
                                            onDeleteNow = { deleteRule(rule) },
                                            onMoveTop = { viewModel.moveToTop(rule) },
                                            onMoveBottom = { viewModel.moveToBottom(rule) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(StarveilSpacing.cardGap))
                    FallbackCard(
                        preset = state.preset,
                        action = state.fallbackAction(),
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    FallbackFootnote(preset = state.preset)
                }
            }
            item(key = "notation-footnote") {
                Text(
                    text = stringResource(R.string.rules_notation_footnote),
                    style = StarveilType.footnote,
                    color = StarveilColors.ink2,
                    modifier = Modifier.padding(
                        start = StarveilSpacing.cardInset,
                        top = StarveilSpacing.lg,
                        bottom = StarveilSpacing.sm,
                    ),
                )
            }
        }
    }

    SwipeDeleteGhostHost(
        state = swipeGhost,
        modifier = Modifier.fillMaxSize(),
    )

    pendingDelete?.let { rule ->
        AlertDialog(
            containerColor = StarveilColors.card,
            shape = StarveilShapes.dialog,
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.rules_delete)) },
            text = {
                // D (z45④): long matcher values scroll inside a capped block
                // so the confirm row never leaves the dialog.
                Column(
                    modifier = Modifier
                        .heightIn(max = StarveilSpacing.dialogTextMaxHeight)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(isolateBidiToken(ruleNotation(rule.matcher.kind, rule.matcher.value)))
                }
            },
            confirmButton = {
                StarveilDialogActions(
                    confirmLabel = stringResource(R.string.rules_delete),
                    onConfirm = {
                        deleteRule(rule)
                        pendingDelete = null
                    },
                    dismissLabel = stringResource(R.string.rules_cancel),
                    onDismiss = { pendingDelete = null },
                    destructive = true,
                )
            },
        )
    }

    if (showMarket) {
        RuleMarketDialog(
            packs = state.availablePacks,
            subscribed = state.subscribedPacks,
            failure = state.rulePackFailure,
            onToggle = viewModel::setPackSubscribed,
            onRetry = viewModel::retryPackFailure,
            onDismiss = { showMarket = false },
        )
    }
}

/** The full type + value of a rule (reader / full-name dialog / delete confirm). */
@Composable
internal fun ruleFullTitle(rule: Rule): String =
    kindLabel(rule.matcher.kind) + ": " + rule.matcher.value

/**
 * F1: the fallback is a read-only card of its own — no chevron, no switch,
 * no tap target. The right column reports the action the preset derives, and
 * the footnote names the one place that changes it.
 */
@Composable
internal fun FallbackCard(
    preset: RoutePreset,
    action: RuleAction,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.rules_fallback_title)
    val value = actionLabel(action)
    val subtitle = stringResource(R.string.rules_fallback_subtitle)
    val a11y = stringResource(R.string.rules_fallback_a11y, title, value)
    StarveilCard(modifier = modifier.testTag("rules-fallback-card")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.rowHeight)
                .semantics(mergeDescendants = true) { contentDescription = a11y }
                .padding(
                    start = StarveilSpacing.cardInset,
                    end = StarveilSpacing.md,
                    top = StarveilSpacing.xs,
                    bottom = StarveilSpacing.xs,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FallbackOrderDisc()
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = StarveilType.rowTitle,
                    color = StarveilColors.ink,
                    modifier = Modifier.testTag("rules-fallback-title"),
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
                Text(
                    text = subtitle,
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                )
            }
            Spacer(modifier = Modifier.width(StarveilSpacing.md))
            Text(
                text = value,
                style = StarveilType.rowSub.copy(fontFeatureSettings = "tnum"),
                color = StarveilColors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("rules-fallback-value"),
            )
        }
    }
}

@Composable
private fun FallbackFootnote(preset: RoutePreset, modifier: Modifier = Modifier) {
    val text = stringResource(
        when (preset) {
            RoutePreset.BYPASS_MAINLAND -> R.string.rules_fallback_footnote_bypass
            RoutePreset.GLOBAL_PROXY -> R.string.rules_fallback_footnote_proxy
            RoutePreset.GLOBAL_DIRECT -> R.string.rules_fallback_footnote_direct
        },
    )
    Text(
        text = text,
        style = StarveilType.footnote,
        color = StarveilColors.ink2,
        modifier = modifier
            .testTag("rules-fallback-footnote")
            .padding(start = StarveilSpacing.cardInset),
    )
}

/** F2: the disc grows with the font scale up to the Ø36 cap. */
@Composable
private fun ruleOrderDiscSize(): Dp {
    val fontScale = LocalDensity.current.fontScale
    return (StarveilSpacing.ruleOrderDiscSize * fontScale)
        .coerceAtMost(StarveilSpacing.ruleOrderDiscMaxSize)
}

/** F2: the match-priority disc — Ø28, 13sp SemiBold tabular (11sp at 3 digits). */
@Composable
private fun RuleOrderDisc(position: Int) {
    val discSize = ruleOrderDiscSize()
    val fontScale = LocalDensity.current.fontScale
    val base = if (position >= 100) 11f else 13f
    val maxVisual = base * (StarveilSpacing.ruleOrderDiscMaxSize.value / StarveilSpacing.ruleOrderDiscSize.value)
    val visual = minOf(base * fontScale, maxVisual)
    val fontSize = (visual / fontScale).sp
    val a11y = stringResource(R.string.rules_order_a11y, position)
    Box(
        modifier = Modifier
            .size(discSize)
            .clip(CircleShape)
            .background(StarveilColors.sunken)
            .semantics { contentDescription = a11y }
            .testTag("rule-order-disc-$position"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = position.toString(),
            style = StarveilType.rowSub.copy(
                fontSize = fontSize,
                lineHeight = fontSize,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            color = StarveilColors.ink,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** F2: the fallback's dashed infinity disc — same column, same size, no number. */
@Composable
private fun FallbackOrderDisc() {
    val discSize = ruleOrderDiscSize()
    val a11y = stringResource(R.string.rules_order_fallback_a11y)
    val inkColor = StarveilColors.ink2
    Canvas(
        modifier = Modifier
            .size(discSize)
            .semantics { contentDescription = a11y }
            .testTag("rule-order-disc-fallback"),
    ) {
        val stroke = StarveilSpacing.ruleOrderDiscStroke.toPx()
        drawCircle(
            color = inkColor,
            radius = (size.minDimension - stroke) / 2f,
            style = Stroke(
                width = stroke,
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(
                        StarveilSpacing.ruleOrderDiscDashOn.toPx(),
                        StarveilSpacing.ruleOrderDiscDashOff.toPx(),
                    ),
                ),
            ),
        )
        val ink = StarveilSpacing.ruleOrderDiscInfinityInk.toPx()
        val loopStroke = ink * 0.22f
        // Ink box height = 8dp including the stroke: the curve's centre line
        // peaks at (ink - stroke) / 2 from the middle, which is 0.75 of the
        // cubic control offset for a symmetric two-loop lemniscate.
        val half = (ink - loopStroke) / 2f
        val control = half / 0.75f
        val w = ink * 1.75f
        val cy = size.height / 2f
        val cx = size.width / 2f
        val path = Path().apply {
            moveTo(cx, cy)
            cubicTo(cx - w * 0.15f, cy - control, cx - w * 0.5f, cy - control, cx - w * 0.5f, cy)
            cubicTo(cx - w * 0.5f, cy + control, cx - w * 0.15f, cy + control, cx, cy)
            cubicTo(cx + w * 0.15f, cy - control, cx + w * 0.5f, cy - control, cx + w * 0.5f, cy)
            cubicTo(cx + w * 0.5f, cy + control, cx + w * 0.15f, cy + control, cx, cy)
            close()
        }
        drawPath(
            path = path,
            color = inkColor,
            style = Stroke(width = loopStroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun RuleRow(
    modifier: Modifier = Modifier,
    rule: Rule,
    position: Int,
    /** Matches in the current window; 0 is a fact, not "unknown". */
    hits: Long,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDeleteNow: () -> Unit,
    onMoveTop: () -> Unit,
    onMoveBottom: () -> Unit,
    /** True for the row just created from the add panel. */
    highlighted: Boolean = false,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var showFullName by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val motionScale = effectiveMotionScale()
    val pressScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (motionScale > 0f && pressed) Motion.scaleLongPressRow else 1f,
        animationSpec = Motion.enter(Motion.micro, motionScale),
        label = "rule-press",
    )
    val deleteLabel = stringResource(R.string.rules_delete)
    val editLabel = stringResource(R.string.rules_edit)
    val fullNameLabel = stringResource(
        com.justnpcx.starveil.core.ui.R.string.core_view_full_name,
    )
    val moveTopLabel = stringResource(R.string.rules_move_top)
    val moveBottomLabel = stringResource(R.string.rules_move_bottom)
    val switchLabel = stringResource(R.string.rules_switch_a11y, rule.matcher.value)
    val fullTitle = ruleFullTitle(rule)
    val display = rule.matcher.notation()
    val hitsSuffix = stringResource(R.string.rules_hits_suffix, formatRuleHits(hits))
    val subline = actionLabel(rule.action) + " " + hitsSuffix
    // D: the reader gets the full sentence (type + value + action + count),
    // even though the pixels show the compact notation.
    val a11ySentence = fullTitle + " · " + actionLabel(rule.action) + " " + hitsSuffix
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .heightIn(min = StarveilSpacing.rowHeight)
                .background(if (highlighted) StarveilColors.selBg else Color.Transparent)
                .semantics {
                    contentDescription = a11ySentence
                    customActions = buildList {
                        add(
                            CustomAccessibilityAction(editLabel) {
                                onEdit()
                                true
                            },
                        )
                        add(
                            CustomAccessibilityAction(fullNameLabel) {
                                showFullName = true
                                true
                            },
                        )
                        if (canMoveUp) {
                            add(
                                CustomAccessibilityAction(moveTopLabel) {
                                    onMoveTop()
                                    true
                                },
                            )
                        }
                        if (canMoveDown) {
                            add(
                                CustomAccessibilityAction(moveBottomLabel) {
                                    onMoveBottom()
                                    true
                                },
                            )
                        }
                        add(
                            CustomAccessibilityAction(deleteLabel) {
                                onDeleteNow()
                                true
                            },
                        )
                    }
                }
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Menu) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuOpen = true
                        true
                    } else {
                        false
                    }
                }
                .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onEdit,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuOpen = true
                    },
                )
                .padding(
                    start = StarveilSpacing.cardInset,
                    end = StarveilSpacing.md,
                    top = StarveilSpacing.xs,
                    bottom = StarveilSpacing.xs,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RuleOrderDisc(position)
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            Column(modifier = Modifier.weight(1f).clearAndSetSemantics {}) {
                MiddleEllipsisText(
                    text = display,
                    style = StarveilType.rowTitle,
                    color = StarveilColors.ink,
                    modifier = Modifier.fillMaxWidth().testTag("rule-title-$position"),
                    ellipsis = { value, keep -> notationEllipsis(value, keep) },
                    // R-05: measured/truncated on the logical string, then
                    // isolated; TalkBack contentDescription stays clean.
                    isolate = true,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
                SegmentedSubline(
                    segments = listOf(
                        SublineSegment(
                            text = actionLabel(rule.action),
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink2,
                            role = SublineRole.PRIMARY,
                        ),
                        SublineSegment(
                            text = hitsSuffix,
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink2,
                            role = SublineRole.SHORT,
                        ),
                    ),
                    separator = " ",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            StarveilSwitch(
                checked = rule.enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.semantics { contentDescription = switchLabel },
            )
        }
        // B2 law: no inline ⋮; long-press (or the Menu key) opens the same menu
        // anchored to the row's end edge.
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(StarveilSpacing.touchTarget),
        ) {
            StarveilMoreMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                StarveilDropdownMenuItem(
                    text = { Text(stringResource(R.string.rules_edit)) },
                    onClick = {
                        menuOpen = false
                        onEdit()
                    },
                )
                StarveilDropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                com.justnpcx.starveil.core.ui.R.string.core_view_full_name,
                            ),
                        )
                    },
                    onClick = {
                        menuOpen = false
                        showFullName = true
                    },
                )
                StarveilDropdownMenuItem(
                    text = { Text(stringResource(R.string.rules_move_top)) },
                    enabled = canMoveUp,
                    onClick = {
                        menuOpen = false
                        onMoveTop()
                    },
                )
                StarveilDropdownMenuItem(
                    text = { Text(stringResource(R.string.rules_move_bottom)) },
                    enabled = canMoveDown,
                    onClick = {
                        menuOpen = false
                        onMoveBottom()
                    },
                )
                StarveilDropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.rules_delete),
                            color = StarveilColors.err,
                        )
                    },
                    onClick = {
                        menuOpen = false
                        onDelete()
                    },
                )
            }
        }
        if (showFullName) {
            AlertDialog(
                containerColor = StarveilColors.card,
                shape = StarveilShapes.dialog,
                onDismissRequest = { showFullName = false },
                title = {
                    Text(
                        stringResource(
                            com.justnpcx.starveil.core.ui.R.string.core_view_full_name,
                        ),
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .heightIn(max = StarveilSpacing.dialogTextMaxHeight)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = fullTitle,
                            style = StarveilType.rowTitle,
                            color = StarveilColors.ink,
                        )
                        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                        Text(
                            text = subline,
                            style = StarveilType.rowSub,
                            color = StarveilColors.ink2,
                        )
                    }
                },
                confirmButton = {
                    StarveilDialogCloseButton(
                        label = stringResource(
                            com.justnpcx.starveil.core.ui.R.string.core_message_dismiss,
                        ),
                        onClick = { showFullName = false },
                    )
                },
            )
        }
    }
}

/**
 * C2: the site-locks list, moved off the index page.
 *
 * The add door is the top-bar + (and the empty-state primary button). Add and
 * edit keep the short dialog (declared exception to "edit goes to a subpage").
 * Row body click edits; long-press opens the menu; TalkBack gets a delete
 * custom action alongside the merged edit click. Lock count is the same
 * repository flow the index reads.
 */
@Composable
fun RulesSiteLocksScreen(
    viewModel: SiteLockViewModel = hiltViewModel(),
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    var showLockDialog by remember { mutableStateOf(false) }
    var editingLock by remember { mutableStateOf<SiteLock?>(null) }
    val topBar = LocalTopBarActions.current
    SideEffect {
        topBar?.content = {
            StarveilIconAction(
                icon = StarveilIcons.Add,
                contentDescription = stringResource(R.string.site_lock_add),
                onClick = { showLockDialog = true },
            )
        }
    }
    DisposableEffect(topBar) {
        onDispose { topBar?.content = null }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = StarveilSpacing.pageMargin,
            top = StarveilSpacing.secondaryTitleToContent,
            end = StarveilSpacing.pageMargin,
            bottom = StarveilSpacing.navContentInset,
        ),
    ) {
        item(key = "locks") {
            StarveilCard(modifier = Modifier.testTag("sitelocks-card")) {
                if (ui.applying) {
                    Text(
                        text = stringResource(R.string.site_lock_applying),
                        style = StarveilType.tech,
                        color = StarveilColors.selInk,
                        modifier = Modifier.padding(
                            start = StarveilSpacing.cardInset,
                            end = StarveilSpacing.cardInset,
                            top = StarveilSpacing.sm,
                        ),
                    )
                }
                if (ui.rows.isEmpty()) {
                    EmptyState(
                        title = stringResource(R.string.site_lock_empty_title),
                        body = stringResource(R.string.site_lock_empty),
                        icon = StarveilIcons.Lock,
                        centered = true,
                        action = {
                            StarveilButton(
                                text = stringResource(R.string.site_lock_add),
                                confirm = true,
                                onClick = { showLockDialog = true },
                            )
                        },
                    )
                } else {
                    ui.rows.forEachIndexed { index, row ->
                        if (index > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                        SiteLockItem(
                            row = row,
                            profiles = ui.profiles,
                            onEdit = { editingLock = row.lock },
                            onRemove = { viewModel.remove(row.lock.id) },
                        )
                    }
                }
            }
        }
    }

    if (showLockDialog || editingLock != null) {
        val editing = editingLock
        NewSiteLockDialog(
            profiles = ui.profiles,
            existingDomains = ui.rows
                .filter { it.lock.id != editing?.id }
                .flatMap { it.lock.domains }
                .toSet(),
            initial = editing,
            onDismiss = {
                showLockDialog = false
                editingLock = null
            },
            onSave = { domains, node ->
                val id = editing?.id
                showLockDialog = false
                editingLock = null
                if (id == null) {
                    viewModel.add(domains, node)
                } else {
                    viewModel.update(id, domains, node)
                }
            },
        )
    }
}

@Composable
private fun LockBadge() {
    Box(
        modifier = Modifier
            .size(StarveilSpacing.iconBed)
            .clip(CircleShape)
            .background(StarveilColors.sunken),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = StarveilIcons.Lock,
            contentDescription = null,
            tint = StarveilColors.ink2,
            modifier = Modifier.size(StarveilSpacing.lg + StarveilSpacing.xs),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SiteLockItem(
    row: SiteLockRow,
    profiles: List<Profile>,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val lock = row.lock
    val profile = profiles.firstOrNull {
        it.name == lock.nodeName && it.server == lock.nodeServer && it.port == lock.nodePort
    } ?: profiles.firstOrNull { it.server == lock.nodeServer && it.port == lock.nodePort }
    val countryCode = CountryFlags.code(profile?.country)
    val editLabel = stringResource(R.string.site_lock_edit)
    val deleteLabel = stringResource(R.string.site_lock_delete)
    val targetText = if (lock.domainSuffixes.isNotEmpty()) {
        lock.domainSuffixes.joinToString(", ")
    } else {
        lock.addressRanges.joinToString(", ")
    }
    val nodeText = if (row.available) {
        lock.nodeName
    } else {
        stringResource(R.string.site_lock_invalid, lock.nodeName)
    }
    val editDescription = stringResource(R.string.site_lock_edit_desc, targetText, nodeText)
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
                .combinedClickable(
                    role = Role.Button,
                    onClick = onEdit,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuOpen = true
                    },
                )
                .clearAndSetSemantics {
                    role = Role.Button
                    contentDescription = editDescription
                    onClick(label = editLabel) {
                        onEdit()
                        true
                    }
                    customActions = listOf(
                        CustomAccessibilityAction(deleteLabel) {
                            onRemove()
                            true
                        },
                    )
                }
                .padding(
                    start = StarveilSpacing.cardInset,
                    end = StarveilSpacing.cardInset,
                    top = StarveilSpacing.sm,
                    bottom = StarveilSpacing.sm,
                ),
            verticalAlignment = Alignment.Top,
        ) {
            LockBadge()
            Spacer(modifier = Modifier.width(StarveilSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
                ) {
                    val targets = if (lock.domainSuffixes.isNotEmpty()) {
                        lock.domainSuffixes
                    } else {
                        lock.addressRanges.take(1)
                    }
                    targets.forEach { target -> DomainChip(target) }
                    if (lock.addressRanges.isNotEmpty() && lock.domainSuffixes.isNotEmpty()) {
                        DomainChip(
                            stringResource(R.string.site_lock_ranges, lock.addressRanges.size),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.site_lock_node),
                        style = StarveilType.tech,
                        color = StarveilColors.ink2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                    NodePill(
                        flag = countryCode,
                        text = nodeText,
                        available = row.available,
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(StarveilSpacing.touchTarget),
        ) {
            StarveilMoreMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                StarveilDropdownMenuItem(
                    text = { Text(stringResource(R.string.site_lock_edit)) },
                    onClick = {
                        menuOpen = false
                        onEdit()
                    },
                )
                StarveilDropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.site_lock_delete),
                            color = StarveilColors.err,
                        )
                    },
                    onClick = {
                        menuOpen = false
                        onRemove()
                    },
                )
            }
        }
    }
}

@Composable
private fun DomainChip(text: String) {
    Surface(shape = CircleShape, color = StarveilColors.segBg) {
        Text(
            text = text,
            style = StarveilType.tech,
            color = StarveilColors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(
                horizontal = StarveilSpacing.sm,
                vertical = StarveilSpacing.xs,
            ),
        )
    }
}

@Composable
private fun NodePill(flag: String?, text: String, available: Boolean) {
    Surface(
        shape = CircleShape,
        color = if (available) StarveilColors.segBg else StarveilColors.sunken,
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = StarveilSpacing.sm,
                vertical = StarveilSpacing.xs,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (flag != null) {
                CountryCodeBadge(flag)
                Spacer(modifier = Modifier.width(StarveilSpacing.xs))
            }
            Text(
                text = text,
                style = StarveilType.rowSub,
                color = if (available) StarveilColors.ink else StarveilColors.err,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * A new lock: the domains, then the one node they must use.
 *
 * Save is live only when both are present: a lock without a node has nothing
 * to be locked to, and the app must not invent one.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun NewSiteLockDialog(
    profiles: List<Profile>,
    existingDomains: Set<String>,
    initial: SiteLock? = null,
    onDismiss: () -> Unit,
    onSave: (List<String>, Profile) -> Unit,
) {
    var domains by remember(initial) {
        mutableStateOf(initial?.domains?.joinToString(", ").orEmpty())
    }
    var selected by remember(initial) {
        mutableStateOf(
            initial?.let { lock ->
                profiles.firstOrNull {
                    it.name == lock.nodeName &&
                        it.server == lock.nodeServer &&
                        it.port == lock.nodePort
                }
            },
        )
    }
    val parsed = domains.split(',', '\n', ' ').map { it.trim() }.filter { it.isNotEmpty() }
    val normalized = parsed.mapNotNull(::normalizeSiteLockTarget).distinct()
    val invalid = parsed.isNotEmpty() && normalized.size != parsed.size
    val duplicate = normalized.any { it in existingDomains }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = true),
    ) {
        Surface(
            shape = StarveilShapes.dialog,
            color = StarveilColors.card,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.94f)
                    .padding(StarveilSpacing.lg),
            ) {
                Text(
                    text = stringResource(R.string.site_lock_title),
                    style = StarveilType.dialogTitle,
                    color = StarveilColors.ink,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.site_lock_presets),
                        style = StarveilType.tech,
                        color = StarveilColors.ink2,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = StarveilSpacing.xs),
                        horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.sm),
                    ) {
                        com.justnpcx.starveil.core.model.SiteLockPresets.ALL.forEach { preset ->
                            StarveilChip(
                                label = preset.label,
                                selected = preset.targets.all { it in normalized },
                                onClick = {
                                    domains = (parsed + preset.targets)
                                        .distinct()
                                        .joinToString(", ")
                                },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                    StarveilTextField(
                        value = domains,
                        onValueChange = { domains = it },
                        label = null,
                        placeholder = stringResource(R.string.site_lock_domains_placeholder),
                        singleLine = false,
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (invalid || duplicate) {
                        Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                        Text(
                            text = stringResource(
                                if (invalid) R.string.site_lock_invalid_target
                                else R.string.site_lock_duplicate,
                            ),
                            style = StarveilType.rowSub,
                            color = StarveilColors.err,
                        )
                    }
                    Spacer(modifier = Modifier.height(StarveilSpacing.md))
                    Text(
                        text = stringResource(R.string.site_lock_node),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                }
                NodeChoiceList(
                    profiles = profiles,
                    isSelected = { it.id == selected?.id },
                    onSelect = { selected = it },
                    searchLabel = stringResource(R.string.site_lock_node_search),
                    emptyText = stringResource(R.string.site_lock_node_empty),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    trailing = { _, isSelected ->
                        if (isSelected) {
                            Icon(
                                imageVector = StarveilIcons.Check,
                                contentDescription = null,
                                tint = StarveilColors.accent,
                                modifier = Modifier.size(StarveilSpacing.lg + StarveilSpacing.xs),
                            )
                        }
                    },
                    trailingWidth = StarveilSpacing.nodeCheckSlotWidth,
                )
                // Actions sit directly under the content, 16dp below it.
                Spacer(modifier = Modifier.height(StarveilSpacing.lg))
                StarveilDialogActions(
                    confirmLabel = stringResource(R.string.rules_save),
                    onConfirm = { selected?.let { onSave(normalized, it) } },
                    confirmEnabled = normalized.isNotEmpty() && !invalid && !duplicate && selected != null,
                    dismissLabel = stringResource(R.string.rules_cancel),
                    onDismiss = onDismiss,
                )
            }
        }
    }
}
