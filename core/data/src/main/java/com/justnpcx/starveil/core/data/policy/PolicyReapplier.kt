package com.justnpcx.starveil.core.data.policy

/**
 * Rebuilds the running tunnel after a policy edit that is not a preference.
 *
 * The site locks live in their own table rather than in DataStore, so the
 * dashboard's preference-driven rebuild does not see them. The page that owns
 * the edit calls this after the write; the implementation is the same
 * down-then-up restart every other policy change uses.
 *
 * An interface rather than a direct dependency because `feature:rules` must
 * not see `feature:dashboard`, which owns the tunnel.
 */
fun interface PolicyReapplier {
    /** No-op when no tunnel is running: the next connect reads the new policy. */
    suspend fun reapply()
}
