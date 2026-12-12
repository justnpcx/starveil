package com.justnpcx.starveil.core.kernel.config

import com.justnpcx.starveil.core.model.isAddressRange

/**
 * One site lock, as the config builder needs it.
 *
 * [outboundTag] is the answer to "where does this go", already resolved by the
 * caller: the builder does not know node ids or definitions. A null tag is not
 * "use the default" — it is "the node this lock names is gone", and the lock
 * must fail closed rather than let the site leave by another route.
 */
data class SiteLockRule(
    val domains: List<String>,
    val outboundTag: String?,
)

/**
 * Locks, as route rules.
 *
 * They are emitted first — after sniffing, before ads, per-app, packs, LAN,
 * user rules and the preset — because sing-box matches the first rule: a lock
 * that could be overruled by a later rule would not be a lock.
 *
 * A lock can carry two kinds of target. Names become `domain_suffix`; address
 * ranges become `ip_cidr`. The second rule is the fallback for a connection
 * that arrives with no name — a literal IP, ECH/DoH that hides the SNI, or a
 * sniffer that lost the race — so a locked site cannot fall through to the
 * route's `final` just because the name was unavailable.
 *
 * An unresolved lock becomes `reject`, not a dropped rule. A site the user
 * pinned must not quietly go out through whatever `final` happens to be; a
 * blocked page is visible and fixable, a leak is neither.
 */
object SiteLockRules {

    fun emit(locks: List<SiteLockRule>): List<Map<String, Any?>> = locks.flatMap { lock ->
        val targets = lock.domains.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (targets.isEmpty()) return@flatMap emptyList()
        val names = targets.filterNot(::isAddressRange)
        val ranges = targets.filter(::isAddressRange)
        buildList {
            if (names.isNotEmpty()) add(rule("domain_suffix", names, lock.outboundTag))
            if (ranges.isNotEmpty()) add(rule("ip_cidr", ranges, lock.outboundTag))
        }
    }

    private fun rule(
        matcher: String,
        values: List<String>,
        outboundTag: String?,
    ): Map<String, Any?> = linkedMapOf<String, Any?>(matcher to values).apply {
        if (outboundTag != null) {
            put("action", "route")
            put("outbound", outboundTag)
        } else {
            put("action", "reject")
        }
    }
}
