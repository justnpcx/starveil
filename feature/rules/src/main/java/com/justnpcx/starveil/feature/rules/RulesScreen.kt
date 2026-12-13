package com.justnpcx.starveil.feature.rules

import androidx.compose.material3.OutlinedTextField
import com.justnpcx.starveil.core.model.normalizeSiteLockTarget
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateBounds
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.ui.components.StarveilTextField
import com.justnpcx.starveil.core.data.ruleset.RulePackFailure
import com.justnpcx.starveil.core.kernel.config.ConfigBuilder
import com.justnpcx.starveil.core.data.ruleset.RulePacks
import com.justnpcx.starveil.core.model.FlowOutcome
import com.justnpcx.starveil.core.model.FlowRecord
import com.justnpcx.starveil.core.model.FlowGroup
import com.justnpcx.starveil.core.model.MatcherKind
import com.justnpcx.starveil.core.model.groupFlow
import com.justnpcx.starveil.core.model.Rule
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.RuleAction
import com.justnpcx.starveil.core.model.RulePack
import com.justnpcx.starveil.core.model.RulePackAction
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilSkeletonBlock
import com.justnpcx.starveil.core.ui.components.rememberSkeletonAlpha
import com.justnpcx.starveil.core.ui.components.NodeChoiceList
import com.justnpcx.starveil.core.ui.components.StarveilChip
import com.justnpcx.starveil.core.ui.components.EmptyState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.LocalTopBarActions
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.StarveilSwitch
import com.justnpcx.starveil.core.ui.components.StarveilTextAction
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.MonoFamily
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import com.justnpcx.starveil.core.ui.components.StarveilTextButton

/**
 * Rules — the routing table, in the order it is evaluated.
 *
 * A rule matches a domain or an IP range and then decides where that traffic
 * goes. With no rules everything falls through to the proxy (the route's
 * `final`), which is the honest default for a proxy client.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun RulesScreen(
    /** Opens the per-app routing screen, which lives with the other settings. */
    onOpenPerApp: () -> Unit = {},
    /** Opens the full-screen rule editor: 0 for a new rule, else the row's id. */
    onOpenRuleEditor: (Long) -> Unit = {},
    viewModel: RulesViewModel = hiltViewModel(),
    siteLockViewModel: SiteLockViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ruleSetStatus by viewModel.ruleSetState.collectAsStateWithLifecycle()
    val highlight by viewModel.highlight.collectAsStateWithLifecycle()
    LaunchedEffect(highlight) {
        if (highlight != null) {
            delay(HIGHLIGHT_MS)
            viewModel.clearHighlight()
        }
    }
    var showMarket by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Rule?>(null) }
    var showAllFlow by remember { mutableStateOf(false) }
    var flowExpanded by remember { mutableStateOf(false) }
    var showLockDialog by remember { mutableStateOf(false) }
    var editingLock by remember { mutableStateOf<com.justnpcx.starveil.core.model.SiteLock?>(null) }
    val siteLockUi by siteLockViewModel.state.collectAsStateWithLifecycle()
    // §5.2. Hoisted out of the LazyColumn so a row scrolled away and back does
    // not replay its entrance.

    // "New rule" is a page action: the bar already names the page, so the one
    // way to add to it belongs there, as it does on Nodes and Scenes.
    val topBar = LocalTopBarActions.current
    DisposableEffect(topBar) {
        topBar?.content = {
            StarveilIconAction(
                icon = StarveilIcons.Add,
                contentDescription = stringResource(R.string.rules_new),
                onClick = { onOpenRuleEditor(0L) },
            )
        }
        onDispose { topBar?.content = null }
    }

    // A failed rule set or pack says so in its own card. It used to be a
    // snackbar as well — fired again on every entry, because the failure is
    // stored — and the card already carries the red line.

    if (state.loading) {
        RulesLoadingState()
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                // No disc on this page any more, so the list only has to clear
                // the bar itself: the same 12dp every other tab keeps.
                contentPadding = PaddingValues(
                    start = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.xs,
                    end = StarveilSpacing.pageMargin,
                    bottom = StarveilSpacing.navContentInset,
                ),
                verticalArrangement = Arrangement.spacedBy(StarveilSpacing.md),
            ) {
                // One card per question: what the policy is, what it routes
                // by, and where the rest of the entries live. The mega-card
                // this replaces made six subjects one screenful of rows.
                item(key = "mode-header") {
                    GroupTitle(stringResource(R.string.rules_mode_group))
                }
                item(key = PRESET_KEY) {
                    ModeCard(
                        preset = state.preset,
                        failed = state.ruleSetFailure != null,
                        onSelect = viewModel::setPreset,
                    )
                }
                item(key = "rulesets-header") {
                    GroupTitle(stringResource(R.string.rules_ruleset_group))
                }
                item(key = "rule-sets") {
                    RuleSetsCard(
                        failed = state.ruleSetFailure != null,
                        blockAds = state.blockAds,
                        onToggleAds = viewModel::setBlockAds,
                        ruleSetStatus = ruleSetStatus,
                        onCheckRuleSets = viewModel::checkRuleSets,
                    )
                }
                item(key = "more-header") {
                    GroupTitle(stringResource(R.string.rules_more))
                }
                item(key = "more") {
                    MoreCard(
                        presetRules = state.presetRules,
                        userRuleCount = state.enabledUserRules,
                        perAppRoutes = state.perAppRoutes,
                        subscribedPacks = state.subscribedPacks,
                        failedPacks = if (state.rulePackFailure != null) 1 else 0,
                        siteLocks = siteLockUi.rows.size,
                        onOpenMarket = { showMarket = true },
                        onOpenPerApp = onOpenPerApp,
                    )
                }

                // The kernel's actual decisions sit above the rules that were
                // meant to produce them: the list is what was configured, this
                // is what happened, and the difference is the whole point.
                item(key = FLOW_HEADER_KEY) {
                    FlowSection(
                        records = state.recentFlow,
                        onOpenAll = { showAllFlow = true },
                    )
                }

                if (state.isEmpty) {
                    // In a card like every other block on the page: bare text
                    // between two glass cards read as a hole in the page.
                    item(key = "empty") {
                        StarveilCard {
                            EmptyState(
                                title = stringResource(R.string.rules_empty_title),
                                body = stringResource(R.string.rules_empty_body),
                            )
                        }
                    }
                } else {
                    // The user's own rules are one list, so they are one card.
                    // A card per rule was a stack of boxes with a box inside.
                    // animateBounds rather than LazyColumn's animateItem: the
                    // rows stay in this card, and the lookahead scope still
                    // gives each one a position to slide from when it moves.
                    item(key = "rules") {
                        LookaheadScope {
                            StarveilCard(modifier = Modifier.animateContentSize()) {
                                state.rules.forEachIndexed { index, rule ->
                                    if (index > 0) {
                                        key("divider-${rule.id}") {
                                            StarveilDivider(
                                                modifier = Modifier.animateBounds(this@LookaheadScope),
                                                startInset = StarveilSpacing.lg,
                                            )
                                        }
                                    }
                                    key(rule.id) {
                                        RuleRow(
                                            modifier = Modifier.animateBounds(this@LookaheadScope),
                                            rule = rule,
                                            position = index + 1,
                                            hits = state.hitsFor(rule),
                                            highlighted = rule.id == highlight,
                                            canMoveUp = index > 0,
                                            canMoveDown = index < state.rules.lastIndex,
                                            onToggle = { viewModel.setEnabled(rule, it) },
                                            onEdit = { onOpenRuleEditor(rule.id) },
                                            onDelete = { pendingDelete = rule },
                                            onMoveUp = { viewModel.move(rule, up = true) },
                                            onMoveDown = { viewModel.move(rule, up = false) },
                                            onMoveTop = { viewModel.moveToTop(rule) },
                                            onMoveBottom = { viewModel.moveToBottom(rule) },
                                        )
                                    }
                                }
                                // The rule that is always there and never shown as a
                                // row: whatever falls through every rule above goes
                                // to the preset's own action. Without it the list
                                // reads as if unmatched traffic vanished.
                                key("divider-fallback") {
                                    StarveilDivider(
                                        modifier = Modifier.animateBounds(this@LookaheadScope),
                                        startInset = StarveilSpacing.lg,
                                    )
                                }
                                FallbackRow(
                                    position = state.rules.size + 1,
                                    action = state.fallbackAction(),
                                )
                            }
                        }
                    }
                }

                item(key = "site-locks") {
                    SiteLocksCard(
                        ui = siteLockUi,
                        onAdd = { showLockDialog = true },
                        onEdit = { lock -> editingLock = lock },
                        onRemove = siteLockViewModel::remove,
                    )
                }
            }
        }

    }

    if (showLockDialog || editingLock != null) {
        val editing = editingLock
        NewSiteLockDialog(
            profiles = siteLockUi.profiles,
            // Editing a lock must not count its own domains as duplicates.
            existingDomains = siteLockUi.rows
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
                    siteLockViewModel.add(domains, node)
                } else {
                    siteLockViewModel.update(id, domains, node)
                }
            },
        )
    }

    pendingDelete?.let { rule ->
        AlertDialog(
            containerColor = StarveilColors.card,
            shape = StarveilShapes.dialog,
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.rules_delete)) },
            text = { Text("${kindLabel(rule.matcher.kind)}: ${rule.matcher.value}") },
            confirmButton = {
                StarveilTextButton(
                    onClick = {
                        viewModel.delete(rule)
                        pendingDelete = null
                    },
                ) {
                    Text(stringResource(R.string.rules_delete))
                }
            },
            dismissButton = {
                StarveilTextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.rules_cancel))
                }
            },
        )
    }

    if (showMarket) {
        RuleMarketDialog(
            packs = state.availablePacks,
            subscribed = state.subscribedPacks,
            failure = state.rulePackFailure,
            onToggle = viewModel::setPackSubscribed,
            onDismiss = { showMarket = false },
        )
    }

    if (showAllFlow) {
        AllFlowDialog(
            records = state.recentFlow,
            onDismiss = { showAllFlow = false },
            // Reserved for Tap-to-Route (docs/16): the row is already the
            // target, so the gesture does not have to be invented later.
        )
    }
}

