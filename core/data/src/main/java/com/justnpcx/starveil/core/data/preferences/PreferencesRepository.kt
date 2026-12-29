package com.justnpcx.starveil.core.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.justnpcx.starveil.core.model.AppRoute
import com.justnpcx.starveil.core.model.KillSwitchMode
import com.justnpcx.starveil.core.model.NodeSelectionMode
import com.justnpcx.starveil.core.model.ThemeColor
import com.justnpcx.starveil.core.model.resolveCustomThemeColor
import com.justnpcx.starveil.core.model.resolveThemeColor
import com.justnpcx.starveil.core.model.resolveThemeSelection
import com.justnpcx.starveil.core.model.ThemeMode
import com.justnpcx.starveil.core.model.RoutePreset
import com.justnpcx.starveil.core.model.Scene
import com.justnpcx.starveil.core.model.SceneTarget
import com.justnpcx.starveil.core.model.LeakCheckRecord
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject

/** How many days of usage readings are kept: the forecast reads a week, the table keeps two months. */
const val USAGE_HISTORY_DAYS = 60

/**
 * The one thing the tunnel points at.
 *
 * A node and a group are alternatives, so they are modelled as one value
 * rather than two flags that could disagree. Reading them as a single flow
 * also matters for correctness: two separate flows over the same DataStore can
 * emit in either order, which would show up as a momentary "nothing is
 * selected" and make the dashboard tear down a healthy tunnel.
 */
sealed interface ConnectionTarget {
    data object None : ConnectionTarget

    data class Node(val id: Long) : ConnectionTarget

    data class Group(val id: Long) : ConnectionTarget
}

/**
 * The last successful exit measurement.
 *
 * Kept across launches so the exit card can show what the last session saw
 * while the tunnel is down. It is a session fact, not a live reading: the card
 * greys it out when it is not current, and never lets it stand in for a probe
 * that has not answered yet.
 */
data class ExitSnapshot(
    val address: String,
    val rttMs: Long,
    /**
     * When the session that produced this measurement started.
     *
     * Kept with the value so the disconnected card's three rows describe one
     * session. A later session that never reached an exit must not lend its
     * clock to an older address.
     */
    val sessionStartedAt: Long = 0L,
)

/**
 * One node the app has actually connected to.
 *
 * [nodeKey] is the business key, not the row id: a subscription refresh
 * replaces a group's rows and their ids, and the history has to survive that.
 * An entry whose key no longer resolves is dropped by the reader.
 */
data class RecentNodeUse(val nodeKey: String, val atEpochMs: Long)

private val Context.starveilDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "starveil_preferences",
)

/**
 * The old onboarding flag. The preference is gone from the API; this name is
 * kept only so an install that still has the value can delete it once.
 */
private val LEGACY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")

/**
 * Typed user preferences, backed by DataStore. Feature modules depend on
 * this interface, never on DataStore directly.
 *
 * Keys are the single source of truth for preference names — no string
 * literals scattered across the app.
 */
interface PreferencesRepository {
    val autoReconnect: Flow<Boolean>

    /** Whether the one-screen welcome has been dismissed. */
    val welcomeSeen: Flow<Boolean>
        get() = kotlinx.coroutines.flow.flowOf(true)

    suspend fun markWelcomeSeen() = Unit

    /**
     * When the tunnel drops, switch to the next-best node rather than retrying
     * the one that just failed.
     *
     * Only consulted when [autoReconnect] is on and the target is a single
     * node — a group already has urltest picking within it, and switching away
     * from the group would throw that away.
     */
    val autoSwitchOnDrop: Flow<Boolean>
    val killSwitchMode: Flow<KillSwitchMode>

    /**
     * Route domestic traffic direct and everything else through the tunnel.
     *
     * Only a preference. Whether it can actually be applied depends on the two
     * rule set files being on disk, which is [MainlandRuleSetStore]'s business —
     * a toggle that is on while the files are missing simply builds a config
     * without the preset, rather than failing to connect.
     */
    val bypassMainland: Flow<Boolean>

    /**
     * The routing policy in force.
     *
     * Read from its own key, falling back to the old boolean so an install
     * that had the preset on keeps it on: the setting changed shape, not
     * meaning.
     */
    val routePreset: Flow<RoutePreset>

    /**
     * True until the user has made any routing choice of their own.
     *
     * Derived, not stored: the moment a preset is written the beginner setup
     * stops applying. That keeps "novice mode" from becoming a second source of
     * truth that can disagree with the routing actually in force.
     */
    val beginnerMode: Flow<Boolean>
        /** A fake that never chose is not in beginner mode. */
        get() = kotlinx.coroutines.flow.flowOf(false)

    /** Keeps the beginner defaults and stops calling them defaults. */
    suspend fun exitBeginnerMode() = Unit

    /** Whether advertising domains are rejected, whatever the preset is. */
    val blockAds: Flow<Boolean>

    /**
     * Rule packs the user subscribed to, by [com.justnpcx.starveil.core.data.ruleset.RulePack.id].
     *
     * Ids rather than a list of definitions: the pack's URL and hash live in
     * the app, so a stored subscription cannot point the downloader somewhere
     * else. An id this build no longer knows is simply ignored.
     */
    val subscribedRulePacks: Flow<Set<String>>

    /**
     * The quota each subscription last reported, keyed by group id.
     *
     * Stored rather than fetched on demand: the header only arrives with a
     * refresh, and the screen must not trigger network traffic to draw a line.
     * Empty is the normal case — most providers send no `subscription-userinfo`.
     */
    val subscriptionUsage: Flow<Map<Long, com.justnpcx.starveil.core.model.SubscriptionUserInfo>>
        /** No quota known is the honest default for a fake that never fetches. */
        get() = kotlinx.coroutines.flow.flowOf(emptyMap())

    /** Records (or clears, with null) one subscription's quota. */
    suspend fun setSubscriptionUsage(
        groupId: Long,
        info: com.justnpcx.starveil.core.model.SubscriptionUserInfo?,
    ) = Unit

