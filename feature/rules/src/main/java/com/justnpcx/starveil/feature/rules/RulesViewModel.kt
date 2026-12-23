package com.justnpcx.starveil.feature.rules

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justnpcx.starveil.core.data.preferences.PreferencesRepository
import com.justnpcx.starveil.core.data.repository.RuleRepository
import com.justnpcx.starveil.core.data.repository.SiteLockRepository
import com.justnpcx.starveil.core.data.ruleset.MainlandRuleSetStore
import com.justnpcx.starveil.core.data.ruleset.RulePackFailure
import com.justnpcx.starveil.core.data.ruleset.RulePackStore
import com.justnpcx.starveil.core.data.ruleset.RulePacks
import com.justnpcx.starveil.core.data.ruleset.RuleSetFailure
import com.justnpcx.starveil.core.kernel.FlowLog
import com.justnpcx.starveil.core.ui.snackbar.UndoBus
import com.justnpcx.starveil.core.ui.util.RestoreEvent
import com.justnpcx.starveil.core.model.FlowRecord
import com.justnpcx.starveil.core.model.MatcherKind
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.Rule
import com.justnpcx.starveil.core.model.RuleAction
import com.justnpcx.starveil.core.model.RuleMatcher
import com.justnpcx.starveil.core.model.RulePack
import com.justnpcx.starveil.core.model.SiteLock
import dagger.hilt.android.lifecycle.HiltViewModel
import com.justnpcx.starveil.core.data.ruleset.RuleSetUpdates
import com.justnpcx.starveil.core.data.ruleset.RuleSetUpdater
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RulesUiState(
    val rules: List<Rule> = emptyList(),
    val loading: Boolean = true,
    /**
     * Recent routing decisions, newest first — what the kernel actually did,
     * as opposed to [rules], which is what it was told to do. The two are shown
     * together on purpose: they only disagree when something is wrong, and that
     * is the thing this screen exists to make visible.
     */
    val recentFlow: List<FlowRecord> = emptyList(),
    /**
     * Whether domestic traffic goes direct.
     *
     * A preference, not a statement that the preset is in force: the rule set
     * files may not be on disk, and the config is built without the preset when
     * they are not. This is what the user asked for; what they get is decided
     * at connect time.
     */
    val preset: RoutePreset = RoutePreset.GLOBAL_PROXY,

    /** True until the user has made a routing choice; drives the beginner card. */
    val beginnerMode: Boolean = false,
    /** Whether advertising domains are rejected, on top of any preset. */
    val blockAds: Boolean = false,
    /**
     * A rule set that failed verification, if any.
     *
     * Shown because the preset is then quietly not in force: without this the
     * page would claim a policy the kernel was never given.
     */
    val ruleSetFailure: RuleSetFailure? = null,
    /** The curated packs this build offers, in display order. */
    val availablePacks: List<RulePack> = RulePacks.ALL,
    /** Packs the user subscribed to, by id. */
    val subscribedPacks: Set<String> = emptySet(),
    /** A subscribed pack whose file could not be verified; it is not in force. */
    val rulePackFailure: RulePackFailure? = null,
    /**
     * Apps with a per-app route.
     *
     * They are rules the kernel is told to emit, so the configured count on
     * the same page has to include them; leaving them out made the page
     * disagree with the config it described.
     */
    val perAppRoutes: Int = 0,
    /** The packages behind [perAppRoutes], in stable order, for the breakdown. */
    val perAppRouteApps: List<String> = emptyList(),
    /** Site locks: each one emits a reject rule, so each one is counted. */
    val siteLocks: List<SiteLock> = emptyList(),
    /**
     * Counts from the kernel's connection stream, keyed by (rule text,
     * outbound). Empty until the first flush, which is honest: nothing has been
     * counted yet.
     */
    val hitCounts: Map<Pair<String, String>, Long> = emptyMap(),
) {

    /** The outbound a proxying rule names under this preset. */
    val proxyTag: String get() = com.justnpcx.starveil.core.kernel.config.RuleDryRun.finalTag(preset)

    /** How often this user rule matched in the current window. */
    fun hitsFor(rule: Rule): Long =
        hitCounts[com.justnpcx.starveil.core.kernel.config.RuleHitIndex.keyFor(rule, proxyTag)] ?: 0L

    /** How often a rule set matched. */
    fun hitsForRuleSet(tag: String, outbound: String): Long =
        hitCounts[com.justnpcx.starveil.core.kernel.config.RuleHitIndex.keyForRuleSet(tag, outbound)] ?: 0L
    val isEmpty: Boolean get() = !loading && rules.isEmpty()

    /**
     * Rules the preset itself contributes, in the order they are evaluated.
     *
     * Shown rather than counted: "3 rules in force" answers how many, and the
     * next question is always which.
     */
    val presetRules: List<PresetRule>
        get() = buildList {
            if (blockAds) add(PresetRule.ADS)
            add(PresetRule.LAN_DIRECT)
            if (preset == RoutePreset.BYPASS_MAINLAND) {
                add(PresetRule.DOMESTIC_NAMES)
                add(PresetRule.DOMESTIC_ADDRESSES)
            }
        }

    /**
     * What happens to traffic no rule matched.
     *
     * It is a property of the preset, not a row the user can edit — but it is
     * the last thing evaluated, so the list has to end with it or the page
     * reads as if unmatched traffic vanished.
     */
    fun fallbackAction(): RuleAction =
        if (preset == RoutePreset.GLOBAL_DIRECT) RuleAction.DIRECT else RuleAction.PROXY

    val enabledUserRules: Int get() = rules.count { it.enabled }

    /**
     * System rules: the preset, the subscribed packs that verified, and the
     * site locks. A failed pack is still subscribed but is not in the config,
     * so it is not counted.
     */
    val systemRuleCount: Int
        get() = presetRules.size +
            (subscribedPacks.size - failedPackCount).coerceAtLeast(0) +
            siteLocks.size

    /** Self-made rules: enabled user rules plus one rule per per-app route. */
    val userRuleCount: Int get() = enabledUserRules + perAppRoutes

    /** Failed packs are not in force; the failure carries the one pack. */
    val failedPackCount: Int
        get() = if (rulePackFailure != null && rulePackFailure.id in subscribedPacks) 1 else 0

    /** What the page claims is in force, across the preset, packs and rules. */
    val effectiveRuleCount: Int
        get() = systemRuleCount + userRuleCount

    /**
     * The five categories behind [effectiveRuleCount], item by item.
     *
     * The subline and the expanded list read the same numbers: counted items
     * add up to [systemRuleCount] + [userRuleCount], and failed packs and
     * disabled self rules are listed but marked as not counted.
     */
    fun breakdown(): EffectiveBreakdown = EffectiveBreakdown(
        presetRules = presetRules,
        packsCounted = subscribedPacks.filter { it != rulePackFailure?.id }.sortedWith(PACK_ORDER),
        packsNotCounted = listOfNotNull(rulePackFailure?.id).filter { it in subscribedPacks },
        siteLocks = siteLocks,
        rules = rules,
        perAppApps = perAppRouteApps,
    )

    private companion object {
        /** Packs in the market's order; unknown ids (newer build) sort after. */
        val PACK_ORDER = compareBy<String>(
            { id -> RulePacks.ALL.indexOfFirst { it.id == id }.let { if (it < 0) Int.MAX_VALUE else it } },
            { it },
        )
    }
}