/**
 * The market, as a sheet over the rules page rather than a screen of its own.
 *
 * A pack is one switch and one line of explanation; a destination with its own
 * back stack would be more navigation than content. When phase two adds
 * user-supplied sources it will need a screen — the entry point is already a
 * single callback, so that is where it changes.
 */
@Composable
private fun RuleMarketDialog(
    packs: List<RulePack>,
    subscribed: Set<String>,
    failure: RulePackFailure?,
    onToggle: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
            containerColor = StarveilColors.card,
            shape = StarveilShapes.dialog,
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rules_market_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(StarveilSpacing.md),
            ) {
                Text(
                    text = stringResource(R.string.rules_market_desc),
                    style = StarveilType.label,
                    color = StarveilColors.ink2,
                )
                if (failure != null) {
                    Text(
                        text = stringResource(
                            R.string.rules_market_failed,
                            packTitle(LocalContext.current, failure.id),
                        ),
                        style = StarveilType.label,
                        color = StarveilColors.errText,
                    )
                }
                packs.forEach { pack ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(role = Role.Switch) {
                                onToggle(pack.id, pack.id !in subscribed)
                            }
                            .padding(vertical = StarveilSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = packTitle(LocalContext.current, pack.id),
                            style = StarveilType.headline,
                            color = StarveilColors.ink,
                            modifier = Modifier.weight(1f),
                        )
                        // What the pack does, not just its name: a reject pack
                        // blocks, a proxy pack sends through the tunnel. The
                        // market is a detail layer, so the effect belongs here.
                        Text(
                            text = stringResource(
                                if (pack.action == RulePackAction.REJECT) {
                                    R.string.rules_pack_action_reject
                                } else {
                                    R.string.rules_pack_action_proxy
                                },
                            ),
                            style = StarveilType.techSmall,
                            color = StarveilColors.ink2,
                        )
                        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                        StarveilSwitch(
                            checked = pack.id in subscribed,
                            onCheckedChange = { onToggle(pack.id, it) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            StarveilTextButton(onClick = onDismiss) {
                Text(stringResource(R.string.rules_market_close))
            }
        },
    )
}

/** The pack's name, or its id when a newer build subscribed to something this one does not know. */
private fun packTitle(context: android.content.Context, id: String): String {
    val res = when (id) {
        RulePacks.ADS_ENHANCED.id -> R.string.rules_pack_ads_enhanced
        RulePacks.ANTI_TRACKING.id -> R.string.rules_pack_anti_tracking
        RulePacks.STREAMING.id -> R.string.rules_pack_streaming
        RulePacks.DEVELOPER.id -> R.string.rules_pack_developer
        RulePacks.AI.id -> R.string.rules_pack_ai
        else -> return id
    }
    return context.getString(res)
}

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
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onMoveTop: () -> Unit,
    onMoveBottom: () -> Unit,
    /** True for the row just created from the add panel. */
    highlighted: Boolean = false,
) {
    val animations = LocalAnimationsEnabled.current
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(StarveilShapes.card)
            .background(if (highlighted) StarveilColors.selBg else Color.Transparent),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // The row toggles; the edit and delete actions stay their own
                // controls below it.
                .clickable(role = Role.Switch) {
                    if (animations) {
                        haptics.performHapticFeedback(
                            if (rule.enabled) {
                                HapticFeedbackType.ToggleOff
                            } else {
                                HapticFeedbackType.Confirm
                            },
                        )
                    }
                    onToggle(!rule.enabled)
                }
                .padding(
                    start = StarveilSpacing.lg,
                    end = StarveilSpacing.md,
                    top = StarveilSpacing.md,
                    bottom = StarveilSpacing.xs,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "#$position",
                style = StarveilType.tech,
                color = StarveilColors.ink2,
                modifier = Modifier.width(ORDER_COLUMN_WIDTH),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = kindLabel(rule.matcher.kind) + ": " + rule.matcher.value,
                    style = StarveilType.headline,
                    color = StarveilColors.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    // The count rides on the action line rather than a row of
                    // its own: it qualifies the action, and a fourth line
                    // would make this row taller than every other row.
                    text = actionLabel(rule.action) + " " +
                        stringResource(R.string.rules_hits_suffix, hits),
                    style = StarveilType.label,
                    color = StarveilColors.ink2,
                )
            }
            StarveilSwitch(checked = rule.enabled, onCheckedChange = onToggle)
        }
        Row(
            modifier = Modifier.padding(
                start = StarveilSpacing.lg,
                end = StarveilSpacing.sm,
                bottom = StarveilSpacing.sm,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StarveilTextAction(
                text = stringResource(R.string.rules_edit),
                onClick = onEdit,
                horizontalPadding = StarveilSpacing.sm,
            )
            StarveilTextAction(
                text = stringResource(R.string.rules_delete),
                onClick = onDelete,
                color = StarveilColors.ink2,
                horizontalPadding = StarveilSpacing.sm,
            )
            // The arrows move one place; a rule at the bottom of a long list
            // needs nineteen of them. These two are the one-action version,
            // and they are disabled at the ends rather than hidden so the row
            // does not change width as the rule moves.
            Text(
                text = stringResource(R.string.rules_move_top),
                style = StarveilType.label,
                color = if (canMoveUp) StarveilColors.accent else StarveilColors.ink2.copy(alpha = 0.4f),
                modifier = Modifier
                    .clip(RoundedCornerShape(StarveilSpacing.xs))
                    .clickable(enabled = canMoveUp, role = Role.Button, onClick = onMoveTop)
                    .padding(horizontal = StarveilSpacing.sm, vertical = StarveilSpacing.xs),
            )
            Text(
                text = stringResource(R.string.rules_move_bottom),
                style = StarveilType.label,
                color = if (canMoveDown) StarveilColors.accent else StarveilColors.ink2.copy(alpha = 0.4f),
                modifier = Modifier
                    .clip(RoundedCornerShape(StarveilSpacing.xs))
                    .clickable(enabled = canMoveDown, role = Role.Button, onClick = onMoveBottom)
                    .padding(horizontal = StarveilSpacing.sm, vertical = StarveilSpacing.xs),
            )
            Spacer(modifier = Modifier.weight(1f))
            StarveilIconAction(
                icon = StarveilIcons.Up,
                contentDescription = stringResource(R.string.rules_move_up),
                onClick = onMoveUp,
                enabled = canMoveUp,
                tint = if (canMoveUp) StarveilColors.ink2 else StarveilColors.ink2.copy(alpha = 0.4f),
            )
            StarveilIconAction(
                icon = StarveilIcons.Down,
                contentDescription = stringResource(R.string.rules_move_down),
                onClick = onMoveDown,
                enabled = canMoveDown,
                tint = if (canMoveDown) StarveilColors.ink2 else StarveilColors.ink2.copy(alpha = 0.4f),
            )
        }
    }
}