    /**
     * Epoch ms of each group's last successful refresh, keyed by group id.
     * Absent means the group has never refreshed on this install.
     */
    val subscriptionRefreshedAt: Flow<Map<Long, Long>>
        get() = kotlinx.coroutines.flow.flowOf(emptyMap())

    suspend fun recordSubscriptionRefreshed(groupId: Long, atEpochMs: Long) = Unit

    /**
     * The last clipboard payload the import panel offered, by SHA-256.
     *
     * Stored rather than kept in memory so the same clipboard does not raise
     * the card again after a process restart — "once" means once.
     */
    suspend fun clipboardOfferHash(): String? = null

    suspend fun setClipboardOfferHash(hash: String) = Unit

    /**
     * The daily usage readings for one subscription, oldest first.
     *
     * The default is empty so a fake that never fetches does not have to
     * model a history it would never produce.
     */
    suspend fun usageHistory(
        groupId: Long,
        days: Int = USAGE_HISTORY_DAYS,
    ): List<com.justnpcx.starveil.core.data.entity.UsageSnapshotEntity> = emptyList()

    /**
     * Whether the local Clash-compatible API is served.
     *
     * Off by default: it is a developer tool, and a listening socket is not
     * something to turn on for someone who did not ask for it.
     */
    val localApiEnabled: Flow<Boolean>

    /**
     * Whether a subscription fetch may leave through the tunnel.
     *
     * Off by default, because the common case is a subscription the device can
     * reach on its own and a fetch through the node is slower and depends on a
     * connection that may not be up. On is for the URLs that only resolve
     * abroad: the app's own sockets are outside its own tun, so the only way
     * out is the loopback proxy the kernel listens on.
     */
    val subscriptionViaProxy: Flow<Boolean>

    /**
     * Whether DNS timings are sampled (developer options).
     *
     * On by default: the ring is 4 KB and the point of the metric is to be
     * there when someone asks. The switch exists so it can be turned off, not
     * so it has to be turned on.
     */
    val dnsMetricsEnabled: Flow<Boolean>

    /**
     * Scenes, in the order the user arranged them.
     *
     * The order is the priority: the first scene whose trigger matches is the
     * one that applies.
     */
    val scenes: Flow<List<Scene>>

    /**
     * When the user last chose a preset by hand, 0 when never.
     *
     * Scenes stay out of the way for [com.justnpcx.starveil.core.model.SceneTiming.MANUAL_GRACE_MS]
     * after this, so an override is not argued with.
     */
    val manualPresetAt: Flow<Long>

    /**
     * Currently selected node; 0 = none chosen yet.
     *
     * A node and a group are alternative connection targets, so at most one is
     * ever set — the setters below clear the other. That invariant lives here
     * rather than in the UI so no caller can leave both set.
     */
    val selectedProfileId: Flow<Long>

    /** Currently selected group to connect through; 0 = none. */
    val selectedGroupId: Flow<Long>

    /**
     * The connection target, read atomically. Prefer this over watching the two
     * ids above when deciding what to connect to.
     */
    val connectionTarget: Flow<ConnectionTarget>

    /**
     * Where each listed app's traffic goes.
     *
     * Absence from the map means "follow the tunnel's default target", so this
     * is an exception list rather than a switch. Applied as `package_name`
     * route rules at connect time, so a change takes effect on the next
     * connection — the config is built then, not continuously.
     */
    val perAppRoutes: Flow<Map<String, AppRoute>>

    /** Last leak self-check (minimal M2 version). */
    val lastLeakCheck: Flow<LeakCheckRecord>

    /** The last successful exit measurement, or null when none is stored. */
    val lastExit: Flow<ExitSnapshot?> get() = kotlinx.coroutines.flow.flowOf(null)

    /** Keep a successful exit measurement for the disconnected card. */
    suspend fun recordLastExit(address: String, rttMs: Long, sessionStartedAt: Long = 0L) = Unit

    /** When the current or last tunnel session started; 0 when never. */
    val lastSessionStartedAt: Flow<Long> get() = kotlinx.coroutines.flow.flowOf(0L)

    /** Record the start of a tunnel session, so the card can show it later. */
    suspend fun recordSessionStart(atEpochMs: Long) = Unit

    /** Nodes the app has connected to, newest first. */
    val recentNodeUses: Flow<List<RecentNodeUse>> get() =
        kotlinx.coroutines.flow.flowOf(emptyList())

    /** Record that a node was actually used, moving it to the front. */
    suspend fun recordNodeUse(nodeKey: String, atEpochMs: Long) = Unit

    /**
     * True once a tunnel has actually come up on this install.
     *
     * The dashboard's "tap the ring" hint is for someone who has never
     * connected; after the first success the ring is not a thing that needs
     * explaining, and a hint that stays is a permanent strip of chrome.
     *
     * The default is true so a fake used by a screen test does not have to
     * teach the hint's absence.
     */
    val hasConnectedOnce: Flow<Boolean>
        get() = kotlinx.coroutines.flow.flowOf(true)

    /** Records the first successful connect. Idempotent. */
    suspend fun markConnectedOnce() = Unit

    /**
     * True once the node list's long-press hint has been shown and dismissed.
     *
     * The hint is a one-time line, not a permanent strip: long-press is a
     * gesture nobody discovers by accident, but after it has been pointed out
     * once, a permanent caption would be chrome.
     */
    val nodeHintSeen: Flow<Boolean>
        get() = kotlinx.coroutines.flow.flowOf(true)

    suspend fun markNodeHintSeen() = Unit

    /** True once the "Auto = picks the lowest-latency node" hint has been shown. */
    val autoHintSeen: Flow<Boolean>
        get() = kotlinx.coroutines.flow.flowOf(true)

    suspend fun markAutoHintSeen() = Unit

    /** Epoch ms of the last successful subscription refresh; 0 = never. */
    val subscriptionLastSuccessAt: Flow<Long>

    /** Epoch ms of the last failed subscription refresh; 0 = never. */
    val subscriptionLastFailureAt: Flow<Long>

