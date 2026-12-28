package com.justnpcx.starveil.feature.ssh.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Osc52PolicyTest {
    private var now = 1_000_000L
    private val policy = Osc52Policy(clock = { now })

    @Test
    fun `default off silently drops writes`() {
        assertEquals(Osc52Decision.IgnoredDisabled, policy.evaluate(false, "hello"))
        assertEquals(Osc52Decision.IgnoredDisabled, policy.evaluate(false, "x".repeat(100_000)))
    }

    @Test
    fun `read requests are always refused`() {
        assertEquals(Osc52Decision.IgnoredReadRequest, policy.evaluate(true, "?"))
        assertEquals(Osc52Decision.IgnoredReadRequest, policy.evaluate(false, "?"))
    }

    @Test
    fun `enabled writes pass through and announce`() {
        assertEquals(Osc52Decision.Write("hello"), policy.evaluate(true, "hello"))
    }

    @Test
    fun `single write over 64 KiB is dropped and only notifies once`() {
        val big = "a".repeat(64 * 1024 + 1)
        val first = policy.evaluate(true, big)
        assertTrue(first is Osc52Decision.Dropped)
        assertTrue((first as Osc52Decision.Dropped).notify)
        val second = policy.evaluate(true, big)
        assertTrue(second is Osc52Decision.Dropped)
        assertFalse((second as Osc52Decision.Dropped).notify)
        // Exactly 64 KiB is allowed.
        assertEquals(Osc52Decision.Write("a".repeat(64 * 1024)), policy.evaluate(true, "a".repeat(64 * 1024)))
    }

    @Test
    fun `at most ten writes per rolling 60 seconds and one drop notice per window`() {
        repeat(10) { i ->
            assertEquals(Osc52Decision.Write("w$i"), policy.evaluate(true, "w$i"))
        }
        val dropped1 = policy.evaluate(true, "w10")
        assertTrue(dropped1 is Osc52Decision.Dropped)
        assertTrue((dropped1 as Osc52Decision.Dropped).notify)
        val dropped2 = policy.evaluate(true, "w11")
        assertTrue(dropped2 is Osc52Decision.Dropped)
        assertFalse((dropped2 as Osc52Decision.Dropped).notify)

        now += 59_999
        val dropped3 = policy.evaluate(true, "w12")
        assertTrue(dropped3 is Osc52Decision.Dropped)
        assertFalse((dropped3 as Osc52Decision.Dropped).notify)

        now += 1
        // Window slides: the first ten writes expired, so a new write is accepted.
        assertEquals(Osc52Decision.Write("w13"), policy.evaluate(true, "w13"))
        // And a later drop may notify again.
        repeat(9) { i -> assertTrue(policy.evaluate(true, "n$i") is Osc52Decision.Write) }
        val dropped4 = policy.evaluate(true, "overflow")
        assertTrue(dropped4 is Osc52Decision.Dropped)
        assertTrue((dropped4 as Osc52Decision.Dropped).notify)
    }
}