/** The order column: wide enough for three digits, which is a long list. */
private val ORDER_COLUMN_WIDTH = 34.dp

/** How wide the "there is more" fade is at the end of a scrolling row. */
/**
 * The last thing evaluated: traffic no rule matched.
 *
 * Rendered as a row so the list has an end, but with no switch and no actions —
 * it is a property of the preset, and pretending it is editable would be a lie.
 */
@Composable
private fun FallbackRow(position: Int, action: RuleAction) {
    Row(
        modifier = Modifier.padding(
            start = StarveilSpacing.lg,
            end = StarveilSpacing.md,
            top = StarveilSpacing.md,
            bottom = StarveilSpacing.md,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "#$position",
            style = StarveilType.tech,
            color = StarveilColors.ink2,
            modifier = Modifier.width(ORDER_COLUMN_WIDTH),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.rules_fallback_title),
                style = StarveilType.headline,
                color = StarveilColors.ink,
            )
            Text(
                text = actionLabel(action),
                style = StarveilType.label,
                color = StarveilColors.ink2,
            )
        }
    }
}



/**
 * Recent decisions, grouped: which rule sent traffic where, and how often.
 *
 * The list used to show five connections and push the rules off the screen.
 * Fifty connections are rarely fifty different answers — grouping is what
 * makes them fit, and the count is the signal: the rule that matched 40 of 50
 * is the rule that explains the tunnel.
 */
