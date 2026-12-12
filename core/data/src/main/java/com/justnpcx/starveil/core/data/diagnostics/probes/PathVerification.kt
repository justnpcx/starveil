package com.justnpcx.starveil.core.data.diagnostics.probes

import com.justnpcx.starveil.core.data.network.ExitProbe
import javax.inject.Inject
import javax.inject.Singleton

/** Whether traffic actually leaves through the tunnel. */
data class PathResult(
    val verified: Boolean,
    /** The last endpoint's failure, when it failed. */
    val reason: String? = null,
)

/**
 * The path check: the exit probe, asked as a yes/no question.
 *
 * It is the same probe the dashboard already runs — through the tunnel, five
 * second timeout — so the doctor and the ring can never disagree about whether
 * the tunnel works. A second implementation would be a second answer.
 */
@Singleton
class PathVerification @Inject constructor(
    private val exitProbe: ExitProbe,
) {

    open suspend fun verify(): PathResult {
        val exit = exitProbe.probe()
        return if (exit != null) {
            PathResult(verified = true)
        } else {
            PathResult(verified = false, reason = exitProbe.lastFailure.value?.reason)
        }
    }
}
