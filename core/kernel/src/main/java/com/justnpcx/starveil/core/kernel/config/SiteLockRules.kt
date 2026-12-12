package com.justnpcx.starveil.core.kernel.config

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
 * An unresolved lock becomes `reject`, not a dropped rule. A site the user
 * pinned must not quietly go out through whatever `final` happens to be; a
 * blocked page is visible and fixable, a leak is neither.
 */
object SiteLockRules {

    fun emit(locks: List<SiteLockRule>): List<Map<String, Any?>> = locks.mapNotNull { lock ->
        val domains = lock.domains.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (domains.isEmpty()) return@mapNotNull null
        val rule = linkedMapOf<String, Any?>("domain_suffix" to domains)
        if (lock.outboundTag != null) {
            rule["action"] = "route"
            rule["outbound"] = lock.outboundTag
        } else {
            rule["action"] = "reject"
        }
        rule
    }
}