@Composable
private fun FlowSection(
    records: List<FlowRecord>,
    onOpenAll: () -> Unit,
) {
    val groups = remember(records) { groupFlow(records) }
    // A fixed preview and "view all" — the expand/collapse row was a third
    // verb on a card that already has one.
    val shown = groups.take(GROUP_ROWS)

    StarveilCard {
        Row(
            modifier = Modifier.padding(
                start = StarveilSpacing.lg,
                end = StarveilSpacing.md,
                top = StarveilSpacing.md,
                bottom = StarveilSpacing.sm,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.rules_flow_title),
                style = StarveilType.headline,
                color = StarveilColors.ink,
                modifier = Modifier.weight(1f),
            )
            if (records.isNotEmpty()) {
                StarveilTextAction(
                    text = stringResource(R.string.rules_flow_view_all, records.size),
                    onClick = onOpenAll,
                    color = StarveilColors.ink2,
                    horizontalPadding = StarveilSpacing.sm,
                )
            }
        }
        if (records.isEmpty()) {
            Text(
                text = stringResource(R.string.rules_flow_empty),
                style = StarveilType.label,
                color = StarveilColors.ink2,
                modifier = Modifier.padding(
                    start = StarveilSpacing.lg,
                    end = StarveilSpacing.lg,
                    bottom = StarveilSpacing.lg,
                ),
            )
        } else {
            shown.forEachIndexed { index, group ->
                if (index > 0) StarveilDivider(startInset = StarveilSpacing.lg)
                FlowGroupRow(group)
            }
        }
    }
}

/** One summary line: the rule, where it sent traffic, and how many times. */
@Composable
private fun FlowGroupRow(group: FlowGroup) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = StarveilSpacing.lg,
                end = StarveilSpacing.lg,
                top = StarveilSpacing.md,
                bottom = StarveilSpacing.md,
            ),
        // Baseline, not centre: the label, the count and the outcome are three
        // different type sizes, and centring them makes the number float.
    ) {
        // The rule's own name, in the mono face: it is an identifier the user
        // typed, not prose.
        Text(
            text = group.rule.ifBlank { stringResource(R.string.rules_flow_default_rule) },
            style = StarveilType.label.copy(fontFamily = MonoFamily),
            color = StarveilColors.ink2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).alignByBaseline(),
        )
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        Text(
            text = group.count.toString(),
            style = StarveilType.numInline.copy(fontFeatureSettings = "tnum"),
            color = StarveilColors.ink,
            modifier = Modifier.alignByBaseline(),
        )
        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
        Text(
            text = stringResource(group.outcome.labelRes()),
            style = StarveilType.label,
            color = group.outcome.colour(),
            modifier = Modifier.alignByBaseline(),
        )
    }
}

/**
 * Every decision, densely, with a search and a scroll that pauses the feed.
 *
 * Pausing is not a preference: a list that reorders under a moving finger is
 * unreadable, so while the list is scrolling it shows the snapshot taken when
 * the scroll began and picks the live feed back up when it stops.
 *
 * Rows are not clickable: Tap-to-Route (docs/16) has not landed, and a row
 * that ripples and does nothing is worse than a row that is plainly text.
 */
@Composable
private fun AllFlowDialog(
    records: List<FlowRecord>,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
                    val listState = rememberLazyListState()
            val latest by rememberUpdatedState(records)
            var frozen by remember { mutableStateOf<List<FlowRecord>>(emptyList()) }
            var paused by remember { mutableStateOf(false) }
            // Pause on movement, not on "isScrollInProgress": the latter is
            // only true while the gesture is live, which is exactly when a
            // screenshot cannot be taken — and a list that resumes the instant
            // the finger lifts still jumps under the reader. Any change of the
            // first visible item freezes the feed, and it stays frozen for a
            // beat after the last change.
            LaunchedEffect(listState) {
                snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                    .drop(1)
                    .collectLatest {
                        frozen = latest
                        paused = true
                        delay(PAUSE_AFTER_SCROLL_MS)
                        paused = false
                    }
            }
            val source = if (paused) frozen else records
            val needle = query.trim()
            val filtered = remember(source, needle) {
                if (needle.isEmpty()) {
                    source
                } else {
                    source.filter { record ->
                        record.label.contains(needle, ignoreCase = true) ||
                            record.destination.contains(needle, ignoreCase = true) ||
                            record.rule.contains(needle, ignoreCase = true)
                    }
                }
            }

            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = StarveilSpacing.lg,
                            top = StarveilSpacing.lg,
                            end = StarveilSpacing.sm,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.rules_flow_title),
                        style = StarveilType.title,
                        color = StarveilColors.ink,
                        modifier = Modifier.weight(1f),
                    )
                    if (paused) {
                        Text(
                            text = stringResource(R.string.rules_flow_paused),
                            style = StarveilType.tech,
                            color = StarveilColors.ink2,
                        )
                    }
                    StarveilTextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.rules_flow_close))
                    }
                }
                StarveilTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = stringResource(R.string.rules_flow_search_hint),
                                        modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = StarveilSpacing.lg, vertical = StarveilSpacing.sm),
                )
                if (filtered.isEmpty()) {
                    EmptyState(
                        title = stringResource(R.string.rules_flow_no_match_title),
                        body = stringResource(R.string.rules_flow_no_match_body),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        // weight, not fillMaxSize: inside a Column the latter
                        // measures against the parent's full height, so the
                        // viewport extended past the window and the list
                        // believed all 40 rows already fit — it could not
                        // scroll, and the last rows were unreachable.
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(
                            start = StarveilSpacing.lg,
                            end = StarveilSpacing.lg,
                            bottom = StarveilSpacing.lg,
                        ),
                    ) {
                        items(filtered, key = { it.connectionId }) { record ->
                            DenseFlowRow(record)
                        }
                    }
                }
            }
        }
    }
}

