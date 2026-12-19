package com.justnpcx.starveil.core.subscription

import com.justnpcx.starveil.core.data.repository.GroupRepository
import com.justnpcx.starveil.core.data.repository.ProfileRepository
import com.justnpcx.starveil.core.model.Profile
import com.justnpcx.starveil.core.model.ProxyGroup
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Resolves a share link (`vless://…`) to a [Profile]. Injected by :app from the
 * ProtocolRegistry, so this module never depends on :core:kernel and a feature
 * module never has to either.
 */
fun interface LinkResolver {
    fun resolve(link: String): Profile?
}

/**
 * The inverse of [LinkResolver]: a [Profile] as a share link, or null when the
 * profile is not something any protocol can express.
 *
 * Injected by :app from the ProtocolRegistry, for the same reason as
 * [LinkResolver] — a feature module must not depend on :core:kernel.
 */
fun interface LinkExporter {
    fun export(profile: Profile): String?
}

/** A complete sing-box config; unlike a URI, this can preserve a detour. */
fun interface SingBoxJsonExporter {
    fun export(profile: Profile, front: Profile?): String?
}

/**
 * What a piece of text would import, without importing it.
 *
 * The add panel shows what is on the clipboard before the user commits to it,
 * and the tile that leads to the clipboard is greyed out when this is empty —
 * so the parse has to be available on its own, not only as a side effect of an
 * import.
 */
data class LinkPreview(
    /** Every node link the text resolved to, in order. */
    val nodes: List<Profile>,
    /** The first http(s) URL, which is a subscription rather than a node. */
    val subscriptionUrl: String?,
) {
    val isEmpty: Boolean get() = nodes.isEmpty() && subscriptionUrl == null
}

/** The result of importing several lines at once. */
data class BatchOutcome(
    val added: Int,
    /** The rows this batch created, in order. */
    val addedIds: List<Long> = emptyList(),
    /** Rows that were already stored, by id. */
    val duplicates: List<Long> = emptyList(),
    val failures: List<ImportFailure> = emptyList(),
)

sealed interface ImportOutcome {
    /** [id] is the stored row, so the caller can point at it. */
    data class AddedNode(val name: String, val id: Long = 0L) : ImportOutcome

    /** The link resolves to a node that is already stored. */
    data class Duplicate(val name: String, val id: Long) : ImportOutcome

    /** [dropped] is how many entries the subscription carried but could not be used. */
    data class AddedSubscription(val nodeCount: Int, val dropped: Int = 0) : ImportOutcome
    data class Failed(val failure: ImportFailure) : ImportOutcome
}

/** Why an import did nothing, as data so the screen owns the wording. */
sealed interface ImportFailure {
    data object NothingToImport : ImportFailure

    data object LinkUnparseable : ImportFailure

    data class Subscription(val reason: SubscriptionFailure) : ImportFailure
}

/**
 * The one entry point for "get nodes into the app": paste a share link, or
 * paste a subscription URL.
 *
 * A share link is resolved and stored directly. Anything http(s) is treated as
 * a subscription: a group is created (or reused) and one refresh is run, which
 * preserves the usual failure rule — a failed refresh never wipes the nodes
 * already stored.
 */
