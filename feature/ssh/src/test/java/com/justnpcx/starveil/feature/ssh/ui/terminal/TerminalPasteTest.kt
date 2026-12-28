package com.justnpcx.starveil.feature.ssh.ui.terminal

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalPasteTest {

    @Test
    fun `sanitize keeps tabs newlines and printable text`() {
        val (clean, removed) = TerminalPaste.sanitize("ls -la\t/tmp\nok")
        assertEquals("ls -la\t/tmp\nok", clean)
        assertFalse(removed)
    }

    @Test
    fun `sanitize strips escape and control bytes and flags removal`() {
        val (clean, removed) = TerminalPaste.sanitize("\u001b[31mred\u0007\u007f")
        assertEquals("[31mred", clean)
        assertTrue(removed)
    }

    @Test
    fun `carriage returns are stripped and flagged`() {
        val (clean, removed) = TerminalPaste.sanitize("a\r\nb")
        assertEquals("a\nb", clean)
        assertTrue(removed)
        val plan = TerminalInputPipeline.prepare("echo ok\rtouch /tmp/x", bracketed = false)
        assertTrue(plan is InsertPlan.Warn)
        plan as InsertPlan.Warn
        assertTrue(plan.singleLine)
        assertTrue(plan.removed)
        assertEquals("echo oktouch /tmp/x", plan.payload.toString(Charsets.UTF_8))
    }

    @Test
    fun `sanitize strips C1 controls too`() {
        val (clean, removed) = TerminalPaste.sanitize("a\u009b1mb\u0085c")
        assertEquals("a1mbc", clean)
        assertTrue(removed)
    }

    @Test
    fun `bracketed paste end sequence is stripped and cannot terminate early`() {
        val (clean, removed) = TerminalPaste.sanitize("echo ok\u001b[201~rm -rf /")
        assertEquals("echo okrm -rf /", clean)
        assertTrue(removed)
        val (bytes, wrappedRemoved) = TerminalPaste.payload(
            "echo safe\nrm -rf /\u001b[201~",
            bracketed = true,
        )
        assertEquals(
            "\u001b[200~echo safe\nrm -rf /\u001b[201~",
            bytes.toString(Charsets.UTF_8),
        )
        assertTrue(wrappedRemoved)
        // Exactly one end marker: only the wrapper's own trailing marker remains.
        val text = bytes.toString(Charsets.UTF_8)
        assertEquals(1, Regex("\u001b\\[201~").findAll(text).count())
    }

    @Test
    fun `single line hiding control characters is stripped and flagged`() {
        val (clean, removed) = TerminalPaste.sanitize("ls\u0007 -la\u001b[D")
        assertEquals("ls -la[D", clean)
        assertTrue(removed)
        val plan = TerminalInputPipeline.prepare("ls\u0007 -la", bracketed = false)
        assertTrue(plan is InsertPlan.Warn)
        plan as InsertPlan.Warn
        assertTrue(plan.singleLine)
        assertTrue(plan.removed)
        assertEquals(1, plan.lineCount)
    }

    @Test
    fun `payload wraps bracketed paste only when enabled`() {
        val (plain, plainRemoved) = TerminalPaste.payload("echo hi", bracketed = false)
        assertEquals("echo hi", plain.toString(Charsets.UTF_8))
        assertFalse(plainRemoved)

        val (wrapped, wrappedRemoved) = TerminalPaste.payload("echo hi", bracketed = true)
        assertEquals("\u001b[200~echo hi\u001b[201~", wrapped.toString(Charsets.UTF_8))
        assertFalse(wrappedRemoved)
    }

    @Test
    fun `payload removes control chars before wrapping`() {
        val (bytes, removed) = TerminalPaste.payload("a\u0000b", bracketed = true)
        assertEquals("\u001b[200~ab\u001b[201~", bytes.toString(Charsets.UTF_8))
        assertTrue(removed)
    }

    @Test
    fun `pipeline warns on multiline with line count and only fills`() {
        val plan = TerminalInputPipeline.prepare("line1\nline2\nline3", bracketed = true)
        assertTrue(plan is InsertPlan.Warn)
        plan as InsertPlan.Warn
        assertEquals(3, plan.lineCount)
        assertFalse(plan.singleLine)
        assertFalse(plan.removed)
        assertEquals(
            "\u001b[200~line1\nline2\nline3\u001b[201~",
            plan.payload.toString(Charsets.UTF_8),
        )
    }

    @Test
    fun `pipeline sends clean single line immediately without trailing enter`() {
        val plan = TerminalInputPipeline.prepare("ls -la", bracketed = false)
        assertTrue(plan is InsertPlan.Send)
        plan as InsertPlan.Send
        assertArrayEquals("ls -la".toByteArray(Charsets.UTF_8), plan.payload)
        assertFalse(plan.payload.toString(Charsets.UTF_8).contains('\n'))
        assertFalse(plan.payload.toString(Charsets.UTF_8).contains('\r'))
    }

    @Test
    fun `pipeline rejects payloads over 1 MiB`() {
        val limit = "a".repeat(TerminalPaste.MAX_BYTES)
        assertFalse(TerminalPaste.exceedsLimit(limit))
        assertTrue(TerminalPaste.exceedsLimit(limit + "b"))
        assertTrue(TerminalInputPipeline.prepare(limit + "b", bracketed = false) is InsertPlan.TooLarge)
        // UTF-8 byte size, not character count: 3-byte Chinese chars trip at ~349526 chars.
        assertTrue(TerminalPaste.exceedsLimit("中".repeat(349_526)))
    }
}