/** One line: time, what was asked for, which rule, where it went. */
@Composable
private fun DenseFlowRow(record: FlowRecord) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
    ) {
        Text(
            text = FLOW_TIME.format(
                Instant.ofEpochMilli(record.createdAtMs).atZone(ZoneId.systemDefault()),
            ),
            style = StarveilType.tech,
            fontFamily = FontFamily.Monospace,
            color = StarveilColors.ink2,
        )
        Text(
            text = record.label,
            style = StarveilType.label,
            color = StarveilColors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1.2f),
        )
        Text(
            text = record.rule.ifBlank { stringResource(R.string.rules_flow_default_rule) },
            style = StarveilType.tech,
            color = StarveilColors.ink2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1.3f),
        )
        Text(
            text = stringResource(record.outcome.labelRes()),
            style = StarveilType.tech,
            color = record.outcome.colour(),
        )
    }
}

@Composable
private fun FlowOutcome.labelRes(): Int = when (this) {
    // The same three words the rule list uses for its actions, so the two
    // halves of this screen cannot end up calling one outcome two things (K1).
    FlowOutcome.PROXY -> R.string.rules_action_proxy
    FlowOutcome.DIRECT -> R.string.rules_action_direct
    FlowOutcome.BLOCK -> R.string.rules_action_block
}

@Composable
private fun FlowOutcome.colour(): Color = when (this) {
    FlowOutcome.PROXY -> StarveilColors.accent
    FlowOutcome.DIRECT -> StarveilColors.ok
    FlowOutcome.BLOCK -> StarveilColors.errText
}

/** Keys and counts for the flow section. */
private const val FLOW_HEADER_KEY = "flow-header"
private const val BEGINNER_KEY = "beginner"
private const val PRESET_KEY = "mainland-preset"

/** Matches the node card on the Nodes screen; the two are the same kind of thing. */
/**
 * How many groups the summary shows before "show all".
 *
 * The adapter keeps a ring of 100; this is what is glanceable. The rest are one
 * tap away in the full list, which is where 100 rows belong.
 */
private const val GROUP_ROWS = 5

/** How long the feed stays frozen after the list stops moving. */
private const val PAUSE_AFTER_SCROLL_MS = 900L

/** The same shape the log viewer uses, so two lists of times read alike. */
private val FLOW_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

/**
 * The example for the value field, per matcher.
 *
 * These are not decoration: `domain` is an exact host and `domain_suffix` is
 * that host plus everything under it, so the same string means two different
 * matches. The examples come from the fields sing-box actually receives (see
 * `ConfigBuilder`, which writes `kind.wireName to listOf(value)`).
 */
@Composable
internal fun kindLabel(kind: MatcherKind): String = stringResource(
    when (kind) {
        MatcherKind.DOMAIN -> R.string.rules_kind_domain
        MatcherKind.DOMAIN_SUFFIX -> R.string.rules_kind_domain_suffix
        MatcherKind.DOMAIN_KEYWORD -> R.string.rules_kind_domain_keyword
        MatcherKind.IP_CIDR -> R.string.rules_kind_ip_cidr
    },
)

@Composable
internal fun actionLabel(action: RuleAction): String = stringResource(
    when (action) {
        RuleAction.PROXY -> R.string.rules_action_proxy
        RuleAction.DIRECT -> R.string.rules_action_direct
        RuleAction.BLOCK -> R.string.rules_action_block
    },
)

/**
 * The first frame: the page's three cards, drawn as blocks.
 *
 * Rendering the real cards while the database is still opening showed a
 * policy and a rule set the kernel had not been told about yet — a fake state
 * that lasted a frame and was indistinguishable from the real one.
 */
@Composable
private fun RulesLoadingState() {
    val alpha = rememberSkeletonAlpha()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = StarveilSpacing.pageMargin, vertical = StarveilSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(StarveilSpacing.md),
    ) {
        StarveilCard {
            Column(modifier = Modifier.padding(StarveilSpacing.lg)) {
                StarveilSkeletonBlock(alpha, Modifier.width(120.dp).height(14.dp))
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilSkeletonBlock(alpha, Modifier.fillMaxWidth().height(44.dp))
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                StarveilSkeletonBlock(alpha, Modifier.fillMaxWidth().height(44.dp))
            }
        }
        StarveilCard {
            Column(modifier = Modifier.padding(StarveilSpacing.lg)) {
                StarveilSkeletonBlock(alpha, Modifier.width(90.dp).height(14.dp))
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilSkeletonBlock(alpha, Modifier.fillMaxWidth().height(36.dp))
            }
        }
        StarveilCard {
            Column(modifier = Modifier.padding(StarveilSpacing.lg)) {
                StarveilSkeletonBlock(alpha, Modifier.width(140.dp).height(14.dp))
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilSkeletonBlock(alpha, Modifier.fillMaxWidth().height(72.dp))
            }
        }
    }
}