@Singleton
class LinkImporter @Inject constructor(
    private val resolver: LinkResolver,
    private val profiles: ProfileRepository,
    private val groups: GroupRepository,
    private val updater: SubscriptionUpdater,
    private val refreshScheduler: SubscriptionRefreshScheduler,
) {

    /**
     * Parses [text] without touching the database or the network.
     *
     * Whitespace and newlines both separate entries: a share sheet copies one
     * link, but a subscription's "export" page and a chat message both hand
     * over several at once, one per line.
     */
    fun preview(text: String): LinkPreview {
        val nodes = mutableListOf<Profile>()
        var subscription: String? = null
        for (token in splitImportUnits(text)) {
            if (isSubscriptionUrl(token)) {
                if (subscription == null) subscription = token
            } else {
                resolver.resolve(token)?.let { nodes += it }
            }
        }
        return LinkPreview(nodes = nodes, subscriptionUrl = subscription)
    }

    /**
     * Imports every entry in [text], reporting what failed rather than stopping
     * at the first bad line — a pasted block with one broken link should still
     * bring in the rest.
     */
    suspend fun importMany(text: String): BatchOutcome {
        var added = 0
        val addedIds = mutableListOf<Long>()
        val duplicates = mutableListOf<Long>()
        val failures = mutableListOf<ImportFailure>()
        for (token in splitImportUnits(text)) {
            when (val outcome = import(token)) {
                is ImportOutcome.AddedNode -> {
                    added++
                    addedIds += outcome.id
                }
                is ImportOutcome.Duplicate -> duplicates += outcome.id
                is ImportOutcome.AddedSubscription -> added += outcome.nodeCount
                is ImportOutcome.Failed -> failures += outcome.failure
            }
        }
        return BatchOutcome(
            added = added,
            addedIds = addedIds,
            duplicates = duplicates,
            failures = failures,
        )
    }

    suspend fun import(text: String, subscriptionName: String? = null): ImportOutcome {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ImportOutcome.Failed(ImportFailure.NothingToImport)

        return if (isSubscriptionUrl(trimmed)) {
            importSubscription(trimmed, subscriptionName)
        } else {
            importShareLink(trimmed)
        }
    }

    private suspend fun importShareLink(link: String): ImportOutcome {
        val profile = resolver.resolve(link)
            ?: return ImportOutcome.Failed(ImportFailure.LinkUnparseable)
        // A link pasted twice is one node, not two rows: the identity is what a
        // user would call "the same node" — protocol, endpoint and name.
        val existing = profiles.observeAll().first().firstOrNull { it.sameNodeAs(profile) }
        if (existing != null) return ImportOutcome.Duplicate(existing.name, existing.id)
        val id = profiles.upsert(profile)
        return ImportOutcome.AddedNode(profile.name, id)
    }

    /** Two profiles are the same node when a user would say so. */
    private fun Profile.sameNodeAs(other: Profile): Boolean =
        type == other.type && server == other.server && port == other.port && name == other.name

    private suspend fun importSubscription(url: String, name: String?): ImportOutcome {
        // One subscription URL is one group that refreshes. Inserting a fresh
        // group on every import split the same subscription's nodes across
        // duplicates — which showed up as three identical chips in the node
        // list after three imports.
        val existing = groups.findBySubscriptionUrl(url)
        val groupId = existing?.id
            ?: groups.upsert(
                ProxyGroup(
                    // A named subscription keeps its name; an unnamed one is
                    // called after its host, so two subscriptions are not both
                    // "Subscription" in the chip row.
                    name = name?.trim()?.takeIf { it.isNotEmpty() } ?: defaultName(url),
                    subscriptionUrl = url,
                ),
            )
        // Schedule before the first fetch: a group whose initial fetch fails
        // still has a URL, and must retry on the periodic cadence rather than
        // stay empty forever.
        refreshScheduler.schedule(groupId)
        val outcome = updater.update(groupId, url)
        if (outcome is SubscriptionUpdateOutcome.Success && outcome.profileCount > 0) {
            // Read the group back through the same column the node list reads.
            // A group that exists but owns nothing is the state a failed first
            // import leaves behind, and a later refresh inherits it: the update
            // reports success, the rows end up where this group does not look,
            // and every refresh after that repeats the same empty result. An
            // import that says "41 nodes" must never be followed by an empty
            // group, so the group row is rebuilt and the write is tried once
            // more.
            if (profiles.observeByGroup(groupId).first().isEmpty()) {
                groups.upsert(
                    ProxyGroup(
                        id = groupId,
                        name = existing?.name
                            ?: name?.trim()?.takeIf { it.isNotEmpty() }
                            ?: defaultName(url),
                        subscriptionUrl = url,
                    ),
                )
                updater.update(groupId, url)
            }
        }
        return when (outcome) {
            is SubscriptionUpdateOutcome.Success ->
                ImportOutcome.AddedSubscription(outcome.profileCount, outcome.dropped)
            is SubscriptionUpdateOutcome.Failure ->
                ImportOutcome.Failed(ImportFailure.Subscription(outcome.reason))
        }
    }

    /** The host of [url], or the generic label when it cannot be read. */
    private fun defaultName(url: String): String =
        runCatching { java.net.URI(url).host }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: SUBSCRIPTION_GROUP_NAME

    private fun isSubscriptionUrl(token: String): Boolean =
        token.startsWith("http://", ignoreCase = true) ||
            token.startsWith("https://", ignoreCase = true)

    private companion object {
        const val SUBSCRIPTION_GROUP_NAME = "Subscription"
    }
}

