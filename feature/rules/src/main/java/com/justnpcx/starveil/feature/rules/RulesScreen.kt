package com.justnpcx.starveil.feature.rules

import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.foundation.focusable
import androidx.compose.material3.OutlinedTextField
import com.justnpcx.starveil.core.model.normalizeSiteLockTarget
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Icon
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.ui.components.StarveilRadio
import com.justnpcx.starveil.core.ui.components.SwipeDeleteGhostHost
import com.justnpcx.starveil.core.ui.components.SwipeDeleteRow
import com.justnpcx.starveil.core.ui.components.rememberSwipeDeleteGhost
import com.justnpcx.starveil.core.ui.components.StarveilTextField
import com.justnpcx.starveil.core.data.ruleset.RulePackFailure
import com.justnpcx.starveil.core.kernel.config.ConfigBuilder
import com.justnpcx.starveil.core.data.ruleset.RulePacks
import com.justnpcx.starveil.core.model.CountryFlags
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
import com.justnpcx.starveil.core.ui.components.StarveilButton
import com.justnpcx.starveil.core.ui.components.StarveilEntryRow
import com.justnpcx.starveil.core.ui.components.MiddleEllipsisText
import com.justnpcx.starveil.core.ui.components.SegmentedSubline
import com.justnpcx.starveil.core.ui.components.SublineSegment
import com.justnpcx.starveil.core.ui.components.StarveilInlineError
import com.justnpcx.starveil.core.ui.components.StarveilGroupHeader
import com.justnpcx.starveil.core.ui.components.StarveilSkeletonBlock
import com.justnpcx.starveil.core.ui.components.rememberSkeletonAlpha
import com.justnpcx.starveil.core.ui.components.AppearOnFirstShow
import com.justnpcx.starveil.core.ui.components.rememberAppearance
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
import com.justnpcx.starveil.core.ui.components.StarveilDialogActions
import com.justnpcx.starveil.core.ui.components.StarveilDialogCloseButton
import com.justnpcx.starveil.core.ui.components.StarveilIconAction
import com.justnpcx.starveil.core.ui.components.StarveilMoreMenu
import com.justnpcx.starveil.core.ui.components.StarveilSwitch
import com.justnpcx.starveil.core.ui.icons.StarveilIcons
import com.justnpcx.starveil.core.ui.theme.MonoFamily
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import com.justnpcx.starveil.core.ui.util.focusRing
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.components.StarveilDropdownMenuItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop

/**
 * Rules — the routing table, in the order it is evaluated.
 *
 * A rule matches a domain or an IP range and then decides where that traffic
 * goes. With no rules everything falls through to the proxy (the route's
 * `final`), which is the honest default for a proxy client.
 */