/** 「模式」：three choices, one in force. */
@Composable
private fun ModeCard(
    preset: RoutePreset,
    /** The rule set failed verification, so no mode is actually in force. */
    failed: Boolean,
    onSelect: (RoutePreset) -> Unit,
) {
    StarveilCard {
        if (failed) {
            Text(
                text = stringResource(R.string.rules_mode_not_in_force),
                style = StarveilType.label,
                color = StarveilColors.errText,
                modifier = Modifier.padding(
                    start = StarveilSpacing.lg,
                    end = StarveilSpacing.lg,
                    top = StarveilSpacing.md,
                ),
            )
        }
        PresetRow(
            title = stringResource(R.string.rules_preset_title),
            description = stringResource(R.string.rules_preset_desc),
            selected = !failed && preset == RoutePreset.BYPASS_MAINLAND,
            onSelect = { onSelect(RoutePreset.BYPASS_MAINLAND) },
        )
        StarveilDivider(startInset = TEXT_COLUMN_INSET)
        PresetRow(
            title = stringResource(R.string.rules_preset_proxy_title),
            description = stringResource(R.string.rules_preset_proxy_desc),
            selected = !failed && preset == RoutePreset.GLOBAL_PROXY,
            onSelect = { onSelect(RoutePreset.GLOBAL_PROXY) },
        )
        StarveilDivider(startInset = TEXT_COLUMN_INSET)
        PresetRow(
            title = stringResource(R.string.rules_preset_direct_title),
            description = stringResource(R.string.rules_preset_direct_desc),
            selected = !failed && preset == RoutePreset.GLOBAL_DIRECT,
            onSelect = { onSelect(RoutePreset.GLOBAL_DIRECT) },
        )
        // The built-in LAN rule, as a footnote to the group it belongs to:
        // it is in force for every preset above, so a row of its own read as
        // a fourth choice. It stays said, because the effective list is only
        // a count now.
        Text(
            text = stringResource(R.string.rules_lan_footnote),
            style = StarveilType.labelSmall,
            color = StarveilColors.ink2,
            modifier = Modifier.padding(
                start = TEXT_COLUMN_INSET,
                end = StarveilSpacing.lg,
                top = StarveilSpacing.xs,
                bottom = StarveilSpacing.md,
            ),
        )
    }
}

/** 「规则集」：what the preset routes by, and the ad switch on top of it. */
@Composable
private fun RuleSetsCard(
    failed: Boolean,
    blockAds: Boolean,
    onToggleAds: (Boolean) -> Unit,
    ruleSetStatus: RulesViewModel.RuleSetStatus,
    onCheckRuleSets: () -> Unit,
) {
    StarveilCard {
        RuleSetVersionRow(status = ruleSetStatus, onCheck = onCheckRuleSets)
        // Persistent, not only the Snackbar: the condition lasts until a
        // verified download succeeds, and the counts would otherwise go on
        // claiming rules that are not in the config.
        if (failed) {
            Text(
                text = stringResource(R.string.rules_ruleset_failed),
                style = StarveilType.label,
                color = StarveilColors.errText,
                modifier = Modifier.padding(
                    start = TEXT_COLUMN_INSET,
                    end = StarveilSpacing.lg,
                    bottom = StarveilSpacing.md,
                ),
            )
        }
        StarveilDivider(startInset = StarveilSpacing.lg)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                // The whole row toggles: a switch is a state readout, not the
                // only place a finger may land.
                .clickable(role = Role.Switch) { onToggleAds(!blockAds) }
                .padding(
                    start = StarveilSpacing.lg,
                    end = StarveilSpacing.md,
                    top = StarveilSpacing.sm,
                    bottom = StarveilSpacing.sm,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.rules_block_ads_title),
                style = StarveilType.headline,
                color = StarveilColors.ink,
                modifier = Modifier.weight(1f),
            )
            StarveilSwitch(checked = blockAds, onCheckedChange = onToggleAds)
        }
        // The explanation belongs to the card, not to the row: under it, once,
        // in the same small grey line every other group uses.
        GroupFootnote(stringResource(R.string.rules_block_ads_desc))
    }
}

/**
 * 「更多」：the entries that lead elsewhere, and the count of what is in force.
 *
 * Each entry is its own card: one question, one 56dp row, one footnote.
 */
@Composable
private fun MoreCard(
    presetRules: List<PresetRule>,
    userRuleCount: Int,
    /** Apps routed individually: each one is a rule in the config too. */
    perAppRoutes: Int,
    subscribedPacks: Set<String>,
    /** Subscribed packs whose file failed verification: not in the config. */
    failedPacks: Int,
    /** Site locks add one reject rule each. */
    siteLocks: Int,
    onOpenMarket: () -> Unit,
    onOpenPerApp: () -> Unit,
) {
    // What the kernel will actually be told: a preset that could not download
    // its files degrades at connect time. A count now, not a list — the list
    // was the third place this page counted rules.
    val systemRules = presetRules.size +
        (subscribedPacks.size - failedPacks).coerceAtLeast(0) +
        siteLocks
    // Per-app routes are the user's rules too: the config emits one per app,
    // so the count and its "of yours" share both have to include them.
    val userRules = userRuleCount + perAppRoutes
    // One card per entry: each answers a different question, and each keeps its
    // one-line explanation under its own row. Three rows in one card could only
    // have shared one footnote, which would have said nothing about any of them.
    Column(verticalArrangement = Arrangement.spacedBy(StarveilSpacing.md)) {
        StarveilCard {
            EntryRow(
                title = stringResource(R.string.rules_market_title),
                value = stringResource(R.string.rules_market_subscribed, subscribedPacks.size),
                onClick = onOpenMarket,
            )
            GroupFootnote(stringResource(R.string.rules_market_desc))
        }
        StarveilCard {
            EntryRow(
                title = stringResource(R.string.rules_per_app_title),
                onClick = onOpenPerApp,
            )
            GroupFootnote(stringResource(R.string.rules_per_app_desc))
        }
        StarveilCard {
            EntryRow(
                title = stringResource(R.string.rules_effective_count_title),
                value = (systemRules + userRules).toString(),
            )
            GroupFootnote(
                if (userRules == 0) {
                    stringResource(R.string.rules_effective_count_system, systemRules)
                } else {
                    stringResource(
                        R.string.rules_effective_count_breakdown,
                        systemRules,
                        userRules,
                    )
                },
            )
        }
    }
}

/**
 * A row that opens something, with its value and a chevron on the right.
 *
 * One line, 56dp: title, value, chevron. The sentence that used to sit under
 * the title is the card's footnote now, where it explains the group once
 * instead of every row repeating it.
 */