/**
 * True when [text] carries both WireGuard section markers, ignoring comments
 * and blank lines. Shared by import paths and scanners so a `.conf` is never
 * treated as a bag of whitespace-separated links.
 */
fun isWireGuardConf(text: String): Boolean {
    var hasInterface = false
    var hasPeer = false
    for (raw in text.lineSequence()) {
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) continue
        when (line.lowercase()) {
            "[interface]" -> hasInterface = true
            "[peer]" -> hasPeer = true
        }
    }
    return hasInterface && hasPeer
}

/**
 * Splits pasted text into import units.
 *
 * A WireGuard `.conf` is one unit from `[Interface]` through the last section,
 * key/value, comment or blank line of that block — never split on whitespace.
 * Everything else is whitespace-separated links. Mixed input keeps both: the
 * conf block imports as one node and the surrounding links import normally,
 * in the order they appear. A comment line outside a conf block is ignored
 * rather than reported as a broken link.
 */
fun splitImportUnits(text: String): List<String> {
    if (text.isBlank()) return emptyList()
    val units = mutableListOf<String>()
    val conf = StringBuilder()
    var inConf = false

    fun flushConf() {
        if (!inConf) return
        val block = conf.toString().trim()
        if (block.isNotEmpty()) units += block
        conf.clear()
        inConf = false
    }

    for (raw in text.lineSequence()) {
        val line = raw.trim()
        if (inConf) {
            if (isConfContinuation(line)) {
                if (conf.isNotEmpty()) conf.append('\n')
                conf.append(raw)
                continue
            }
            flushConf()
        }
        if (line.isEmpty()) continue
        if (line.startsWith("#") || line.startsWith(";")) continue
        if (line.equals("[Interface]", ignoreCase = true)) {
            inConf = true
            conf.append(raw)
            continue
        }
        if (isLinkLine(line)) {
            line.split(WHITESPACE).map { it.trim() }.filter { it.isNotEmpty() }.forEach { units += it }
        } else if (line.startsWith("[") && line.endsWith("]")) {
            // A stray section outside a conf has nothing to import; keep the
            // text as a unit so the caller reports it instead of swallowing it.
            units += line
        } else if (line.contains('=')) {
            // Key/value outside a conf is not a share link, but treating the
            // whole line as one failing unit is more honest than splitting it
            // into nonsense tokens.
            units += line
        } else {
            line.split(WHITESPACE).map { it.trim() }.filter { it.isNotEmpty() }.forEach { units += it }
        }
    }
    flushConf()
    return units
}

/**
 * A cheap recognition check for scanners and previews: WireGuard conf blocks
 * and known share/subscription schemes only. It does not parse the fields —
 * [LinkResolver] still does that.
 */
fun looksImportableText(text: String): Boolean {
    if (isWireGuardConf(text)) return true
    val units = splitImportUnits(text)
    if (units.isEmpty()) return false
    return units.all { unit ->
        val lower = unit.lowercase()
        lower.startsWith("http://") || lower.startsWith("https://") ||
            SHARE_SCHEMES.any { lower.startsWith(it) }
    }
}

private val SHARE_SCHEMES = listOf(
    "vless://", "vmess://", "trojan://", "ss://", "hysteria2://", "hy2://",
    "tuic://", "wireguard://",
)

private fun isConfContinuation(line: String): Boolean {
    if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) return true
    if (line.startsWith("[") && line.endsWith("]")) return true
    if (line.contains('=') && !isLinkLine(line)) return true
    return false
}

private fun isLinkLine(line: String): Boolean {
    val lower = line.lowercase()
    return lower.startsWith("vless://") || lower.startsWith("vmess://") ||
        lower.startsWith("trojan://") || lower.startsWith("ss://") ||
        lower.startsWith("hysteria2://") || lower.startsWith("hy2://") ||
        lower.startsWith("tuic://") || lower.startsWith("wireguard://") ||
        lower.startsWith("http://") || lower.startsWith("https://")
}

private val WHITESPACE = Regex("\\s+")