@Composable
fun RulesScreen(
    /** Opens the per-app routing screen, which lives with the other settings. */
    onOpenPerApp: () -> Unit = {},
    /** Opens the full-screen rule editor: 0 for a new rule, else the row's id. */
    onOpenRuleEditor: (Long) -> Unit = {},
    /** Opens the full flow table; the overview keeps only the summary. */
    onOpenFlow: () -> Unit = {},
    viewModel: RulesViewModel = hiltViewModel(),
    siteLockViewModel: SiteLockViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ruleSetStatus by viewModel.ruleSetState.collectAsStateWithLifecycle()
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
        view.announceForAccessibility(context.getString(com.justnpcx.starveil.core.ui.R.string.core_deleted, rule.matcher.value))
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
    var flowExpanded by remember { mutableStateOf(false) }
    var showLockDialog by remember { mutableStateOf(false) }
    var editingLock by remember { mutableStateOf<com.justnpcx.starveil.core.model.SiteLock?>(null) }
    val siteLockUi by siteLockViewModel.state.collectAsStateWithLifecycle()
    // §5.2. Hoisted out of the LazyColumn so a row scrolled away and back does
    // not replay its entrance.
    val appearance = rememberAppearance()
    val swipeGhost = rememberSwipeDeleteGhost()
    var sawSkeleton by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.loading) {
        if (state.loading) sawSkeleton = true
    }

    // The add door belongs to the block it adds to, not to the page: this
    // page holds rules, rule packs, site locks and a flow preview, and a
    // single + in the bar silently meant "a rule". Each block's caption owns
    // its own Add, at the same 48dp target.

    // A failed rule set or pack says so in its own card. It used to be a
    // snackbar as well — fired again on every entry, because the failure is
    // stored — and the card already carries the red line.

    if (state.loading) {
        RulesLoadingState()
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            // The ruler lives on each block: header top 16, header-to-card 8,
            // card-to-next-group 16. No blanket list spacing that would make
            // every header-to-card gap 12.
            contentPadding = PaddingValues(
                start = StarveilSpacing.pageMargin,
                top = StarveilSpacing.none,
                end = StarveilSpacing.pageMargin,
                bottom = StarveilSpacing.navContentInset,
            ),
            verticalArrangement = Arrangement.spacedBy(StarveilSpacing.none),
        ) {
            item(key = "mode") {
                Column {
                    StarveilGroupHeader(
                        text = stringResource(R.string.rules_mode_group),
                        horizontalInset = StarveilSpacing.none,
                    )
                    ModeCard(
                        preset = state.preset,
                        failed = state.ruleSetFailure != null,
                        onSelect = viewModel::setPreset,
                    )
                }
            }
            item(key = "rulesets") {
                Column {
                    StarveilGroupHeader(
                        text = stringResource(R.string.rules_ruleset_group),
                        horizontalInset = StarveilSpacing.none,
                    )
                    RuleSetsCard(
                        failed = state.ruleSetFailure != null,
                        blockAds = state.blockAds,
                        onToggleAds = viewModel::setBlockAds,
                        ruleSetStatus = ruleSetStatus,
                        onCheckRuleSets = viewModel::checkRuleSets,
                    )
                }
            }
            item(key = "more") {
                Column {
                    StarveilGroupHeader(
                        text = stringResource(R.string.rules_more),
                        horizontalInset = StarveilSpacing.none,
                    )
                    MoreCard(
                        breakdown = state.breakdown(),
                        subscribedPacks = state.subscribedPacks,
                        onOpenMarket = { showMarket = true },
                        onOpenPerApp = onOpenPerApp,
                    )
                }
            }

            // The kernel's actual decisions sit above the rules that were
            // meant to produce them: the list is what was configured, this
            // is what happened, and the difference is the whole point.
            item(key = FLOW_HEADER_KEY) {
                Column(modifier = Modifier.padding(top = StarveilSpacing.groupGap)) {
                    FlowSection(
                        records = state.recentFlow,
                        onOpen = onOpenFlow,
                    )
                }
            }

            item(key = "rules-group") {
                Column {
                    StarveilGroupHeader(
                        text = stringResource(R.string.rules_rules_group),
                        actionLabel = stringResource(R.string.rules_add),
                        onAction = { onOpenRuleEditor(0L) },
                        horizontalInset = StarveilSpacing.none,
                    )
                    if (state.isEmpty) {
                        StarveilCard {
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
                    } else {
                        // One card for the user's rules. The rows are plain
                        // children of the card's Column: animateBounds inside
                        // a LazyColumn item rewrote row placement during
                        // scroll and made the whole card vanish mid-fling.
                        StarveilCard {
                            state.rules.forEachIndexed { index, rule ->
                                if (index > 0) {
                                    StarveilDivider(startInset = StarveilSpacing.cardInset)
                                }
                                key(rule.id) {
                                    AppearOnFirstShow(
                                        key = "r-" + rule.id,
                                        index = index,
                                        seen = appearance,
                                        play = !sawSkeleton,
                                    ) {
                                        val rowFocus = remember(rule.id) { FocusRequester() }
                                        DisposableEffect(rule.id) {
                                            focusRequesters[rule.id] = rowFocus
                                            onDispose { focusRequesters.remove(rule.id) }
                                        }
                                        SwipeDeleteRow(
                                            onDelete = { deleteRule(rule) },
                                            deleteLabel = stringResource(com.justnpcx.starveil.core.ui.R.string.core_delete),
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
                            StarveilDivider(startInset = StarveilSpacing.cardInset)
                            FallbackRow(
                                position = state.rules.size + 1,
                                action = state.fallbackAction(),
                            )
                        }
                    }
                }
            }

            item(key = "site-locks-group") {
                Column {
                    StarveilGroupHeader(
                        text = stringResource(R.string.site_lock_title),
                        actionLabel = stringResource(R.string.site_lock_add),
                        onAction = { showLockDialog = true },
                        horizontalInset = StarveilSpacing.none,
                    )
                    SiteLocksCard(
                        ui = siteLockUi,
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

    // E-G3: the rules list's ghost landing — a full-page overlay inside the
    // page root Box; the rows live in one card Column.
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
            text = { Text("${kindLabel(rule.matcher.kind)}: ${rule.matcher.value}") },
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

/**
 * The market, as a sheet over the rules page rather than a screen of its own.
 *
 * A pack is one switch and one line of explanation; a destination with its own
 * back stack would be more navigation than content. When phase two adds
 * user-supplied sources it will need a screen — the entry point is already a
 * single callback, so that is where it changes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleMarketDialog(
    packs: List<RulePack>,
    subscribed: Set<String>,
    failure: RulePackFailure?,
    onToggle: (String, Boolean) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            Text(
                text = stringResource(R.string.rules_market_title),
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                modifier = Modifier.padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.lg,
                ),
            )
            Text(
                text = stringResource(R.string.rules_market_desc),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(
                    start = StarveilSpacing.pageMargin,
                    end = StarveilSpacing.pageMargin,
                    top = StarveilSpacing.xs,
                ),
            )
            if (failure != null) {
                StarveilInlineError(
                    message = stringResource(
                        R.string.rules_market_failed,
                        packTitle(LocalContext.current, failure.id),
                    ),
                    onRetry = onRetry,
                    modifier = Modifier.padding(
                        start = StarveilSpacing.pageMargin,
                        end = StarveilSpacing.pageMargin,
                        top = StarveilSpacing.sm,
                    ),
                )
            }
            Spacer(modifier = Modifier.height(StarveilSpacing.sm))
            packs.forEach { pack ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = StarveilSpacing.rowHeight)
                        .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
                        .toggleable(
                            value = pack.id in subscribed,
                            role = Role.Switch,
                            onValueChange = { next -> onToggle(pack.id, next) },
                        )
                        .padding(horizontal = StarveilSpacing.pageMargin),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = packTitle(LocalContext.current, pack.id),
                        style = StarveilType.rowTitle,
                        color = StarveilColors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(
                            if (pack.action == RulePackAction.REJECT) {
                                R.string.rules_pack_action_reject
                            } else {
                                R.string.rules_pack_action_proxy
                            },
                        ),
                        style = StarveilType.tech,
                        color = StarveilColors.ink2,
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                    // The whole row is the switch target; the switch is a readout.
                    StarveilSwitch(
                        checked = pack.id in subscribed,
                        onCheckedChange = null,
                    )
                }
            }
            // Close sits 16dp under the last switch row.
            Spacer(modifier = Modifier.height(StarveilSpacing.lg))
            StarveilDialogCloseButton(
                label = stringResource(R.string.rules_market_close),
                onClick = onDismiss,
                modifier = Modifier.padding(horizontal = StarveilSpacing.pageMargin),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.lg))
        }
    }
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

@OptIn(ExperimentalFoundationApi::class)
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
    val pressScale by animateFloatAsState(
        targetValue = if (motionScale > 0f && pressed) Motion.scaleLongPressRow else 1f,
        animationSpec = Motion.enter(Motion.micro, motionScale),
        label = "rule-press",
    )
    val deleteLabel = stringResource(R.string.rules_delete)
    val switchLabel = stringResource(R.string.rules_switch_a11y, rule.matcher.value)
    val fullTitle = kindLabel(rule.matcher.kind) + ": " + rule.matcher.value
    val subline = actionLabel(rule.action) + " " +
        stringResource(R.string.rules_hits_suffix, hits)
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
                customActions = listOf(
                    CustomAccessibilityAction(deleteLabel) {
                        onDeleteNow()
                        true
                    },
                )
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
        Text(
            text = "#$position",
            style = StarveilType.tech,
            color = StarveilColors.ink2,
            modifier = Modifier.width(StarveilSpacing.ruleOrderColumn),
        )
        Column(modifier = Modifier.weight(1f)) {
            MiddleEllipsisText(
                text = fullTitle,
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
            SegmentedSubline(
                segments = listOf(
                    SublineSegment(
                        text = actionLabel(rule.action),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                        primary = true,
                    ),
                    SublineSegment(
                        text = stringResource(R.string.rules_hits_suffix, hits),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                    ),
                ),
                separator = " ",
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // The ⋮ action lives before the switch; the menu anchors to the row's
        // end edge (a 48dp box) so it opens right-aligned to the row.
        Box(
            modifier = Modifier.width(StarveilSpacing.touchTarget),
            contentAlignment = Alignment.Center,
        ) {
            StarveilIconAction(
                icon = StarveilIcons.More,
                contentDescription = stringResource(R.string.rules_actions),
                onClick = { menuOpen = true },
                tint = StarveilColors.ink2,
            )
        }
        StarveilSwitch(
            checked = rule.enabled,
            onCheckedChange = onToggle,
            modifier = Modifier.semantics { contentDescription = switchLabel },
        )
    }
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .width(StarveilSpacing.touchTarget),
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
                Column {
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

/** How wide the "there is more" fade is at the end of a scrolling row. */
/**
 * The last thing evaluated: traffic no rule matched.
 *
 * Rendered as a row so the list has an end, but with no switch and no actions —
 * it is a property of the preset, and pretending it is editable would be a lie.
 */
@Composable
private fun FallbackRow(position: Int, action: RuleAction) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val motionScale = effectiveMotionScale()
    val expandLabel = stringResource(R.string.rules_effective_expand)
    val collapseLabel = stringResource(R.string.rules_effective_collapse)
    val description = stringResource(
        if (action == RuleAction.DIRECT) {
            R.string.rules_fallback_direct_desc
        } else {
            R.string.rules_fallback_proxy_desc
        },
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = Motion.enter(Motion.medium, motionScale),
        label = "fallback-chevron",
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.rowHeight)
                .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics {
                    stateDescription = if (expanded) collapseLabel else expandLabel
                    if (expanded) {
                        collapse(label = collapseLabel) {
                            expanded = false
                            true
                        }
                    } else {
                        expand(label = expandLabel) {
                            expanded = true
                            true
                        }
                    }
                }
                .padding(
                    start = StarveilSpacing.cardInset,
                    end = StarveilSpacing.cardInset,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "#$position",
                style = StarveilType.tech,
                color = StarveilColors.ink2,
                modifier = Modifier.width(StarveilSpacing.ruleOrderColumn),
            )
            // Title on the left, the fallback action on the right, on one line.
            Text(
                text = stringResource(R.string.rules_fallback_title),
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // The final destination is always visible, collapsed or not.
            Text(
                text = actionLabel(action),
                style = StarveilType.rowSub,
                color = StarveilColors.ink2,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.width(StarveilSpacing.sm))
            Icon(
                imageVector = StarveilIcons.Chevron,
                contentDescription = null,
                tint = StarveilColors.ink2,
                modifier = Modifier
                    .size(StarveilSpacing.lg + StarveilSpacing.xxs)
                    .graphicsLayer { rotationZ = chevronRotation },
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(
                animationSpec = Motion.enter(Motion.medium, motionScale),
                expandFrom = Alignment.Top,
            ) + fadeIn(animationSpec = Motion.enter(Motion.medium, motionScale)),
            exit = shrinkVertically(
                animationSpec = Motion.exit(Motion.medium, motionScale),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(animationSpec = Motion.exit(Motion.medium, motionScale)),
        ) {
            Text(
                text = description,
                style = StarveilType.tech,
                color = StarveilColors.ink2,
                modifier = Modifier.padding(
                    start = StarveilSpacing.cardInset,
                    end = StarveilSpacing.cardInset,
                    bottom = StarveilSpacing.md,
                ),
            )
        }
    }
}

/**
 * Recent decisions, as one summary row.
 *
 * The overview says how traffic split — direct against proxied — and the
 * table itself lives on its own page. Five preview rows here pushed the rules
 * off the screen and answered a question the summary already answers.
 */
@Composable
private fun FlowSection(
    records: List<FlowRecord>,
    onOpen: () -> Unit,
) {
    val direct = records.count { it.outcome == FlowOutcome.DIRECT }
    val proxy = records.count { it.outcome == FlowOutcome.PROXY }
    StarveilCard {
        StarveilEntryRow(
            title = stringResource(R.string.rules_flow_title),
            subtitle = if (records.isEmpty()) {
                stringResource(R.string.rules_flow_summary_empty)
            } else {
                stringResource(R.string.rules_flow_summary, direct, proxy, records.size)
            },
            onClick = onOpen,
        )
    }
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
            Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                StarveilSkeletonBlock(alpha, Modifier.width(120.dp).height(14.dp))
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilSkeletonBlock(alpha, Modifier.fillMaxWidth().height(44.dp))
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                StarveilSkeletonBlock(alpha, Modifier.fillMaxWidth().height(44.dp))
            }
        }
        StarveilCard {
            Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                StarveilSkeletonBlock(alpha, Modifier.width(90.dp).height(14.dp))
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilSkeletonBlock(alpha, Modifier.fillMaxWidth().height(36.dp))
            }
        }
        StarveilCard {
            Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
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
                style = StarveilType.rowSub,
                color = StarveilColors.err,
                modifier = Modifier.padding(
                    start = StarveilSpacing.cardInset,
                    end = StarveilSpacing.cardInset,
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
    }
    // The built-in LAN rule, as the group's footnote: it is in force for
    // every preset above, so a row of its own read as a fourth choice. It is
    // outside the card now — a card holds controls, not paragraphs.
    Text(
        text = stringResource(R.string.rules_lan_footnote),
        style = StarveilType.tech,
        color = StarveilColors.ink2,
        modifier = Modifier.padding(top = StarveilSpacing.sm),
    )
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
                style = StarveilType.rowSub,
                color = StarveilColors.err,
                modifier = Modifier.padding(
                    start = TEXT_COLUMN_INSET,
                    end = StarveilSpacing.cardInset,
                    bottom = StarveilSpacing.md,
                ),
            )
        }
        StarveilDivider(startInset = StarveilSpacing.cardInset)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.rowHeight)
                // E-A1: the whole row is a real switch target with checked state;
                // the visual switch stays a readout.
                .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
                .toggleable(
                    value = blockAds,
                    role = Role.Switch,
                    onValueChange = onToggleAds,
                )
                .padding(
                    start = StarveilSpacing.cardInset,
                    end = StarveilSpacing.md,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.rules_block_ads_title),
                style = StarveilType.rowTitle,
                color = StarveilColors.ink,
                modifier = Modifier.weight(1f),
            )
            StarveilSwitch(checked = blockAds, onCheckedChange = null)
        }
    }
    // The explanation is the group's footnote, outside the card.
    Text(
        text = stringResource(R.string.rules_block_ads_desc),
        style = StarveilType.tech,
        color = StarveilColors.ink2,
        modifier = Modifier.padding(top = StarveilSpacing.sm),
    )
}

/**
 * 「更多」：the entries that lead elsewhere, and the count of what is in force.
 *
 * Each entry is its own card: one question, one 56dp row, one footnote.
 */
@Composable
private fun MoreCard(
    breakdown: EffectiveBreakdown,
    subscribedPacks: Set<String>,
    onOpenMarket: () -> Unit,
    onOpenPerApp: () -> Unit,
) {
    val context = LocalContext.current
    val motionScale = effectiveMotionScale()
    var expanded by rememberSaveable { mutableStateOf(false) }
    val expandLabel = stringResource(R.string.rules_effective_expand)
    val collapseLabel = stringResource(R.string.rules_effective_collapse)
    val notCounted = stringResource(R.string.rules_effective_not_counted)
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = Motion.enter(Motion.medium, motionScale),
        label = "effective-chevron",
    )
    // One card, three 56dp entry rows. The last row expands into the five
    // categories behind the count: every item is listed, and the items that
    // are not in force are shown grey rather than hidden.
    StarveilCard {
        StarveilEntryRow(
            title = stringResource(R.string.rules_market_title),
            value = subscribedPacks.size.toString(),
            onClick = onOpenMarket,
        )
        StarveilDivider(startInset = StarveilSpacing.cardInset)
        StarveilEntryRow(
            title = stringResource(R.string.rules_per_app_title),
            value = breakdown.perAppApps.size.toString(),
            onClick = onOpenPerApp,
        )
        StarveilDivider(startInset = StarveilSpacing.cardInset)
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.rowHeight)
                    .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .semantics {
                        stateDescription = if (expanded) collapseLabel else expandLabel
                        if (expanded) {
                            collapse(label = collapseLabel) {
                                expanded = false
                                true
                            }
                        } else {
                            expand(label = expandLabel) {
                                expanded = true
                                true
                            }
                        }
                    }
                    .padding(
                        start = StarveilSpacing.cardInset,
                        end = StarveilSpacing.cardInset,
                        top = StarveilSpacing.xs,
                        bottom = StarveilSpacing.xs,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.rules_effective_count_title),
                        style = StarveilType.rowTitle,
                        color = StarveilColors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
                    Text(
                        text = stringResource(
                            R.string.rules_effective_count_breakdown,
                            breakdown.systemCount,
                            breakdown.userCount,
                        ),
                        style = StarveilType.rowSub,
                        color = StarveilColors.ink2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                Icon(
                    imageVector = StarveilIcons.Chevron,
                    contentDescription = null,
                    tint = StarveilColors.ink2,
                    modifier = Modifier
                        .size(StarveilSpacing.lg + StarveilSpacing.xxs)
                        .graphicsLayer { rotationZ = chevronRotation },
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(
                    animationSpec = Motion.enter(Motion.medium, motionScale),
                    expandFrom = Alignment.Top,
                ) + fadeIn(animationSpec = Motion.enter(Motion.medium, motionScale)),
                exit = shrinkVertically(
                    animationSpec = Motion.exit(Motion.medium, motionScale),
                    shrinkTowards = Alignment.Top,
                ) + fadeOut(animationSpec = Motion.exit(Motion.medium, motionScale)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = StarveilSpacing.cardInset,
                            end = StarveilSpacing.cardInset,
                            bottom = StarveilSpacing.md,
                        ),
                    verticalArrangement = Arrangement.spacedBy(StarveilSpacing.xxs),
                ) {
                    // 1. Preset rules, one line each.
                    BreakdownHeader(stringResource(R.string.rules_effective_group_preset))
                    breakdown.presetRules.forEach { preset ->
                        BreakdownLine(
                            text = stringResource(
                                when (preset) {
                                    PresetRule.ADS -> R.string.rules_effective_ads
                                    PresetRule.LAN_DIRECT -> R.string.rules_effective_lan
                                    PresetRule.DOMESTIC_NAMES -> R.string.rules_effective_domestic_names
                                    PresetRule.DOMESTIC_ADDRESSES -> R.string.rules_effective_domestic_addresses
                                },
                            ),
                            counted = true,
                            notCountedLabel = notCounted,
                        )
                    }
                    // 2. Subscribed packs, one line each; a failed one is grey.
                    BreakdownHeader(stringResource(R.string.rules_effective_group_pack))
                    (breakdown.packsCounted.map { it to true } +
                        breakdown.packsNotCounted.map { it to false }).forEach { (id, counted) ->
                        val action = stringResource(
                            if (RulePacks.byId(id)?.action == RulePackAction.REJECT) {
                                R.string.rules_pack_action_reject
                            } else {
                                R.string.rules_pack_action_proxy
                            },
                        )
                        BreakdownLine(
                            text = stringResource(
                                R.string.rules_effective_pack,
                                packTitle(context, id),
                                action,
                            ),
                            counted = counted,
                            notCountedLabel = notCounted,
                        )
                    }
                    // 3. Site locks, one line each.
                    BreakdownHeader(stringResource(R.string.rules_effective_group_site_lock))
                    breakdown.siteLocks.forEach { lock ->
                        BreakdownLine(
                            text = stringResource(
                                R.string.rules_effective_pack,
                                lock.domains.joinToString(", "),
                                lock.nodeName,
                            ),
                            counted = true,
                            notCountedLabel = notCounted,
                        )
                    }
                    // 4. Self rules, one line each; a disabled one is grey.
                    BreakdownHeader(stringResource(R.string.rules_effective_group_self))
                    breakdown.rules.forEach { rule ->
                        BreakdownLine(
                            text = kindLabel(rule.matcher.kind) + ": " + rule.matcher.value +
                                " → " + actionLabel(rule.action),
                            counted = rule.enabled,
                            notCountedLabel = notCounted,
                        )
                    }
                    // 5. Per-app routes, one line each.
                    BreakdownHeader(stringResource(R.string.rules_effective_group_per_app))
                    breakdown.perAppApps.forEach { app ->
                        BreakdownLine(
                            text = app,
                            counted = true,
                            notCountedLabel = notCounted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BreakdownHeader(text: String) {
    Text(
        text = text,
        style = StarveilType.rowSub,
        color = StarveilColors.ink,
        modifier = Modifier.padding(top = StarveilSpacing.xs),
    )
}

@Composable
private fun BreakdownLine(text: String, counted: Boolean, notCountedLabel: String) {
    Text(
        text = if (counted) text else text + " · " + notCountedLabel,
        style = StarveilType.tech,
        color = if (counted) StarveilColors.ink2 else StarveilColors.disabled,
        modifier = Modifier.fillMaxWidth(),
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
            start = StarveilSpacing.cardInset,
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
            .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = {
                    if (animations) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onSelect()
                },
            )
            .heightIn(min = StarveilSpacing.secondaryRowHeight)
            .padding(
                start = StarveilSpacing.cardInset,
                end = StarveilSpacing.cardInset,
                top = StarveilSpacing.xs,
                bottom = StarveilSpacing.xs,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StarveilRadio(selected = selected)
        Spacer(modifier = Modifier.width(StarveilSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = StarveilType.rowTitle, color = StarveilColors.ink)
            Spacer(modifier = Modifier.height(StarveilSpacing.dataMainSubGap))
            Text(text = description, style = StarveilType.rowSub, color = StarveilColors.ink2)
        }
    }
}

/** Where a preset row's text starts: the card's padding, the mark, the gap. */
private val TEXT_COLUMN_INSET = StarveilSpacing.touchTarget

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
        else -> stringResource(
            R.string.rules_version_date,
            status.version ?: stringResource(R.string.rules_version_unknown),
        )
    }
    val dotColor = when (status.state) {
        RulesViewModel.RuleSetStatus.State.UpToDate,
        RulesViewModel.RuleSetStatus.State.Updated,
        -> StarveilColors.ok
        RulesViewModel.RuleSetStatus.State.Failed -> StarveilColors.err
        else -> StarveilColors.ink2
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StarveilSpacing.rowHeight)
            .padding(
                start = StarveilSpacing.cardInset,
                // 8dp here plus the action's own 4dp puts the label's right
                // edge on the switches' 12dp, so the card has one right edge.
                end = StarveilSpacing.sm,
                top = StarveilSpacing.xs,
                bottom = StarveilSpacing.xs,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The caption above the card already says "Rule sets"; repeating it
        // here made a group title and a row title out of the same two words.
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(dotColor, CircleShape),
        )
        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
        Text(
            text = statusText,
            style = StarveilType.rowSub,
            color = if (failed) StarveilColors.err else StarveilColors.ink2,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(
                if (checking) R.string.rules_version_checking else R.string.rules_version_check,
            ),
            style = StarveilType.rowSub,
            color = if (checking) StarveilColors.ink2 else StarveilColors.selInk,
            modifier = Modifier
                .clip(RoundedCornerShape(StarveilSpacing.xs))
                .focusRing(StarveilSpacing.focusRingRadiusSm, StarveilColors.accent)
                .clickable(enabled = !checking, role = Role.Button, onClick = onCheck)
                .padding(horizontal = StarveilSpacing.xs, vertical = StarveilSpacing.sm),
        )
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
    onEdit: (com.justnpcx.starveil.core.model.SiteLock) -> Unit,
    onRemove: (Long) -> Unit,
) {
    StarveilCard {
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
            // Same structure as a populated lock: lock badge + copy.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = StarveilSpacing.nodeCardHeight)
                    .padding(StarveilSpacing.cardInset),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LockBadge()
                Spacer(modifier = Modifier.width(StarveilSpacing.md))
                Text(
                    text = stringResource(R.string.site_lock_empty),
                    style = StarveilType.rowSub,
                    color = StarveilColors.ink2,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            ui.rows.forEachIndexed { index, row ->
                if (index > 0) StarveilDivider(startInset = StarveilSpacing.cardInset)
                SiteLockItem(
                    row = row,
                    profiles = ui.profiles,
                    onEdit = { onEdit(row.lock) },
                    onRemove = { onRemove(row.lock.id) },
                )
            }
        }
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
    profiles: List<com.justnpcx.starveil.core.model.Profile>,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val lock = row.lock
    val profile = profiles.firstOrNull {
        it.name == lock.nodeName && it.server == lock.nodeServer && it.port == lock.nodePort
    } ?: profiles.firstOrNull { it.server == lock.nodeServer && it.port == lock.nodePort }
    val countryCode = CountryFlags.code(profile?.country)
    val editLabel = stringResource(R.string.site_lock_edit)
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = StarveilSpacing.xs),
        verticalAlignment = Alignment.Top,
    ) {
        // F3: the body is the edit target, a sibling of the ⋮ button so the
        // two hit zones never overlap. One merged edit action reads the
        // domains and the node; the chips and pill inside are not separate
        // focus stops.
        Row(
            modifier = Modifier
                .weight(1f)
                .focusRing(StarveilSpacing.focusRingRadiusLg, StarveilColors.accent)
                .clickable(role = Role.Button, onClick = onEdit)
                .clearAndSetSemantics {
                    role = Role.Button
                    contentDescription = editDescription
                    onClick(label = editLabel) {
                        onEdit()
                        true
                    }
                }
                .padding(
                    start = StarveilSpacing.cardInset,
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
            modifier = Modifier.width(StarveilSpacing.touchTarget),
            contentAlignment = Alignment.Center,
        ) {
            StarveilIconAction(
                icon = StarveilIcons.More,
                contentDescription = stringResource(R.string.site_lock_actions),
                onClick = { menuOpen = true },
                tint = StarveilColors.ink2,
            )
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
        color = if (available) {
            StarveilColors.segBg
        } else {
            StarveilColors.err.copy(alpha = 0.12f)
        },
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = StarveilSpacing.sm,
                vertical = StarveilSpacing.xs,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (flag != null) {
                com.justnpcx.starveil.core.ui.components.CountryCodeBadge(flag)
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