/** The expandable breakdown: five categories, counted and not counted. */
data class EffectiveBreakdown(
    val presetRules: List<PresetRule>,
    val packsCounted: List<String>,
    val packsNotCounted: List<String>,
    val siteLocks: List<SiteLock>,
    val rules: List<Rule>,
    val perAppApps: List<String>,
) {
    val enabledRules: List<Rule> get() = rules.filter { it.enabled }
    val disabledRules: List<Rule> get() = rules.filterNot { it.enabled }
    val systemCount: Int get() = presetRules.size + packsCounted.size + siteLocks.size
    val userCount: Int get() = enabledRules.size + perAppApps.size
    val totalCount: Int get() = systemCount + userCount
}

/** One rule the preset emits, for the transparency list. */
enum class PresetRule {
    ADS,

    /**
     * Private and multicast addresses → direct.
     *
     * Always in force, in every preset: it is infrastructure, not a preference.
     * Listed anyway, because "why is my NAS not going through the tunnel" is a
     * question the page should answer without a debugger.
     */
    LAN_DIRECT,

    DOMESTIC_NAMES,
    DOMESTIC_ADDRESSES,
}

/**
 * Routing rules, in the order they are evaluated, plus the kernel's recent
 * decisions. The list is stored (never held here), so the kernel and this
 * screen always agree on what is configured.
 */
