package com.justnpcx.starveil.core.data.diagnostics.doctor

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FixRunnerTest {

    private val restart = Remedy("restart-core", "Restart", RemedyKind.AUTO, settleMs = 3_000)
    private val system = Remedy("open-date", "Date", RemedyKind.SYSTEM, RemedyReach.SYSTEM)
    private val manual = Remedy("advice", "Advice", RemedyKind.MANUAL)

    @Test
    fun `only automatic steps run`() = runBlocking {
        val applied = mutableListOf<String>()
        val outcome = FixRunner(
            executor = { remedy ->
                applied += remedy.id
                true
            },
            verify = { true },
        ).run(listOf(restart, system, manual))

        assertEquals(listOf("restart-core"), applied)
        assertEquals(1, outcome.applied)
        assertTrue(outcome.verified)
    }

    @Test
    fun `each step waits its own settle time`() = runBlocking {
        val slept = mutableListOf<Long>()
        FixRunner(
            executor = { true },
            verify = { true },
            sleep = { slept += it },
        ).run(listOf(restart))
        assertEquals(listOf(3_000L), slept)
    }

    @Test
    fun `a rejected step is not counted but the plan continues`() = runBlocking {
        val outcome = FixRunner(
            executor = { remedy -> remedy.id == "restart-core" },
            verify = { true },
        ).run(
            listOf(
                Remedy("unknown", "Unknown", RemedyKind.AUTO),
                restart,
            ),
        )
        assertEquals(1, outcome.applied)
    }

    @Test
    fun `verification runs once, after the plan`() = runBlocking {
        var verifications = 0
        val outcome = FixRunner(
            executor = { true },
            verify = {
                verifications += 1
                false
            },
        ).run(listOf(restart, Remedy("second", "Second", RemedyKind.AUTO)))

        assertEquals(1, verifications)
        assertEquals(2, outcome.applied)
        assertFalse(outcome.verified)
    }

    @Test
    fun `an empty plan applies nothing and does not claim a verification`() = runBlocking {
        var verifications = 0
        val outcome = FixRunner(
            executor = { true },
            verify = {
                verifications += 1
                true
            },
        ).run(emptyList())
        assertEquals(0, outcome.applied)
        assertFalse(outcome.verified)
        assertEquals(0, verifications)
    }

    /**
     * A restart that failed leaves no tunnel. The probe would then measure the
     * phone's direct connection and succeed, which is the false "verified" this
     * guard exists to prevent.
     */
    @Test
    fun `a plan is not verified without a tunnel`() = runBlocking {
        var verifications = 0
        val outcome = FixRunner(
            executor = { true },
            verify = {
                verifications += 1
                true
            },
            tunnelUp = { false },
        ).run(listOf(restart))
        assertEquals(1, outcome.applied)
        assertFalse(outcome.verified)
        assertEquals(0, verifications)
    }
}
