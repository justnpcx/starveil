package com.justnpcx.starveil.feature.ssh.connect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [B-6] keepalive intervals/countmax, backoff jitter, single-flight reconnect machine. */
class ReconnectPolicyTest {

    @Test
    fun `keepalive uses 15s foreground and 30s background with countmax 3`() {
        val cfg = KeepAliveConfig()
        assertEquals(15_000L, cfg.intervalMs(true))
        assertEquals(30_000L, cfg.intervalMs(false))
        assertEquals(3, cfg.countMax)
    }

    @Test
    fun `keepalive dies after three consecutive misses and resets on alive`() {
        val tracker = KeepAliveTracker()
        assertEquals(KeepAliveDecision.CONTINUE, tracker.onResult(KeepAliveOutcome.FAILED))
        assertEquals(KeepAliveDecision.CONTINUE, tracker.onResult(KeepAliveOutcome.FAILED))
        assertEquals(KeepAliveDecision.CONTINUE, tracker.onResult(KeepAliveOutcome.ALIVE))
        assertEquals(0, tracker.consecutiveMisses)
        assertEquals(KeepAliveDecision.CONTINUE, tracker.onResult(KeepAliveOutcome.FAILED))
        assertEquals(KeepAliveDecision.CONTINUE, tracker.onResult(KeepAliveOutcome.FAILED))
        assertEquals(KeepAliveDecision.DEAD, tracker.onResult(KeepAliveOutcome.FAILED))
    }

    @Test
    fun `keepalive not supported degrades to fallback liveness`() {
        var alive = true
        val tracker = KeepAliveTracker(fallbackAlive = { alive })
        repeat(5) { assertEquals(KeepAliveDecision.CONTINUE, tracker.onResult(KeepAliveOutcome.NOT_SUPPORTED)) }
        assertEquals(0, tracker.consecutiveMisses)
        alive = false
        assertEquals(KeepAliveDecision.CONTINUE, tracker.onResult(KeepAliveOutcome.NOT_SUPPORTED))
        assertEquals(KeepAliveDecision.CONTINUE, tracker.onResult(KeepAliveOutcome.NOT_SUPPORTED))
        assertEquals(KeepAliveDecision.DEAD, tracker.onResult(KeepAliveOutcome.NOT_SUPPORTED))
    }

    @Test
    fun `backoff sequence is one two four eight fifteen thirty sixty and caps`() {
        assertEquals(listOf(1L, 2L, 4L, 8L, 15L, 30L, 60L), ReconnectBackoff.STEPS_SECONDS)
        for ((i, sec) in ReconnectBackoff.STEPS_SECONDS.withIndex()) {
            assertEquals(sec * 1000L, ReconnectBackoff.baseDelayMs(i))
            assertEquals(sec * 1000L, ReconnectBackoff.delayMs(i, 0.5))
        }
        assertEquals(60_000L, ReconnectBackoff.baseDelayMs(7))
        assertEquals(60_000L, ReconnectBackoff.baseDelayMs(99))
    }

    @Test
    fun `backoff jitter stays within plus minus twenty percent`() {
        assertEquals(800L, ReconnectBackoff.delayMs(0, 0.0))
        assertEquals(1200L, ReconnectBackoff.delayMs(0, 1.0))
        assertEquals(48_000L, ReconnectBackoff.delayMs(6, 0.0))
        assertEquals(72_000L, ReconnectBackoff.delayMs(6, 1.0))
        // Out-of-range jitter is clamped.
        assertEquals(800L, ReconnectBackoff.delayMs(0, -5.0))
        assertEquals(1200L, ReconnectBackoff.delayMs(0, 5.0))
    }

    @Test
    fun `dial failure advances attempt tier and schedules retry with jitter`() {
        val first = ReconnectMachine.onDialFailed(ReconnectState(), now = 10_000L, jitter = 0.5)
        assertEquals(1, first.attempt)
        assertEquals(11_000L, first.nextRetryAtMs)
        assertFalse(first.dialing)

        val second = ReconnectMachine.onDialFailed(first, now = 11_000L, jitter = 0.5)
        assertEquals(2, second.attempt)
        assertEquals(13_000L, second.nextRetryAtMs)
    }

