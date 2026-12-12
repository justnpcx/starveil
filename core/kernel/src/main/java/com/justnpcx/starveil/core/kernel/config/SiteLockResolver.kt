package com.justnpcx.starveil.core.kernel.config

import com.justnpcx.starveil.core.model.LockCandidate
import com.justnpcx.starveil.core.model.SiteLock

/**
 * Turns stored locks into rules, by finding each lock's node again.
 *
 * Matching is endpoint first: the address and port are what a node *is*, and a
 * rename does not change them. A name is only a tie-breaker, for the case of
 * two nodes sharing one endpoint (a different SNI, for instance) — and when
 * even that does not decide, the lock resolves to null and [SiteLockRules]
 * emits `reject`. Failing closed is the whole point: routing a locked site
 * through a node the user did not name is a leak, while a blocked page is
 * visible and fixable.
 *
 * A candidate whose tag is null is not a match either: the node is in the
 * library but not in this config (a different group, a disabled profile), and
 * a rule pointing at a tag the router does not know is a config error.
 */
object SiteLockResolver {

    fun resolve(locks: List<SiteLock>, candidates: List<LockCandidate>): List<SiteLockRule> =
        locks.map { lock ->
            SiteLockRule(domains = lock.domains, outboundTag = match(lock, candidates)?.tag)
        }

    /**
     * The one node a lock names, or null when that is not decidable.
     *
     * Endpoint equality is the primary key. A single endpoint match is the
     * node even if its name changed; several endpoint matches are narrowed by
     * the stored name, and if that leaves zero or more than one, the answer is
     * "cannot tell" rather than a guess.
     */
    fun match(lock: SiteLock, candidates: List<LockCandidate>): LockCandidate? {
        val byEndpoint = candidates.filter { candidate ->
            candidate.server == lock.nodeServer &&
                candidate.port == lock.nodePort &&
                candidate.tag != null
        }
        return when (byEndpoint.size) {
            0 -> null
            1 -> byEndpoint.single()
            else -> byEndpoint.singleOrNull { it.name == lock.nodeName }
        }
    }
}
