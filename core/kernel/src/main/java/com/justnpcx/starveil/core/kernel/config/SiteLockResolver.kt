package com.justnpcx.starveil.core.kernel.config

import com.justnpcx.starveil.core.model.LockCandidate
import com.justnpcx.starveil.core.model.SiteLock

/**
 * Turns stored locks into rules, by finding each lock's node again.
 *
 * Matching is on the full definition — name, address and port — because a
 * name alone is not unique and an address alone survives a rename. When no
 * candidate matches, the lock resolves to a null tag: [SiteLockRules] then
 * emits `reject`, which is the whole point of failing closed.
 *
 * A candidate whose tag is null is not a match either: the node is in the
 * library but not in this config (a different group, a disabled profile), and
 * a rule pointing at a tag the router does not know is a config error.
 */
object SiteLockResolver {

    fun resolve(locks: List<SiteLock>, candidates: List<LockCandidate>): List<SiteLockRule> =
        locks.map { lock ->
            val match = candidates.firstOrNull { candidate ->
                candidate.name == lock.nodeName &&
                    candidate.server == lock.nodeServer &&
                    candidate.port == lock.nodePort &&
                    candidate.tag != null
            }
            SiteLockRule(domains = lock.domains, outboundTag = match?.tag)
        }
}