    /** Redacted reason for the last failure; null when the last run succeeded. */
    val subscriptionLastError: Flow<String?>

    suspend fun setAutoReconnect(enabled: Boolean)

    suspend fun setAutoSwitchOnDrop(enabled: Boolean)

    /**
     * End open connections when the target node or group changes.
     *
     * Off by default: a switch already rebuilds the tunnel, and existing
     * sockets survive it because sing-box keeps the old outbound alive. Turning
     * this on trades that continuity for a clean slate — useful when a long
     * download is stuck on a node the user just moved away from.
     */
    val interruptOnNodeSwitch: Flow<Boolean> get() = kotlinx.coroutines.flow.flowOf(false)
    suspend fun setInterruptOnNodeSwitch(enabled: Boolean) = Unit

    /**
     * Light, dark, or follow the system.
     *
     * A default implementation keeps every test fake source-compatible; the
     * DataStore repository is the one that actually stores it.
     */
    val themeMode: Flow<ThemeMode>
        get() = kotlinx.coroutines.flow.flowOf(ThemeMode.SYSTEM)

    suspend fun setThemeMode(mode: ThemeMode) = Unit

    /**
     * OLED: a true-black page in the dark table.
     *
     * Stored beside the mode rather than as a fourth mode: "Night, pure black"
     * is Night with one property changed, and making it a mode would make the
     * segmented control mean two different things.
     */
    val pureBlack: Flow<Boolean> get() = kotlinx.coroutines.flow.flowOf(false)

    suspend fun setPureBlack(enabled: Boolean) = Unit

    /** The app-wide accent colour. Persisted; mist purple until changed. */
    val themeColor: Flow<ThemeColor> get() = kotlinx.coroutines.flow.flowOf(ThemeColor.DEFAULT)

    suspend fun setThemeColor(color: ThemeColor) = Unit

    /**
     * The theme selection: a preset name or [THEME_SELECTION_CUSTOM].
     *
     * Kept apart from [themeColor] so selecting a preset never clears the
     * custom colour: the custom value stays stored and re-selectable.
     */
    val themeSelection: Flow<String>
        get() = kotlinx.coroutines.flow.flowOf(ThemeColor.DEFAULT.name)

    suspend fun setThemeSelection(selection: String) = Unit

    /** The corrected custom theme colour as `#RRGGBB`, or null when none was saved. */
    val customThemeColor: Flow<String?> get() = kotlinx.coroutines.flow.flowOf(null)

    suspend fun setCustomThemeColor(hex: String) = Unit

    /** Whether the picker may move the selected node. Persisted. */
    val nodeSelectionMode: Flow<NodeSelectionMode>
        get() = kotlinx.coroutines.flow.flowOf(NodeSelectionMode.AUTO)

    suspend fun setNodeSelectionMode(mode: NodeSelectionMode) = Unit
    suspend fun setBypassMainland(enabled: Boolean)

    suspend fun setRoutePreset(preset: RoutePreset)

    suspend fun setBlockAds(enabled: Boolean)

    /**
     * Subscribe to or leave one pack.
     *
     * One id at a time rather than a whole set: the toggle is the only caller,
     * and two quick taps must not race into a lost update.
     */
    suspend fun setRulePackSubscribed(id: String, subscribed: Boolean)

    suspend fun setLocalApiEnabled(enabled: Boolean)

    /** See [subscriptionViaProxy]. */
    suspend fun setSubscriptionViaProxy(enabled: Boolean)

    /**
     * When the rule sets were last checked upstream, epoch millis; 0 for never.
     *
     * A timestamp rather than a flag: the check is throttled by how long ago it
     * ran, and the rules page shows the date the sets were published.
     */
    val ruleSetsCheckedAt: Flow<Long>

    suspend fun setRuleSetsCheckedAt(atEpochMs: Long)

    suspend fun setDnsMetricsEnabled(enabled: Boolean)

    suspend fun setScenes(scenes: List<Scene>)

    suspend fun recordManualPresetChange(atEpochMs: Long)

    suspend fun setPerAppRoutes(routes: Map<String, AppRoute>)
    suspend fun setKillSwitchMode(mode: KillSwitchMode)
    suspend fun recordLeakCheck(record: LeakCheckRecord)
    suspend fun setSelectedProfileId(id: Long)

    /** Selecting a group clears the node selection, and vice versa. */
    suspend fun setSelectedGroupId(id: Long)

    /**
     * After a subscription refresh replaced [groupId]'s rows, point a stored
     * node target at the new row with the same identity, or fall back to the
     * whole group when that identity is gone.
     *
     * [remapped] maps old id → new id; [vanished] maps old id → identity key.
     * The same identity mapping also rewrites every scene's
     * [SceneTarget.Node] (a vanished identity clears the scene target to null
     * so it keeps the current selection instead of pointing at nothing).
     * Returns one diagnostic line per changed reference; empty when nothing
     * changed. The default is a no-op so small fakes need not model it.
     */
    suspend fun remapConnectionTarget(
        groupId: Long,
        remapped: Map<Long, Long>,
        vanished: Map<Long, String>,
    ): List<String> = emptyList()

    /** Record a successful subscription refresh. */
    /**
     * When the background health sweep last ran, 0 when it never has.
     *
     * Kept so the app can ask for a catch-up sweep on launch without turning
     * every launch into one: the sweep is cheap, but not free, and the point of
     * the interval is that the data does not need to be fresher than that.
     */
    val lastHealthProbeAt: Flow<Long>

    suspend fun recordHealthProbe(atEpochMs: Long)

    suspend fun recordSubscriptionSuccess(atEpochMs: Long)

    /**
     * Record a failed refresh. [reason] must already be redacted — it is
     * surfaced in the UI and must never contain a URL, token or credentials.
     */
    suspend fun recordSubscriptionFailure(atEpochMs: Long, reason: String)
}

/** What a group refresh does to the stored connection target. */
internal data class TargetRemapOutcome(
    val newNodeId: Long? = null,
    val fallbackToGroupId: Long? = null,
    val logLine: String? = null,
)