@Composable
private fun EntryRow(
    title: String,
    value: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(
                start = StarveilSpacing.lg,
                end = if (onClick != null) StarveilSpacing.md else StarveilSpacing.lg,
                top = StarveilSpacing.sm,
                bottom = StarveilSpacing.sm,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = StarveilType.headline,
            color = StarveilColors.ink,
            modifier = Modifier.weight(1f),
        )
        if (value != null) {
            Spacer(modifier = Modifier.width(StarveilSpacing.md))
            Text(text = value, style = StarveilType.label, color = StarveilColors.accent)
        }
        if (onClick != null) {
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            Icon(
                imageVector = StarveilIcons.Chevron,
                contentDescription = null,
                tint = StarveilColors.ink2,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * A group caption above a card.
 *
 * The list already owns the 24dp page margin, so this caption only adds the
 * air above it; the list's own 12dp gap is what separates it from the card.
 */
@Composable
private fun GroupTitle(text: String) {
    Text(
        text = text.uppercase(),
        style = StarveilType.tech,
        color = StarveilColors.ink2,
        modifier = Modifier.padding(top = StarveilSpacing.lg),
    )
}

/**
 * A card's one-line explanation, under its row.
 *
 * The ruling: a row is one line; whatever it would have said as a subtitle is
 * said once, at the bottom of the card, in the small grey line. It is inside
 * the card because that is where this page has always kept its footnotes
 * (the LAN note in the mode card).
 */
@Composable
private fun GroupFootnote(text: String) {
    Text(
        text = text,
        style = StarveilType.tech,
        color = StarveilColors.ink2,
        modifier = Modifier.padding(
            start = StarveilSpacing.lg,
            end = StarveilSpacing.md,
            top = StarveilSpacing.xs,
            bottom = StarveilSpacing.md,
        ),
    )
}

@Composable
private fun PresetRow(
    title: String,
    description: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val animations = LocalAnimationsEnabled.current
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = {
                    if (animations) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onSelect()
                },
            )
            .padding(
                start = StarveilSpacing.lg,
                end = StarveilSpacing.lg,
                top = StarveilSpacing.md,
                bottom = StarveilSpacing.md,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The mark is an accent ring with an accent dot, or an empty ring: a
        // Material radio button would bring its own tint and its own size.
        Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .border(
                        1.5.dp,
                        if (selected) StarveilColors.accent else StarveilColors.ink2,
                        CircleShape,
                    ),
            )
            // The dot grows in rather than popping; reduced motion keeps the
            // instant swap.
            val dotScale by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (selected) 1f else 0f,
                animationSpec = if (animations) {
                    androidx.compose.animation.core.tween(140)
                } else {
                    androidx.compose.animation.core.tween(0)
                },
                label = "preset-dot",
            )
            if (dotScale > 0.01f) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .graphicsLayer {
                            scaleX = dotScale
                            scaleY = dotScale
                            alpha = dotScale
                        }
                        .clip(CircleShape)
                        .background(StarveilColors.accent),
                )
            }
        }
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = StarveilType.headline, color = StarveilColors.ink)
            Text(text = description, style = StarveilType.label, color = StarveilColors.ink2)
        }
    }
}

/** Where a preset row's text starts: the card's padding, the mark, the gap. */
private val TEXT_COLUMN_INSET = 48.dp

/** How long a freshly created rule stays highlighted. */
private const val HIGHLIGHT_MS = 1200L

/**
 * How old the rule sets are, and a way to ask for newer ones.
 *
 * The date is the upstream commit's, not the install's: what matters is when
 * the rules were published, and a commit hash answers a different question.
 *
 * This is a caption inside the card, not another row. "Rule sets" was set in
 * the same 17sp semibold as the three presets above it, so it read as a fourth
 * choice; the label is now the uppercase mono the hub already uses between
 * groups. The action is the label-sized accent text a rule row uses for Edit,
 * not a Material button: the button's 40dp height opened a hole between the
 * label and the date, and its 14sp medium weight made one secondary action the
 * loudest thing on the page.
 */
@Composable
private fun RuleSetVersionRow(
    status: RulesViewModel.RuleSetStatus,
    onCheck: () -> Unit,
) {
    val checking = status.state == RulesViewModel.RuleSetStatus.State.Checking
    val failed = status.state == RulesViewModel.RuleSetStatus.State.Failed
    val statusText = when (status.state) {
        RulesViewModel.RuleSetStatus.State.UpToDate -> stringResource(
            R.string.rules_version_uptodate_upstream,
            status.version ?: stringResource(R.string.rules_version_unknown),
        )
        RulesViewModel.RuleSetStatus.State.Updated ->
            stringResource(R.string.rules_version_updated)
        RulesViewModel.RuleSetStatus.State.Failed ->
            stringResource(R.string.rules_version_failed)
        else -> status.version ?: stringResource(R.string.rules_version_unknown)
    }
    val dotColor = when (status.state) {
        RulesViewModel.RuleSetStatus.State.UpToDate,
        RulesViewModel.RuleSetStatus.State.Updated,
        -> StarveilColors.ok
        RulesViewModel.RuleSetStatus.State.Failed -> StarveilColors.err
        else -> StarveilColors.ink2
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = StarveilSpacing.lg,
                // 8dp here plus the action's own 4dp puts the label's right
                // edge on the switches' 12dp, so the card has one right edge.
                end = StarveilSpacing.sm,
                top = StarveilSpacing.md,
                bottom = StarveilSpacing.md,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.rules_version_title).uppercase(),
                style = StarveilType.tech,
                color = StarveilColors.ink2,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(
                    if (checking) R.string.rules_version_checking else R.string.rules_version_check,
                ),
                style = StarveilType.label,
                color = if (checking) StarveilColors.ink2 else StarveilColors.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(StarveilSpacing.xs))
                    .clickable(enabled = !checking, role = Role.Button, onClick = onCheck)
                    .padding(horizontal = StarveilSpacing.xs, vertical = StarveilSpacing.sm),
            )
        }
        Row(
            modifier = Modifier.padding(top = StarveilSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(dotColor, CircleShape),
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            Text(
                text = statusText,
                style = StarveilType.label,
                color = if (failed) StarveilColors.errText else StarveilColors.ink2,
            )
        }
    }
}