@HiltViewModel
class RulesViewModel @Inject constructor(
    private val repository: RuleRepository,
    private val flowLog: FlowLog,
    private val preferences: PreferencesRepository,
    private val ruleSets: MainlandRuleSetStore,
    private val packStore: RulePackStore,
    private val ruleSetUpdates: RuleSetUpdates,
    private val ruleHits: com.justnpcx.starveil.core.data.repository.RuleHitRepository,
    private val undo: UndoBus,
    private val siteLockRepository: SiteLockRepository,
) : ViewModel() {

    /** A1: the rule an undo just restored, for focus return. */
    private val _restoredEvent = MutableStateFlow<RestoreEvent?>(null)
    val restoredEvent: StateFlow<RestoreEvent?> = _restoredEvent.asStateFlow()
    private var restoreSeq = 0


    /**
     * What the rule sets page says about freshness.
     *
     * The version is the upstream commit date, not a hash: "2026-10-16" answers
     * "how old are these rules", and a commit id does not.
     */
    data class RuleSetStatus(
        val version: String? = null,
        val state: State = State.Idle,
    ) {
        enum class State { Idle, Checking, UpToDate, Updated, Failed }
    }

    private val ruleSetStatus = MutableStateFlow(
        RuleSetStatus(version = ruleSetUpdates.installedVersion()?.date),
    )
    val ruleSetState: StateFlow<RuleSetStatus> = ruleSetStatus.asStateFlow()

    /** A manual check. The automatic one is throttled; this is not. */
    fun checkRuleSets() {
        if (ruleSetStatus.value.state == RuleSetStatus.State.Checking) return
        viewModelScope.launch {
            ruleSetStatus.value = ruleSetStatus.value.copy(state = RuleSetStatus.State.Checking)
            val result = ruleSetUpdates.runNow()
            val version = ruleSetUpdates.installedVersion()?.date
            ruleSetStatus.value = when (result) {
                is RuleSetUpdater.Result.UpToDate ->
                    RuleSetStatus(version, RuleSetStatus.State.UpToDate)
                is RuleSetUpdater.Result.Updated ->
                    RuleSetStatus(version, RuleSetStatus.State.Updated)
                is RuleSetUpdater.Result.Failed ->
                    RuleSetStatus(version, RuleSetStatus.State.Failed)
            }
        }
    }

    /** The market's two signals, paired so the outer combine stays at five. */
    private val packs = combine(
        preferences.subscribedRulePacks,
        packStore.failure,
        preferences.beginnerMode,
    ) { subscribed, failure, beginner -> Triple(subscribed, failure, beginner) }

    val uiState: StateFlow<RulesUiState> =
        combine(
            repository.observeAllOrdered(),
            flowLog.records,
            preferences.routePreset,
            preferences.blockAds,
            ruleSets.failure,
        ) { rules, flow, preset, ads, failure ->
            RulesUiState(
                rules = rules,
                loading = false,
                recentFlow = flow,
                preset = preset,
                blockAds = ads,
                ruleSetFailure = failure,
            )
        }.combine(packs) { state, (subscribed, packFailure, beginner) ->
            state.copy(
                subscribedPacks = subscribed,
                rulePackFailure = packFailure,
                beginnerMode = beginner,
            )
        }.combine(preferences.perAppRoutes) { state, routes ->
            state.copy(
                perAppRoutes = routes.size,
                perAppRouteApps = routes.keys.sorted(),
            )
        }.combine(siteLockRepository.observeAll()) { state, locks ->
            state.copy(siteLocks = locks)
        }.combine(ruleHits.observeAll()) { state, hits ->
            // Keyed here rather than in the screen: the screen shows one
            // number per row and must not be the place where a rule is joined
            // to its count by hand.
            state.copy(hitCounts = com.justnpcx.starveil.core.kernel.config.RuleHitIndex.byKey(hits))
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = RulesUiState(),
        )

    fun setPreset(preset: RoutePreset) {
        viewModelScope.launch {
            // Stamped as manual: a scene must not undo this within the grace
            // window. Written before the preset so a scene evaluating at the
            // same instant sees the stamp.
            preferences.recordManualPresetChange(System.currentTimeMillis())
            preferences.setRoutePreset(preset)
        }
    }

    /** Keeps the beginner defaults and stops calling them defaults. */
    fun exitBeginnerMode() {
        viewModelScope.launch { preferences.exitBeginnerMode() }
    }

    fun setBlockAds(enabled: Boolean) {
        viewModelScope.launch { preferences.setBlockAds(enabled) }
    }

    /**
     * Subscribe to or leave a pack.
     *
     * The preference is the whole change: the dashboard watches it and rebuilds
     * the running config, so a subscription takes effect the same way a preset
     * change does — no separate "apply" step, and no path where the page says a
     * pack is on while the tunnel was never told.
     */
    fun setPackSubscribed(id: String, subscribed: Boolean) {
        viewModelScope.launch { preferences.setRulePackSubscribed(id, subscribed) }
    }

    /**
     * S1: retry a failed pack verification. The store clears its failure as
     * soon as a new attempt starts, so the inline bar goes away while it runs.
     */
    fun retryPackFailure() {
        val subscribed = uiState.value.subscribedPacks
        viewModelScope.launch { packStore.ensure(subscribed) }
    }

    /**
     * The row to flash after a create.
     *
     * A rule added from the panel is appended to a list that may be long, so
     * "saved" is not self-evident: the list has to point at the row it just
     * gained.
     */
    private val _highlight = MutableStateFlow<Long?>(null)
    val highlight: StateFlow<Long?> = _highlight

    fun clearHighlight() {
        _highlight.value = null
    }

    /** Appends: the first matching rule wins, so a new one belongs last. */
    fun add(kind: MatcherKind, value: String, action: RuleAction) {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val nextOrder = (uiState.value.rules.maxOfOrNull { it.order } ?: -1) + 1
            val id = repository.upsert(
                Rule(matcher = RuleMatcher(kind, trimmed), action = action, order = nextOrder),
            )
            _highlight.value = id
        }
    }

    fun update(rule: Rule, kind: MatcherKind, value: String, action: RuleAction) {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.upsert(rule.copy(matcher = RuleMatcher(kind, trimmed), action = action))
        }
    }

    fun setEnabled(rule: Rule, enabled: Boolean) {
        viewModelScope.launch { repository.upsert(rule.copy(enabled = enabled)) }
    }

    fun delete(rule: Rule) {
        viewModelScope.launch { repository.deleteById(rule.id) }
    }

    /**
     * G1: hard delete + snapshot, with the Snackbar offering the way back.
     *
     * The rule's id and order are the whole entity; restoring the snapshot with
     * `upsert` puts it back at the same position. If the rule was edited while
     * the undo window was open, the snapshot wins and the bar says so.
     */
    fun deleteWithUndo(rule: Rule) {
        viewModelScope.launch {
            val snapshot = repository.getById(rule.id) ?: rule
            repository.deleteById(rule.id)
            undo.show(R.string.rules_deleted, listOf(snapshot.matcher.value)) {
                viewModelScope.launch {
                    val current = repository.getById(snapshot.id)
                    val changed = current != null && current != snapshot
                    repository.upsert(snapshot)
                    if (changed) undo.showInfo(com.justnpcx.starveil.core.ui.R.string.core_undo_restored)
                    _restoredEvent.value = RestoreEvent(snapshot.id, ++restoreSeq)
                }
            }
        }
    }

    /**
     * Swap [rule] with its neighbour and renumber the whole list. Renumbering
     * (rather than swapping the two stored values) is what makes this correct
     * for rules that were added before an order existed and therefore share a
     * value — swapping equal values would be a no-op.
     */
    fun move(rule: Rule, up: Boolean) {
        val index = uiState.value.rules.indexOfFirst { it.id == rule.id }
        if (index < 0) return
        moveTo(rule, if (up) index - 1 else index + 1)
    }

    /**
     * Put [rule] at the top or the bottom in one action.
     *
     * Twenty rules and a rule at the bottom is nineteen taps with the arrows;
     * the arrows stay because they are what an eye looks for, and these two are
     * what a long list actually needs. Same renumber as [move]: the stored
     * order values are rewritten from the new positions, so rules that shared
     * an order cannot end up in an ambiguous state.
     */
    fun moveToTop(rule: Rule) = moveTo(rule, 0)

    fun moveToBottom(rule: Rule) = moveTo(rule, uiState.value.rules.lastIndex)

    private fun moveTo(rule: Rule, target: Int) {
        viewModelScope.launch {
            val ordered = uiState.value.rules.toMutableList()
            val index = ordered.indexOfFirst { it.id == rule.id }
            if (index < 0 || target !in ordered.indices || index == target) return@launch

            val moved = ordered.removeAt(index)
            ordered.add(target, moved)

            ordered.forEachIndexed { position, item ->
                if (item.order != position) repository.upsert(item.copy(order = position))
            }
        }
    }
}