/**
 * The remap decision, kept pure so the three refresh entry points can be
 * tested without a DataStore.
 *
 * A group target names the group (its id survives) and is never touched. A
 * node target only changes when it belonged to the replaced group: a surviving
 * identity moves to the new row id; a vanished identity falls back to the
 * whole group, which the config builder resolves to the group's first node.
 */
internal fun decideTargetRemap(
    selectedNodeId: Long,
    selectedGroupId: Long,
    groupId: Long,
    remapped: Map<Long, Long>,
    vanished: Map<Long, String>,
): TargetRemapOutcome? {
    if (selectedGroupId != 0L || selectedNodeId == 0L) return null
    val newId = remapped[selectedNodeId]
    if (newId != null) {
        return TargetRemapOutcome(
            newNodeId = newId,
            logLine = "target remapped: group=$groupId oldId=$selectedNodeId newId=$newId",
        )
    }
    val oldKey = vanished[selectedNodeId] ?: return null
    return TargetRemapOutcome(
        fallbackToGroupId = groupId,
        logLine = "target fallback: group=$groupId oldId=$selectedNodeId oldKey=$oldKey fallback=group:$groupId",
    )
}

/**
 * Rewrites scene node targets across a group refresh, kept pure for tests.
 *
 * A surviving identity points at the new row id; a vanished identity clears
 * the target to null (the scene keeps whatever is selected, rather than
 * silently pointing at a missing node). Returns the new list and one log line
 * per changed scene.
 */
internal fun remapScenes(
    scenes: List<Scene>,
    groupId: Long,
    remapped: Map<Long, Long>,
    vanished: Map<Long, String>,
): Pair<List<Scene>, List<String>> {
    if (scenes.isEmpty()) return scenes to emptyList()
    val logs = mutableListOf<String>()
    var changed = false
    val updated = scenes.map { scene ->
        val target = scene.target
        if (target !is SceneTarget.Node) return@map scene
        val newId = remapped[target.profileId]
        if (newId != null) {
            changed = true
            logs += "scene remapped: group=$groupId scene=${scene.id} oldId=${target.profileId} newId=$newId"
            scene.copy(target = SceneTarget.Node(newId))
        } else {
            val oldKey = vanished[target.profileId]
            if (oldKey != null) {
                changed = true
                logs += "scene target cleared: group=$groupId scene=${scene.id} oldId=${target.profileId} oldKey=$oldKey fallback=null"
                scene.copy(target = null)
            } else {
                scene
            }
        }
    }
    return (if (changed) updated else scenes) to logs
}

/**
 * Rewrites per-app node routes across a group refresh, kept pure for tests.
 *
 * A surviving identity moves to the new row id; a vanished identity drops the
 * entry, which means "follow the tunnel's default target" — the same fallback
 * as a scene with a cleared target, and safer than Direct (which would take
 * the app out of the tunnel). Returns the new map and one log line per change.
 */
internal fun remapPerAppRoutes(
    routes: Map<String, AppRoute>,
    groupId: Long,
    remapped: Map<Long, Long>,
    vanished: Map<Long, String>,
): Pair<Map<String, AppRoute>, List<String>> {
    if (routes.isEmpty()) return routes to emptyList()
    val logs = mutableListOf<String>()
    var changed = false
    val updated = LinkedHashMap<String, AppRoute>(routes.size)
    for ((packageName, route) in routes) {
        if (route !is AppRoute.Node) {
            updated[packageName] = route
            continue
        }
        val newId = remapped[route.profileId]
        if (newId != null) {
            changed = true
            logs += "per-app remapped: group=$groupId package=$packageName oldId=${route.profileId} newId=$newId"
            updated[packageName] = AppRoute.Node(newId)
        } else {
            val oldKey = vanished[route.profileId]
            if (oldKey != null) {
                changed = true
                logs += "per-app cleared: group=$groupId package=$packageName oldId=${route.profileId} oldKey=$oldKey fallback=default"
            } else {
                updated[packageName] = route
            }
        }
    }
    return (if (changed) updated else routes) to logs
}

class DataStorePreferencesRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val usageSnapshots: com.justnpcx.starveil.core.data.dao.UsageSnapshotDao,
) : PreferencesRepository {

    private val dataStore = context.starveilDataStore

    init {
        // One-time purge of the orphaned value left by builds that had the
        // onboarding screen. It is read once per process and written only when
        // the key is actually present, so a clean install pays one read.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                if (dataStore.data.first().contains(LEGACY_ONBOARDING_DONE)) {
                    dataStore.edit { it.remove(LEGACY_ONBOARDING_DONE) }
                }
            }
        }
    }

    private object Keys {
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val AUTO_SWITCH_ON_DROP = booleanPreferencesKey("auto_switch_on_drop")
        val INTERRUPT_ON_NODE_SWITCH = booleanPreferencesKey("interrupt_on_node_switch")
        val BYPASS_MAINLAND = booleanPreferencesKey("bypass_mainland")
        val ROUTE_PRESET = stringPreferencesKey("route_preset")
        val BLOCK_ADS = booleanPreferencesKey("block_ads")
        val RULE_PACKS = stringPreferencesKey("subscribed_rule_packs")
        val LOCAL_API = booleanPreferencesKey("local_api_enabled")

        /** Subscription fetches leave through the loopback proxy. */
        val SUBSCRIPTION_VIA_PROXY = booleanPreferencesKey("subscription_via_proxy")

        /** Epoch millis of the last upstream rule-set check; 0 when never. */
        val RULE_SETS_CHECKED_AT = longPreferencesKey("rule_sets_checked_at")

        val DNS_METRICS = booleanPreferencesKey("dns_metrics_enabled")
        val PER_APP_DIRECT = stringPreferencesKey("per_app_routes")
        val KILL_SWITCH_MODE = stringPreferencesKey("kill_switch_mode")
        val LEAK_CHECK_AT = longPreferencesKey("leak_check_at")
        val LEAK_CHECK_LEAKING = booleanPreferencesKey("leak_check_leaking")
        val SELECTED_PROFILE_ID = longPreferencesKey("selected_profile_id")
        val SELECTED_GROUP_ID = longPreferencesKey("selected_group_id")
        val SUB_LAST_SUCCESS = longPreferencesKey("subscription_last_success_at")
        val SUB_LAST_FAILURE = longPreferencesKey("subscription_last_failure_at")
        val SUB_LAST_ERROR = stringPreferencesKey("subscription_last_error")
        val SUB_USAGE = stringPreferencesKey("subscription_usage")
        val SUB_REFRESHED_AT = stringPreferencesKey("subscription_refreshed_at")
        val HEALTH_PROBE_AT = longPreferencesKey("health_probe_at")
        val SCENES = stringPreferencesKey("scenes")
        val MANUAL_PRESET_AT = longPreferencesKey("manual_preset_at")
        val HAS_CONNECTED_ONCE = booleanPreferencesKey("has_connected_once")
        val NODE_HINT_SEEN = booleanPreferencesKey("node_hint_seen")
        val AUTO_HINT_SEEN = booleanPreferencesKey("auto_hint_seen")
        val LAST_EXIT_ADDRESS = stringPreferencesKey("last_exit_address")
        val LAST_EXIT_RTT_MS = longPreferencesKey("last_exit_rtt_ms")
        val LAST_EXIT_SESSION_AT = longPreferencesKey("last_exit_session_at")
        val LAST_SESSION_STARTED_AT = longPreferencesKey("last_session_started_at")
        val RECENT_NODE_USES = stringSetPreferencesKey("recent_node_uses")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PURE_BLACK = booleanPreferencesKey("pure_black")
        val THEME_COLOR = stringPreferencesKey("theme_color")
        val THEME_SELECTION = stringPreferencesKey("theme_selection")
        val CUSTOM_THEME_COLOR = stringPreferencesKey("custom_theme_color")
        val NODE_SELECTION_MODE = stringPreferencesKey("node_selection_mode")
        val CLIPBOARD_OFFER_HASH = stringPreferencesKey("clipboard_offer_hash")
        val WELCOME_SEEN = booleanPreferencesKey("welcome_seen")
    }

    override val welcomeSeen: Flow<Boolean> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.WELCOME_SEEN] ?: false }

    override suspend fun markWelcomeSeen() {
        dataStore.edit { it[Keys.WELCOME_SEEN] = true }
    }

    override val autoReconnect: Flow<Boolean> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.AUTO_RECONNECT] ?: true }

    // On by default: retrying the node that just died is the least useful
    // thing to do with a drop, and the user can still turn it off.
    override val autoSwitchOnDrop: Flow<Boolean> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.AUTO_SWITCH_ON_DROP] ?: true }

    override val interruptOnNodeSwitch: Flow<Boolean> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.INTERRUPT_ON_NODE_SWITCH] ?: false }

    override val themeMode: Flow<ThemeMode> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> ThemeMode.fromStorage(prefs[Keys.THEME_MODE]) }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    override val pureBlack: Flow<Boolean> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.PURE_BLACK] ?: false }

    override suspend fun setPureBlack(enabled: Boolean) {
        dataStore.edit { it[Keys.PURE_BLACK] = enabled }
    }

    override val themeColor: Flow<ThemeColor> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs ->
            resolveThemeColor(
                selection = prefs[Keys.THEME_SELECTION],
                legacyColor = prefs[Keys.THEME_COLOR],
                customRaw = prefs[Keys.CUSTOM_THEME_COLOR],
            )
        }

    override suspend fun setThemeColor(color: ThemeColor) {
        dataStore.edit {
            it[Keys.THEME_COLOR] = color.name
            it[Keys.THEME_SELECTION] = color.name
        }
    }

    // Old builds stored only THEME_COLOR (the preset name). A missing
    // selection therefore migrates to that preset; a custom colour starts
    // empty until one is saved.
    override val themeSelection: Flow<String> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs ->
            resolveThemeSelection(
                selection = prefs[Keys.THEME_SELECTION],
                legacyColor = prefs[Keys.THEME_COLOR],
                customRaw = prefs[Keys.CUSTOM_THEME_COLOR],
            )
        }

    override suspend fun setThemeSelection(selection: String) {
        dataStore.edit {
            it[Keys.THEME_SELECTION] = selection
            if (ThemeColor.entries.any { c -> c.name == selection }) {
                it[Keys.THEME_COLOR] = selection
            }
        }
    }

    override val customThemeColor: Flow<String?> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> resolveCustomThemeColor(prefs[Keys.CUSTOM_THEME_COLOR]) }

    override suspend fun setCustomThemeColor(hex: String) {
        dataStore.edit { it[Keys.CUSTOM_THEME_COLOR] = hex }
    }

    override val nodeSelectionMode: Flow<NodeSelectionMode> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> NodeSelectionMode.fromStorage(prefs[Keys.NODE_SELECTION_MODE]) }

    override suspend fun setNodeSelectionMode(mode: NodeSelectionMode) {
        dataStore.edit { it[Keys.NODE_SELECTION_MODE] = mode.name }
    }

    override val bypassMainland: Flow<Boolean> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.BYPASS_MAINLAND] ?: false }

    override val killSwitchMode: Flow<KillSwitchMode> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> KillSwitchMode.fromStorage(prefs[Keys.KILL_SWITCH_MODE]) }

    override val perAppRoutes: Flow<Map<String, AppRoute>> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> PerAppRouteCodec.decode(prefs[Keys.PER_APP_DIRECT]) }

    override val hasConnectedOnce: Flow<Boolean> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.HAS_CONNECTED_ONCE] ?: false }

    override suspend fun markConnectedOnce() {
        dataStore.edit { it[Keys.HAS_CONNECTED_ONCE] = true }
    }

    override val nodeHintSeen: Flow<Boolean> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.NODE_HINT_SEEN] ?: false }

    override suspend fun markNodeHintSeen() {
        dataStore.edit { it[Keys.NODE_HINT_SEEN] = true }
    }

    override val autoHintSeen: Flow<Boolean> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.AUTO_HINT_SEEN] ?: false }

    override suspend fun markAutoHintSeen() {
        dataStore.edit { it[Keys.AUTO_HINT_SEEN] = true }
    }

    override val lastLeakCheck: Flow<LeakCheckRecord> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs ->
            LeakCheckRecord(
                checkedAtEpochMs = prefs[Keys.LEAK_CHECK_AT] ?: 0L,
                leaking = prefs[Keys.LEAK_CHECK_LEAKING] ?: false,
            )
        }

    override val lastExit: Flow<ExitSnapshot?> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs ->
            val address = prefs[Keys.LAST_EXIT_ADDRESS]
            val rtt = prefs[Keys.LAST_EXIT_RTT_MS]
            if (address.isNullOrBlank() || rtt == null || rtt < 0) {
                null
            } else {
                ExitSnapshot(address, rtt, prefs[Keys.LAST_EXIT_SESSION_AT] ?: 0L)
            }
        }

    override suspend fun recordLastExit(address: String, rttMs: Long, sessionStartedAt: Long) {
        dataStore.edit {
            it[Keys.LAST_EXIT_ADDRESS] = address
            it[Keys.LAST_EXIT_RTT_MS] = rttMs
            it[Keys.LAST_EXIT_SESSION_AT] = sessionStartedAt
        }
    }

    override val lastSessionStartedAt: Flow<Long> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.LAST_SESSION_STARTED_AT] ?: 0L }

    override suspend fun recordSessionStart(atEpochMs: Long) {
        dataStore.edit { it[Keys.LAST_SESSION_STARTED_AT] = atEpochMs }
    }

    override val recentNodeUses: Flow<List<RecentNodeUse>> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> decodeRecentNodeUses(prefs[Keys.RECENT_NODE_USES]) }

    override suspend fun recordNodeUse(nodeKey: String, atEpochMs: Long) {
        if (nodeKey.isEmpty()) return
        dataStore.edit { prefs ->
            val current = decodeRecentNodeUses(prefs[Keys.RECENT_NODE_USES])
            val next = mergeRecentNodeUse(current, nodeKey, atEpochMs)
            prefs[Keys.RECENT_NODE_USES] = next.map(::encodeRecentNodeUse).toSet()
        }
    }

    override suspend fun setBypassMainland(enabled: Boolean) {
        dataStore.edit { it[Keys.BYPASS_MAINLAND] = enabled }
    }

    override val beginnerMode: Flow<Boolean> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.ROUTE_PRESET] == null && prefs[Keys.BYPASS_MAINLAND] == null }

    override suspend fun exitBeginnerMode() {
        dataStore.edit { prefs ->
            // Write what is already in force, so leaving beginner mode does
            // not change routing — it only makes the choice explicit.
            if (prefs[Keys.ROUTE_PRESET] == null) {
                prefs[Keys.ROUTE_PRESET] = RoutePreset.BYPASS_MAINLAND.name
            }
            if (prefs[Keys.BLOCK_ADS] == null) {
                prefs[Keys.BLOCK_ADS] = true
            }
        }
    }

    override val routePreset: Flow<RoutePreset> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs ->
            prefs[Keys.ROUTE_PRESET]?.let(RoutePreset::fromStorage)
                // No stored choice: a new user gets the beginner setup, which
                // is domestic direct and everything else through the tunnel.
                ?: if (prefs[Keys.BYPASS_MAINLAND] == false) RoutePreset.GLOBAL_PROXY
                else RoutePreset.BYPASS_MAINLAND
        }

    override val scenes: Flow<List<Scene>> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> SceneCodec.decode(prefs[Keys.SCENES]) }

    override val manualPresetAt: Flow<Long> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.MANUAL_PRESET_AT] ?: 0L }

    override suspend fun setScenes(scenes: List<Scene>) {
        dataStore.edit { it[Keys.SCENES] = SceneCodec.encode(scenes) }
    }

    override suspend fun recordManualPresetChange(atEpochMs: Long) {
        dataStore.edit { it[Keys.MANUAL_PRESET_AT] = atEpochMs }
    }

    override val blockAds: Flow<Boolean> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.BLOCK_ADS] ?: (prefs[Keys.ROUTE_PRESET] == null && prefs[Keys.BYPASS_MAINLAND] == null) }

    override val subscribedRulePacks: Flow<Set<String>> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs ->
            prefs[Keys.RULE_PACKS].orEmpty()
                .split(',')
                .filter { it.isNotEmpty() }
                .toSet()
        }

    override val subscriptionUsage: Flow<Map<Long, com.justnpcx.starveil.core.model.SubscriptionUserInfo>> =
        dataStore.data
            .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
            .map { prefs -> parseUsage(prefs[Keys.SUB_USAGE]) }

    override val subscriptionRefreshedAt: Flow<Map<Long, Long>> =
        dataStore.data
            .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
            .map { prefs -> parseGroupTimestamps(prefs[Keys.SUB_REFRESHED_AT]) }

    override suspend fun recordSubscriptionRefreshed(groupId: Long, atEpochMs: Long) {
        dataStore.edit { prefs ->
            val current = parseGroupTimestamps(prefs[Keys.SUB_REFRESHED_AT]).toMutableMap()
            current[groupId] = atEpochMs
            prefs[Keys.SUB_REFRESHED_AT] = encodeGroupTimestamps(current)
        }
    }

    override suspend fun clipboardOfferHash(): String? =
        dataStore.data.first()[Keys.CLIPBOARD_OFFER_HASH]

    override suspend fun setClipboardOfferHash(hash: String) {
        dataStore.edit { it[Keys.CLIPBOARD_OFFER_HASH] = hash }
    }

    override suspend fun usageHistory(
        groupId: Long,
        days: Int,
    ): List<com.justnpcx.starveil.core.data.entity.UsageSnapshotEntity> {
        val from = java.time.LocalDate.now().toEpochDay() - days
        return usageSnapshots.since(groupId, from)
    }

    override suspend fun setSubscriptionUsage(
        groupId: Long,
        info: com.justnpcx.starveil.core.model.SubscriptionUserInfo?,
    ) {
        dataStore.edit { prefs ->
            val current = parseUsage(prefs[Keys.SUB_USAGE]).toMutableMap()
            if (info == null) current.remove(groupId) else current[groupId] = info
            prefs[Keys.SUB_USAGE] = encodeUsage(current)
        }
        // A reading with no used bytes says nothing about traffic; one with
        // them is the day's counter, and the forecast reads the differences.
        info?.usedBytes?.let { used ->
            val today = java.time.LocalDate.now().toEpochDay()
            usageSnapshots.upsert(
                com.justnpcx.starveil.core.data.entity.UsageSnapshotEntity(
                    groupId = groupId,
                    epochDay = today,
                    usedBytes = used,
                    recordedAt = System.currentTimeMillis(),
                ),
            )
            usageSnapshots.prune(today - USAGE_HISTORY_DAYS)
        }
    }

    override val dnsMetricsEnabled: Flow<Boolean> = dataStore.data
        .map { it[Keys.DNS_METRICS] ?: true }

    override val ruleSetsCheckedAt: Flow<Long> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.RULE_SETS_CHECKED_AT] ?: 0L }

    override suspend fun setRuleSetsCheckedAt(atEpochMs: Long) {
        dataStore.edit { it[Keys.RULE_SETS_CHECKED_AT] = atEpochMs }
    }

    override val subscriptionViaProxy: Flow<Boolean> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.SUBSCRIPTION_VIA_PROXY] ?: false }

    override suspend fun setSubscriptionViaProxy(enabled: Boolean) {
        dataStore.edit { it[Keys.SUBSCRIPTION_VIA_PROXY] = enabled }
    }

    override val localApiEnabled: Flow<Boolean> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.LOCAL_API] ?: false }

    override suspend fun setRoutePreset(preset: RoutePreset) {
        dataStore.edit { it[Keys.ROUTE_PRESET] = preset.name }
    }

    override suspend fun setBlockAds(enabled: Boolean) {
        dataStore.edit { it[Keys.BLOCK_ADS] = enabled }
    }

    override suspend fun setRulePackSubscribed(id: String, subscribed: Boolean) {
        dataStore.edit { prefs ->
            // Read and write inside one edit: two toggles in flight are then
            // serialised by DataStore instead of overwriting each other.
            val current = prefs[Keys.RULE_PACKS].orEmpty()
                .split(',')
                .filter { it.isNotEmpty() }
                .toMutableSet()
            if (subscribed) current += id else current -= id
            prefs[Keys.RULE_PACKS] = current.joinToString(",")
        }
    }

    override suspend fun setLocalApiEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.LOCAL_API] = enabled }
    }

    override suspend fun setDnsMetricsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.DNS_METRICS] = enabled }
    }

    override suspend fun setAutoReconnect(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_RECONNECT] = enabled }
    }

    override suspend fun setAutoSwitchOnDrop(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_SWITCH_ON_DROP] = enabled }
    }

    override suspend fun setInterruptOnNodeSwitch(enabled: Boolean) {
        dataStore.edit { it[Keys.INTERRUPT_ON_NODE_SWITCH] = enabled }
    }

    override suspend fun setKillSwitchMode(mode: KillSwitchMode) {
        dataStore.edit { it[Keys.KILL_SWITCH_MODE] = mode.name }
    }

    override suspend fun setPerAppRoutes(routes: Map<String, AppRoute>) {
        dataStore.edit { it[Keys.PER_APP_DIRECT] = PerAppRouteCodec.encode(routes) }
    }

    override suspend fun recordLeakCheck(record: LeakCheckRecord) {
        dataStore.edit {
            it[Keys.LEAK_CHECK_AT] = record.checkedAtEpochMs
            it[Keys.LEAK_CHECK_LEAKING] = record.leaking
        }
    }

    override val selectedProfileId: Flow<Long> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.SELECTED_PROFILE_ID] ?: 0L }

    override val selectedGroupId: Flow<Long> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.SELECTED_GROUP_ID] ?: 0L }

    // One snapshot, one decision: the group wins if both are somehow set.
    override val connectionTarget: Flow<ConnectionTarget> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs ->
            val group = prefs[Keys.SELECTED_GROUP_ID] ?: 0L
            val node = prefs[Keys.SELECTED_PROFILE_ID] ?: 0L
            when {
                group != 0L -> ConnectionTarget.Group(group)
                node != 0L -> ConnectionTarget.Node(node)
                else -> ConnectionTarget.None
            }
        }

    override suspend fun setSelectedProfileId(id: Long) {
        dataStore.edit {
            it[Keys.SELECTED_PROFILE_ID] = id
            // One connection target at a time; see the interface.
            if (id != 0L) it.remove(Keys.SELECTED_GROUP_ID)
        }
    }

    override suspend fun setSelectedGroupId(id: Long) {
        dataStore.edit {
            it[Keys.SELECTED_GROUP_ID] = id
            if (id != 0L) it.remove(Keys.SELECTED_PROFILE_ID)
        }
    }

    override suspend fun remapConnectionTarget(
        groupId: Long,
        remapped: Map<Long, Long>,
        vanished: Map<Long, String>,
    ): List<String> {
        var lines: List<String> = emptyList()
        dataStore.edit { prefs ->
            val out = mutableListOf<String>()
            val selectedNode = prefs[Keys.SELECTED_PROFILE_ID] ?: 0L
            val selectedGroup = prefs[Keys.SELECTED_GROUP_ID] ?: 0L
            decideTargetRemap(
                selectedNodeId = selectedNode,
                selectedGroupId = selectedGroup,
                groupId = groupId,
                remapped = remapped,
                vanished = vanished,
            )?.let { outcome ->
                when {
                    outcome.newNodeId != null -> prefs[Keys.SELECTED_PROFILE_ID] = outcome.newNodeId
                    outcome.fallbackToGroupId != null -> {
                        prefs[Keys.SELECTED_GROUP_ID] = outcome.fallbackToGroupId
                        prefs.remove(Keys.SELECTED_PROFILE_ID)
                    }
                }
                outcome.logLine?.let(out::add)
            }
            val scenes = SceneCodec.decode(prefs[Keys.SCENES])
            if (scenes.isNotEmpty()) {
                val (updated, sceneLogs) = remapScenes(scenes, groupId, remapped, vanished)
                if (sceneLogs.isNotEmpty()) {
                    prefs[Keys.SCENES] = SceneCodec.encode(updated)
                    out += sceneLogs
                }
            }
            val perAppRaw = prefs[Keys.PER_APP_DIRECT]
            val perApp = PerAppRouteCodec.decode(perAppRaw)
            if (perApp.isNotEmpty()) {
                val (updated, perAppLogs) = remapPerAppRoutes(perApp, groupId, remapped, vanished)
                if (perAppLogs.isNotEmpty()) {
                    prefs[Keys.PER_APP_DIRECT] = PerAppRouteCodec.encode(updated)
                    out += perAppLogs
                }
            }
            lines = out
        }
        return lines
    }

    override val subscriptionLastSuccessAt: Flow<Long> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.SUB_LAST_SUCCESS] ?: 0L }

    override val subscriptionLastFailureAt: Flow<Long> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.SUB_LAST_FAILURE] ?: 0L }

    override val subscriptionLastError: Flow<String?> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.SUB_LAST_ERROR] }

    override val lastHealthProbeAt: Flow<Long> = dataStore.data
        .catch { if (it is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw it }
        .map { prefs -> prefs[Keys.HEALTH_PROBE_AT] ?: 0L }

    override suspend fun recordHealthProbe(atEpochMs: Long) {
        dataStore.edit { it[Keys.HEALTH_PROBE_AT] = atEpochMs }
    }

    override suspend fun recordSubscriptionSuccess(atEpochMs: Long) {
        dataStore.edit {
            it[Keys.SUB_LAST_SUCCESS] = atEpochMs
            it.remove(Keys.SUB_LAST_ERROR)
        }
    }

    override suspend fun recordSubscriptionFailure(atEpochMs: Long, reason: String) {
        dataStore.edit {
            it[Keys.SUB_LAST_FAILURE] = atEpochMs
            it[Keys.SUB_LAST_ERROR] = reason
        }
    }
}

