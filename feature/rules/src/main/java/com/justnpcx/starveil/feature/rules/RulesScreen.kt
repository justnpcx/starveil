package com.justnpcx.starveil.feature.rules

import com.justnpcx.starveil.core.ui.components.StarveilSheet

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justnpcx.starveil.core.data.ruleset.RulePackFailure
import com.justnpcx.starveil.core.data.ruleset.RulePacks
import com.justnpcx.starveil.core.model.MatcherKind
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.RuleAction
import com.justnpcx.starveil.core.model.RulePack
import com.justnpcx.starveil.core.model.RulePackAction
import com.justnpcx.starveil.core.ui.components.StarveilCard
import com.justnpcx.starveil.core.ui.components.StarveilGroupHeading
import com.justnpcx.starveil.core.ui.components.StarveilDialogCloseButton
import com.justnpcx.starveil.core.ui.components.StarveilDivider
import com.justnpcx.starveil.core.ui.components.StarveilEntryRow
import com.justnpcx.starveil.core.ui.components.StarveilInlineError
import com.justnpcx.starveil.core.ui.components.StarveilRadio
import com.justnpcx.starveil.core.ui.components.StarveilSkeletonBlock
import com.justnpcx.starveil.core.ui.components.StarveilSwitch
import com.justnpcx.starveil.core.ui.components.rememberSkeletonAlpha
import com.justnpcx.starveil.core.ui.theme.Motion
import com.justnpcx.starveil.core.ui.theme.StarveilColors
import com.justnpcx.starveil.core.ui.theme.StarveilShapes
import com.justnpcx.starveil.core.ui.theme.StarveilSpacing
import com.justnpcx.starveil.core.ui.theme.StarveilType
import com.justnpcx.starveil.core.ui.util.LocalAnimationsEnabled
import com.justnpcx.starveil.core.ui.util.effectiveMotionScale
import com.justnpcx.starveil.core.ui.util.focusRing
import kotlinx.coroutines.flow.collectLatest

/**
 * Rules — the routing table index.
 *
 * C1: mode and rule sets stay as live controls (radio / switch, no chevron);
 * below them one index card carries six equal rows whose right column is the
 * single place each number lives. Every detail (the effective breakdown, the
 * custom rules list, site locks, the fallback and the recent flow) lives on
 * its own secondary page inside the rules_tab graph, sharing this page's
 * view models.
 */
