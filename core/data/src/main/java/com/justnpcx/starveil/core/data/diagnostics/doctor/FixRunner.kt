package com.justnpcx.starveil.core.data.diagnostics.doctor

import kotlinx.coroutines.delay

/**
 * What "fix everything" is allowed to ask the app to do.
 *
 * The runner lives here; the actions live where the tunnel is owned. The
 * interface is one method because there is exactly one automatic remedy today
 * — restart the core — and a wider interface would be a wider thing to keep
 * honest.
 */
interface TunnelControl {
    /** Whether a tunnel is running right now. */
    fun isUp(): Boolean

    /** Rebuild the tunnel; true when it came back up. */
    suspend fun restart(): Boolean
}

/** One step of a plan. Returns whether the step was applied, not whether it worked. */
fun interface RemedyExecutor {
    suspend fun apply(remedy: Remedy): Boolean
}

/**
 * What a plan did.
 *
 * [applied] counts steps the executor accepted; [verified] is the one path
 * check after the plan, not a per-step verdict. A plan that applied two steps
 * and still cannot pass traffic is "applied 2, still broken", which is the
 * honest sentence.
 */
data class FixOutcome(val applied: Int, val verified: Boolean)

/**
 * Runs the automatic remedies as one plan.
 *
 * Only [RemedyKind.AUTO] steps run: a system setting is a link the user
 * follows and manual advice is not something an app may do for them. Each
 * step waits its own [Remedy.settleMs] before the next, and the whole plan is
 * verified once at the end — verifying after every step would spend a probe
 * on a state that is about to change again.
 *
 * Verification is skipped when nothing was applied or the tunnel is not up.
 * A path probe run without a tunnel measures the phone's own connection, so
 * it answers "yes" for exactly the failure the plan was meant to fix — the
 * false positive that made a failed restart read as "tunnel verified".
 */
class FixRunner(
    private val executor: RemedyExecutor,
    private val verify: suspend () -> Boolean,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
    /** Whether a tunnel is up right now; false makes the verdict unverifiable. */
    private val tunnelUp: () -> Boolean = { true },
) {

    suspend fun run(plan: List<Remedy>): FixOutcome {
        var applied = 0
        for (remedy in plan) {
            if (remedy.kind != RemedyKind.AUTO) continue
            if (executor.apply(remedy)) applied += 1
            if (remedy.settleMs > 0L) sleep(remedy.settleMs)
        }
        // Nothing applied means there is nothing to have verified; no tunnel
        // means the probe would describe the physical network instead.
        val verified = applied > 0 && tunnelUp() && verify()
        return FixOutcome(applied = applied, verified = verified)
    }
}