/**
 * `groupId,upload,download,total,expire,never` per entry, `;`-separated.
 *
 * Hand-rolled rather than JSON: a few numbers and an id do not need a parser,
 * and an empty field has to survive as "not stated" (see SubscriptionUserInfo).
 * The sixth `never` flag was added for Q-round expire semantics; old 5-field
 * entries still parse, with an empty expire meaning "not provided".
 */
internal fun encodeUsage(
    map: Map<Long, com.justnpcx.starveil.core.model.SubscriptionUserInfo>,
): String =
    map.entries.joinToString(";") { (id, info) ->
        listOf(
            id.toString(),
            info.uploadBytes?.toString().orEmpty(),
            info.downloadBytes?.toString().orEmpty(),
            info.totalBytes?.toString().orEmpty(),
            info.expireEpochSeconds?.toString().orEmpty(),
            if (info.expireNever) "1" else "0",
        ).joinToString(",")
    }

internal fun parseUsage(raw: String?): Map<Long, com.justnpcx.starveil.core.model.SubscriptionUserInfo> {
    if (raw.isNullOrBlank()) return emptyMap()
    val out = LinkedHashMap<Long, com.justnpcx.starveil.core.model.SubscriptionUserInfo>()
    for (entry in raw.split(";")) {
        val parts = entry.split(",")
        if (parts.size != 5 && parts.size != 6) continue
        val id = parts[0].toLongOrNull() ?: continue
        fun at(i: Int): Long? = parts.getOrNull(i)?.takeIf { it.isNotBlank() }?.toLongOrNull()
        val never = parts.getOrNull(5) == "1"
        out[id] = com.justnpcx.starveil.core.model.SubscriptionUserInfo(
            uploadBytes = at(1),
            downloadBytes = at(2),
            totalBytes = at(3),
            expireEpochSeconds = if (never) null else at(4),
            expireNever = never,
        )
    }
    return out
}