@Composable
fun RulesScreen(
    /** Opens the per-app routing screen, which lives with the other settings. */
    onOpenPerApp: () -> Unit = {},
    /** Opens the effective-rules breakdown page. */
    onOpenEffective: () -> Unit = {},
    /** Opens the custom-rules list page. */
    onOpenCustom: () -> Unit = {},
    /** Opens the site-locks list page. */
    onOpenSiteLocks: () -> Unit = {},
    /** Opens the full flow table. */
    onOpenFlow: () -> Unit = {},
    viewModel: RulesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ruleSetStatus by viewModel.ruleSetState.collectAsStateWithLifecycle()
    var showMarket by remember { mutableStateOf(false) }
    val breakdown = state.breakdown()

    if (state.loading) {
        RulesLoadingState()
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("rules-list"),
            contentPadding = PaddingValues(
                start = StarveilSpacing.pageMargin,
                top = StarveilSpacing.titleToContent,
                end = StarveilSpacing.pageMargin,
                bottom = StarveilSpacing.navContentInset,
            ),
            verticalArrangement = Arrangement.spacedBy(StarveilSpacing.none),
        ) {
            item(key = "mode") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(StarveilSpacing.groupLabelToCard),
                ) {
                    StarveilGroupHeading(
                        name = stringResource(R.string.rules_mode_group),
                        countText = "",
                        a11y = stringResource(R.string.rules_mode_group),
                        modifier = Modifier.testTag("rules-mode-label"),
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
                    // D1: the mode group's footnote sits 16dp above this label.
                    Spacer(modifier = Modifier.height(StarveilSpacing.lg))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(StarveilSpacing.groupLabelToCard),
                    ) {
                        StarveilGroupHeading(
                            name = stringResource(R.string.rules_ruleset_group),
                            countText = "",
                            a11y = stringResource(R.string.rules_ruleset_group),
                            modifier = Modifier.testTag("rules-rulesets-label"),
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
            }
            item(key = "index") {
                Column {
                    // D1: the rule-set group's footnote sits 16dp above this label.
                    Spacer(modifier = Modifier.height(StarveilSpacing.lg))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(StarveilSpacing.groupLabelToCard),
                    ) {
                        StarveilGroupHeading(
                            name = stringResource(R.string.rules_more),
                            countText = "",
                            a11y = stringResource(R.string.rules_more),
                            modifier = Modifier.testTag("rules-more-label"),
                        )
                        RuleIndexCard(
                            state = state,
                            breakdown = breakdown,
                            onOpenMarket = { showMarket = true },
                            onOpenPerApp = onOpenPerApp,
                            onOpenEffective = onOpenEffective,
                            onOpenCustom = onOpenCustom,
                            onOpenSiteLocks = onOpenSiteLocks,
                            onOpenFlow = onOpenFlow,
                        )
                    }
                }
            }
        }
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
 * C1: the six-entry index. One number per row, right-aligned in ink2; the
 * TalkBack sentence carries title + value + destination.
 */
@Composable
private fun RuleIndexCard(
    state: RulesUiState,
    breakdown: EffectiveBreakdown,
    onOpenMarket: () -> Unit,
    onOpenPerApp: () -> Unit,
    onOpenEffective: () -> Unit,
    onOpenCustom: () -> Unit,
    onOpenSiteLocks: () -> Unit,
    onOpenFlow: () -> Unit,
) {
    StarveilCard(modifier = Modifier.testTag("rules-index-card")) {
        IndexEntry(
            title = stringResource(R.string.rules_market_title),
            value = indexCount(
                state.subscribedPacks.size,
                R.string.rules_index_market_count,
                R.string.rules_index_market_count_one,
            ),
            onClick = onOpenMarket,
        )
        StarveilDivider(startInset = StarveilSpacing.cardInset)
        IndexEntry(
            title = stringResource(R.string.rules_per_app_title),
            value = indexCount(
                breakdown.perAppApps.size,
                R.string.rules_index_per_app_count,
                R.string.rules_index_per_app_count_one,
            ),
            onClick = onOpenPerApp,
        )
        StarveilDivider(startInset = StarveilSpacing.cardInset)
        IndexEntry(
            title = stringResource(R.string.rules_effective_count_title),
            value = indexCount(
                breakdown.totalCount,
                R.string.rules_index_effective_count,
                R.string.rules_index_effective_count_one,
            ),
            onClick = onOpenEffective,
        )
        StarveilDivider(startInset = StarveilSpacing.cardInset)
        IndexEntry(
            title = stringResource(R.string.rules_rules_group),
            value = indexCount(
                state.rules.size,
                R.string.rules_index_custom_count,
                R.string.rules_index_custom_count_one,
            ),
            onClick = onOpenCustom,
        )
        StarveilDivider(startInset = StarveilSpacing.cardInset)
        IndexEntry(
            title = stringResource(R.string.site_lock_title),
            value = indexCount(
                state.siteLocks.size,
                R.string.rules_index_site_lock_count,
                R.string.rules_index_site_lock_count_one,
            ),
            onClick = onOpenSiteLocks,
        )
        StarveilDivider(startInset = StarveilSpacing.cardInset)
        IndexEntry(
            title = stringResource(R.string.rules_flow_title),
            value = indexCount(
                state.recentFlow.size,
                R.string.rules_index_flow_count,
                R.string.rules_index_flow_count_one,
            ),
            onClick = onOpenFlow,
        )
    }
}

/** F3: a count with its short unit (en singular/plural, zh 个/条). */
@Composable
private fun indexCount(count: Int, many: Int, one: Int): String =
    stringResource(if (count == 1) one else many, count)

@Composable
internal fun IndexEntry(
    title: String,
    value: String,
    onClick: () -> Unit,
) {
    val description = stringResource(R.string.rules_index_a11y, title, value)
    StarveilEntryRow(
        title = title,
        value = value,
        contentDescription = description,
        onClick = onClick,
        valueTabular = true,
    )
}

/**
 * The market, as a sheet over the rules page rather than a screen of its own.
 *
 * A pack is one switch and one line of explanation; a destination with its own
 * back stack would be more navigation than content. The switch rows keep their
 * action word + switch readout and carry no chevron.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RuleMarketDialog(
    packs: List<RulePack>,
    subscribed: Set<String>,
    failure: RulePackFailure?,
    onToggle: (String, Boolean) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    StarveilSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StarveilColors.card,
        shape = StarveilShapes.sheet,
    ) {
        Column(
            modifier = Modifier
                .testTag("sheet-market")
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = StarveilSpacing.lg)
        ) {
            // D (z45④): the pack list scrolls in the middle; Close stays
            // pinned as the last row above the bottom inset+16dp.
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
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
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                        // The whole row is the switch target; the switch is a readout.
                        StarveilSwitch(
                            checked = pack.id in subscribed,
                            onCheckedChange = null,
                        )
                    }
                }
            }
            // Close sits 16dp under the last switch row.
            Spacer(modifier = Modifier.height(StarveilSpacing.lg))
            StarveilDialogCloseButton(
                label = stringResource(R.string.rules_market_close),
                onClick = onDismiss,
                modifier = Modifier
                    .padding(horizontal = StarveilSpacing.pageMargin)
                    .testTag("market-close"),
            )
        }
    }
}

/** The pack's name, or its id when a newer build subscribed to something this one does not know. */
@Composable
internal fun packTitle(context: android.content.Context, id: String): String {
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
                StarveilSkeletonBlock(alpha, Modifier.width(StarveilSpacing.homeNodeSkeletonWidth).height(StarveilSpacing.skeletonTitleHeight))
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilSkeletonBlock(alpha, Modifier.fillMaxWidth().height(StarveilSpacing.skeletonBlockHeight))
                Spacer(modifier = Modifier.height(StarveilSpacing.sm))
                StarveilSkeletonBlock(alpha, Modifier.fillMaxWidth().height(StarveilSpacing.skeletonBlockHeight))
            }
        }
        StarveilCard {
            Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                StarveilSkeletonBlock(alpha, Modifier.width(StarveilSpacing.skeletonWidthMedium).height(StarveilSpacing.skeletonTitleHeight))
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilSkeletonBlock(alpha, Modifier.fillMaxWidth().height(StarveilSpacing.pillActionHeight))
            }
        }
        StarveilCard {
            Column(modifier = Modifier.padding(StarveilSpacing.cardInset)) {
                StarveilSkeletonBlock(alpha, Modifier.width(StarveilSpacing.skeletonWidthWide).height(StarveilSpacing.skeletonTitleHeight))
                Spacer(modifier = Modifier.height(StarveilSpacing.md))
                StarveilSkeletonBlock(alpha, Modifier.fillMaxWidth().height(StarveilSpacing.nodeCardHeight))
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
    StarveilCard(modifier = Modifier.testTag("rules-mode-card")) {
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
        modifier = Modifier.testTag("rules-mode-footnote"),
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
    StarveilCard(modifier = Modifier.testTag("rules-rulesets-card")) {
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
        modifier = Modifier.testTag("rules-rulesets-footnote"),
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

/**
 * How old the rule sets are, and a way to ask for newer ones.
 *
 * The date is the upstream commit's, not the install's: what matters is when
 * the rules were published, and a commit hash answers a different question.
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
    val checkLabel = stringResource(
        if (checking) R.string.rules_version_checking else R.string.rules_version_check,
    )
    val checkModifier = Modifier
        .clip(RoundedCornerShape(StarveilSpacing.xs))
        .focusRing(StarveilSpacing.focusRingRadiusSm, StarveilColors.accent)
        .clickable(enabled = !checking, role = Role.Button, onClick = onCheck)
        .padding(horizontal = StarveilSpacing.xs, vertical = StarveilSpacing.sm)
    val stacked = LocalDensity.current.fontScale >= 1.5f
    if (stacked) {
        // E3: at large font scales the status and the action stack instead of
        // squeezing the date into a one-character column.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StarveilSpacing.rowHeight)
                .padding(
                    start = StarveilSpacing.cardInset,
                    end = StarveilSpacing.sm,
                    top = StarveilSpacing.xs,
                    bottom = StarveilSpacing.xs,
                ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(StarveilSpacing.statusDot)
                        .background(dotColor, CircleShape),
                )
                Spacer(modifier = Modifier.width(StarveilSpacing.sm))
                Text(
                    text = statusText,
                    style = StarveilType.rowSub,
                    color = if (failed) StarveilColors.err else StarveilColors.ink2,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = checkLabel,
                style = StarveilType.rowSub,
                color = if (checking) StarveilColors.ink2 else StarveilColors.selInk,
                modifier = Modifier.align(Alignment.End).then(checkModifier),
            )
        }
    } else {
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
                    .size(StarveilSpacing.statusDot)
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
                text = checkLabel,
                style = StarveilType.rowSub,
                color = if (checking) StarveilColors.ink2 else StarveilColors.selInk,
                modifier = checkModifier,
            )
        }
    }
}