/**
 * The locks, on the page that owns routing.
 *
 * A row says the domains, the node, and — when the node is gone — that the
 * sites are blocked rather than quietly routed elsewhere. That is the whole
 * point of a lock, so it is said in red, not in a footnote.
 */
@Composable
private fun SiteLocksCard(
    ui: SiteLockUi,
    onAdd: () -> Unit,
    onEdit: (com.justnpcx.starveil.core.model.SiteLock) -> Unit,
    onRemove: (Long) -> Unit,
) {
    StarveilCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = StarveilSpacing.lg,
                    end = StarveilSpacing.md,
                    top = StarveilSpacing.md,
                    bottom = StarveilSpacing.sm,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.site_lock_title),
                style = StarveilType.headline,
                color = StarveilColors.ink,
                modifier = Modifier.weight(1f),
            )
            StarveilTextAction(
                text = stringResource(R.string.site_lock_add),
                onClick = onAdd,
                horizontalPadding = StarveilSpacing.sm,
            )
        }
        if (ui.applying) {
            Text(
                text = stringResource(R.string.site_lock_applying),
                style = StarveilType.tech,
                color = StarveilColors.accent,
                modifier = Modifier.padding(
                    start = StarveilSpacing.lg,
                    end = StarveilSpacing.lg,
                    bottom = StarveilSpacing.sm,
                ),
            )
        }
        if (ui.rows.isEmpty()) {
            Text(
                text = stringResource(R.string.site_lock_empty),
                style = StarveilType.label,
                color = StarveilColors.ink2,
                modifier = Modifier.padding(
                    start = StarveilSpacing.lg,
                    end = StarveilSpacing.lg,
                    bottom = StarveilSpacing.md,
                ),
            )
        } else {
            ui.rows.forEachIndexed { index, row ->
                if (index > 0) StarveilDivider(startInset = StarveilSpacing.lg)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = StarveilSpacing.lg,
                            end = StarveilSpacing.md,
                            top = StarveilSpacing.md,
                            bottom = StarveilSpacing.md,
                        ),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = buildString {
                                append(
                                    row.lock.domainSuffixes.joinToString(", ").ifEmpty {
                                        row.lock.addressRanges.firstOrNull().orEmpty()
                                    },
                                )
                                val ranges = row.lock.addressRanges.size
                                if (ranges > 0 && row.lock.domainSuffixes.isNotEmpty()) {
                                    append("  ")
                                    append(
                                        stringResource(R.string.site_lock_ranges, ranges),
                                    )
                                }
                            },
                            style = StarveilType.headline,
                            color = StarveilColors.ink,
                            modifier = Modifier.weight(1f),
                        )
                        StarveilTextAction(
                            text = stringResource(R.string.site_lock_edit),
                            onClick = { onEdit(row.lock) },
                            horizontalPadding = StarveilSpacing.sm,
                        )
                        StarveilTextAction(
                            text = stringResource(R.string.site_lock_delete),
                            onClick = { onRemove(row.lock.id) },
                            color = StarveilColors.ink2,
                            horizontalPadding = StarveilSpacing.sm,
                        )
                    }
                    Text(
                        text = if (row.available) {
                            row.lock.nodeName
                        } else {
                            stringResource(R.string.site_lock_invalid, row.lock.nodeName)
                        },
                        style = StarveilType.label,
                        color = if (row.available) StarveilColors.ink2 else StarveilColors.err,
                    )
                }
            }
        }
    }
}

/**
 * A new lock: the domains, then the one node they must use.
 *
 * Save is live only when both are present: a lock without a node has nothing
 * to be locked to, and the app must not invent one.
 */
@Composable
private fun NewSiteLockDialog(
    profiles: List<com.justnpcx.starveil.core.model.Profile>,
    existingDomains: Set<String>,
    initial: com.justnpcx.starveil.core.model.SiteLock? = null,
    onDismiss: () -> Unit,
    onSave: (List<String>, com.justnpcx.starveil.core.model.Profile) -> Unit,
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

    AlertDialog(
        containerColor = StarveilColors.card,
        shape = StarveilShapes.dialog,
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.site_lock_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.site_lock_domains_hint),
                    style = StarveilType.label,
                    color = StarveilColors.ink2,
                )
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                // One tap fills in a service's whole set: its name suffixes
                // and the address ranges published for it. The text field
                // stays editable, so a preset is a starting point rather than
                // a closed list.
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
                    horizontalArrangement = Arrangement.spacedBy(StarveilSpacing.xs),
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
                OutlinedTextField(
                    value = domains,
                    onValueChange = { domains = it },
                    singleLine = false,
                    minLines = 2,
                    label = { Text(stringResource(R.string.site_lock_domains)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (invalid || duplicate) {
                    Spacer(modifier = Modifier.height(StarveilSpacing.xs))
                    Text(
                        text = stringResource(
                            if (invalid) R.string.site_lock_invalid_target
                            else R.string.site_lock_duplicate,
                        ),
                        style = StarveilType.label,
                        color = StarveilColors.errText,
                    )
                }
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                Text(
                    text = stringResource(R.string.site_lock_node),
                    style = StarveilType.label,
                    color = StarveilColors.ink2,
                )
                // One searchable list for every "which node?" in the app; the
                // local copy cut the list at eight and had no filter.
                NodeChoiceList(
                    profiles = profiles,
                    isSelected = { it.id == selected?.id },
                    onSelect = { selected = it },
                    searchLabel = stringResource(R.string.site_lock_node_search),
                    emptyText = stringResource(R.string.site_lock_node_empty),
                )
            }
        },
        confirmButton = {
            StarveilTextButton(
                onClick = { selected?.let { onSave(normalized, it) } },
                enabled = normalized.isNotEmpty() && !invalid && !duplicate && selected != null,
            ) {
                Text(stringResource(R.string.rules_save))
            }
        },
        dismissButton = {
            StarveilTextButton(onClick = onDismiss) { Text(stringResource(R.string.rules_cancel)) }
        },
    )
}