internal fun encodeGroupTimestamps(map: Map<Long, Long>): String =
    map.entries.joinToString(";") { (id, at) -> "$id,$at" }

internal fun parseGroupTimestamps(raw: String?): Map<Long, Long> {
    if (raw.isNullOrBlank()) return emptyMap()
    val out = LinkedHashMap<Long, Long>()
    for (entry in raw.split(";")) {
        val parts = entry.split(",")
        if (parts.size != 2) continue
        val id = parts[0].toLongOrNull() ?: continue
        val at = parts[1].toLongOrNull() ?: continue
        out[id] = at
    }
    return out
}

/** How many uses are kept; the card only ever draws three. */
private const val MAX_RECENT_NODE_USES = 20

/** One set entry: timestamp first, so the node key may contain anything. */
internal fun encodeRecentNodeUse(use: RecentNodeUse): String =
    "${use.atEpochMs}|${use.nodeKey}"

/** Newest first; malformed entries are dropped rather than crashing a read. */
internal fun decodeRecentNodeUses(entries: Set<String>?): List<RecentNodeUse> =
    entries.orEmpty().mapNotNull { entry ->
        val at = entry.substringBefore('|').toLongOrNull() ?: return@mapNotNull null
        val key = entry.substringAfter('|', missingDelimiterValue = "")
        if (key.isEmpty()) null else RecentNodeUse(key, at)
    }.sortedByDescending { it.atEpochMs }

/**
 * Record one use: the same node moves to the front instead of appearing twice,
 * and the list stays bounded.
 */
internal fun mergeRecentNodeUse(
    current: List<RecentNodeUse>,
    nodeKey: String,
    atEpochMs: Long,
    limit: Int = MAX_RECENT_NODE_USES,
): List<RecentNodeUse> =
    (current.filterNot { it.nodeKey == nodeKey } + RecentNodeUse(nodeKey, atEpochMs))
        .sortedByDescending { it.atEpochMs }
        .take(limit)
