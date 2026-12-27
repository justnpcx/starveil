package com.justnpcx.starveil.feature.ssh.connect

import kotlin.math.roundToLong

/**
 * Keepalive policy (task book §无感重连 / S0 门 1 裁定):
 * sshlib 0.4.0 has no runtime keepalive interval API, so the host schedules
 * `SshClient.ping()` at 15s foreground / 30s background, CountMax 3, and
 * falls back to channel/transport liveness when the server answers
 * NotSupported (no keepalive@openssh.com).
 */
data class KeepAliveConfig(
    val foregroundIntervalMs: Long = 15_000L,
    val backgroundIntervalMs: Long = 30_000L,
    val countMax: Int = 3,
) {
    fun intervalMs(foreground: Boolean): Long =
        if (foreground) foregroundIntervalMs else backgroundIntervalMs
}

enum class KeepAliveOutcome { ALIVE, FAILED, NOT_SUPPORTED }

enum class KeepAliveDecision { CONTINUE, DEAD }

class KeepAliveTracker(
    val config: KeepAliveConfig = KeepAliveConfig(),
    private val fallbackAlive: () -> Boolean = { true },
) {
    var consecutiveMisses: Int = 0
        private set

    fun onResult(outcome: KeepAliveOutcome): KeepAliveDecision = when (outcome) {
        KeepAliveOutcome.ALIVE -> {
            consecutiveMisses = 0
            KeepAliveDecision.CONTINUE
        }

        KeepAliveOutcome.NOT_SUPPORTED -> {
            // No ping extension: degrade to channel/transport liveness instead
            // of counting a failure per tick.
            if (fallbackAlive()) {
                consecutiveMisses = 0
                KeepAliveDecision.CONTINUE
            } else {
                countMiss()
            }
        }

        KeepAliveOutcome.FAILED -> countMiss()
    }

    private fun countMiss(): KeepAliveDecision {
        consecutiveMisses += 1
        return if (consecutiveMisses >= config.countMax) {
            KeepAliveDecision.DEAD
        } else {
            KeepAliveDecision.CONTINUE
        }
    }

    fun reset() {
        consecutiveMisses = 0
    }
}

/**
 * Reconnect backoff: 1 / 2 / 4 / 8 / 15 / 30 / 60s cap, ±20% jitter, infinite
 * retries (permanent errors stop instead).
 */
object ReconnectBackoff {
    val STEPS_SECONDS = listOf(1L, 2L, 4L, 8L, 15L, 30L, 60L)
    const val JITTER_FRACTION = 0.2

    fun baseDelayMs(attempt: Int): Long {
        val idx = attempt.coerceIn(0, STEPS_SECONDS.lastIndex)
        return STEPS_SECONDS[idx] * 1000L
    }

    /**
     * [jitter] is a value in [0, 1] from the injected random source:
     * 0.5 is no jitter, 0 → -20%, 1 → +20%.
     */
    fun delayMs(attempt: Int, jitter: Double): Long {
        val j = jitter.coerceIn(0.0, 1.0)
        val factor = 1.0 - JITTER_FRACTION + 2 * JITTER_FRACTION * j
        return (baseDelayMs(attempt) * factor).roundToLong()
    }

    fun nextAttempt(attempt: Int): Int = attempt + 1
}

/**
 * Single-flight reconnect state machine (pure, time-injected).
 *
 * "立即重连" dials immediately; if that fails, backoff continues from the
 * current tier (the attempt is not reset). Cancelling stops the dial and any
 * pending timer. A suspended state stops both the timer and the dial loop.
 */
data class ReconnectState(
    val attempt: Int = 0,
    val nextRetryAtMs: Long? = null,
    val suspendedReason: SuspendReason? = null,
    val stoppedPermanent: AuthFailure? = null,
    val cancelled: Boolean = false,
    val dialing: Boolean = false,
) {
    val isSuspended: Boolean get() = suspendedReason != null
    val isPermanent: Boolean get() = stoppedPermanent != null
    val canDial: Boolean get() = !isSuspended && !isPermanent && !cancelled && !dialing
}

object ReconnectMachine {

    fun startDial(state: ReconnectState): ReconnectState =
        if (!state.canDial) state else state.copy(dialing = true, nextRetryAtMs = null)

    fun onConnected(state: ReconnectState): ReconnectState =
        state.copy(attempt = 0, nextRetryAtMs = null, dialing = false, suspendedReason = null)

    fun onDialFailed(
        state: ReconnectState,
        now: Long,
        jitter: Double,
    ): ReconnectState {
        if (state.isSuspended || state.isPermanent || state.cancelled) {
            return state.copy(dialing = false)
        }
        val delay = ReconnectBackoff.delayMs(state.attempt, jitter)
        return state.copy(
            attempt = ReconnectBackoff.nextAttempt(state.attempt),
            nextRetryAtMs = now + delay,
            dialing = false,
        )
    }

    fun onInteractionNeeded(state: ReconnectState, reason: SuspendReason): ReconnectState =
        state.copy(
            suspendedReason = reason,
            nextRetryAtMs = null,
            dialing = false,
        )

    /** User confirmed the pending change/dialog: dial now, attempt tier unchanged. */
    fun onUserConfirmed(state: ReconnectState, now: Long): ReconnectState =
        if (state.isPermanent || state.cancelled) state
        else state.copy(suspendedReason = null, nextRetryAtMs = now, dialing = false)

    fun onPermanent(state: ReconnectState, failure: AuthFailure): ReconnectState =
        state.copy(stoppedPermanent = failure, nextRetryAtMs = null, dialing = false)

    /** "立即重连": due now; failure later continues from the same attempt tier. */
    fun onImmediateReconnect(state: ReconnectState, now: Long): ReconnectState =
        if (!state.canDial) state else state.copy(nextRetryAtMs = now, cancelled = false)

    fun onCancel(state: ReconnectState): ReconnectState =
        state.copy(cancelled = true, nextRetryAtMs = null, dialing = false)

    fun onResume(state: ReconnectState): ReconnectState =
        state.copy(cancelled = false)

    fun isDialDue(state: ReconnectState, now: Long): Boolean =
        state.canDial && state.nextRetryAtMs != null && state.nextRetryAtMs <= now

    fun remainingMs(state: ReconnectState, now: Long): Long =
        (state.nextRetryAtMs ?: now).minus(now).coerceAtLeast(0L)
}