    @Test
    fun `immediate reconnect dials now and keeps the current attempt tier`() {
        val waiting = ReconnectMachine.onDialFailed(ReconnectState(), 0L, 0.5) // attempt 1, due 1000
        val immediate = ReconnectMachine.onImmediateReconnect(waiting, now = 200L)
        assertEquals(200L, immediate.nextRetryAtMs)
        assertEquals(1, immediate.attempt)
        assertTrue(ReconnectMachine.isDialDue(immediate, 200L))

        val failedAgain = ReconnectMachine.onDialFailed(immediate, now = 200L, jitter = 0.5)
        assertEquals(2, failedAgain.attempt)
        assertEquals(2200L, failedAgain.nextRetryAtMs)
    }

    @Test
    fun `suspended state stops timer and dialling until confirmed`() {
        val waiting = ReconnectMachine.onDialFailed(ReconnectState(), 0L, 0.5)
        val suspended = ReconnectMachine.onInteractionNeeded(waiting, SuspendReason.AUTH)
        assertTrue(suspended.isSuspended)
        assertNull(suspended.nextRetryAtMs)
        assertFalse(suspended.canDial)
        assertEquals(suspended, ReconnectMachine.onDialFailed(suspended, 500L, 0.5).copy(dialing = false))
        assertEquals(suspended, ReconnectMachine.onImmediateReconnect(suspended, 500L))
        assertFalse(ReconnectMachine.isDialDue(suspended, 999_999L))

        val confirmed = ReconnectMachine.onUserConfirmed(suspended, now = 500L)
        assertFalse(confirmed.isSuspended)
        assertEquals(500L, confirmed.nextRetryAtMs)
        assertEquals(waiting.attempt, confirmed.attempt)
        assertTrue(ReconnectMachine.isDialDue(confirmed, 500L))
    }

    @Test
    fun `cancel stops reconnect and resume reopens it`() {
        val waiting = ReconnectMachine.onDialFailed(ReconnectState(), 0L, 0.5)
        val cancelled = ReconnectMachine.onCancel(waiting)
        assertTrue(cancelled.cancelled)
        assertFalse(cancelled.canDial)
        assertNull(cancelled.nextRetryAtMs)
        assertEquals(cancelled, ReconnectMachine.onImmediateReconnect(cancelled, 10L))

        val resumed = ReconnectMachine.onResume(cancelled)
        assertFalse(resumed.cancelled)
        assertTrue(resumed.canDial)
    }

    @Test
    fun `permanent failure stops all retry paths`() {
        val state = ReconnectMachine.onPermanent(ReconnectState(), AuthFailure.RsaSha1Only)
        assertTrue(state.isPermanent)
        assertFalse(state.canDial)
        assertEquals(state, ReconnectMachine.onUserConfirmed(state, 10L))
        assertEquals(state, ReconnectMachine.onImmediateReconnect(state, 10L))
        assertEquals(state.copy(dialing = false), ReconnectMachine.onDialFailed(state, 10L, 0.5))
    }

    @Test
    fun `connected resets attempt and clears suspension`() {
        val waiting = ReconnectMachine.onDialFailed(ReconnectState(), 0L, 0.5)
        val suspended = ReconnectMachine.onInteractionNeeded(waiting, SuspendReason.HOSTKEY)
        val connected = ReconnectMachine.onConnected(suspended)
        assertEquals(0, connected.attempt)
        assertNull(connected.nextRetryAtMs)
        assertFalse(connected.isSuspended)
        assertFalse(connected.dialing)
    }

    @Test
    fun `remaining time never goes negative`() {
        val state = ReconnectState(attempt = 1, nextRetryAtMs = 5_000L)
        assertEquals(2_000L, ReconnectMachine.remainingMs(state, 3_000L))
        assertEquals(0L, ReconnectMachine.remainingMs(state, 9_000L))
    }
}
