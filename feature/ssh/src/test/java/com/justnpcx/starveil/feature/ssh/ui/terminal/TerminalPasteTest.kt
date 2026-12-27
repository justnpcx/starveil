package com.justnpcx.starveil.feature.ssh.ui.terminal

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
    fun `carriage returns are dropped silently`() {
        val (clean, removed) = TerminalPaste.sanitize("a\r\nb")
        assertEquals("a\nb", clean)
        assertFalse(removed)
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
}
