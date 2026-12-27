package com.justnpcx.starveil.feature.ssh.connect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [B-7] tmux/screen/none policy, session names, quoting, attach/end commands, probe cache. */
class TmuxPolicyTest {

    @Test
    fun `session name whitelist and sanitisation`() {
        assertTrue(MultiplexerPolicy.isValidSessionName("starveil-2"))
        assertFalse(MultiplexerPolicy.isValidSessionName("bad name"))
        assertFalse(MultiplexerPolicy.isValidSessionName("bad;rm -rf /"))
        assertFalse(MultiplexerPolicy.isValidSessionName(""))
        assertFalse(MultiplexerPolicy.isValidSessionName("a".repeat(33)))

        assertEquals("starveil", MultiplexerPolicy.sanitizeSessionName("  "))
        assertEquals("my_sess-1", MultiplexerPolicy.sanitizeSessionName("my sess-1"))
        assertEquals(32, MultiplexerPolicy.sanitizeSessionName("x".repeat(50)).length)
    }

    @Test
    fun `session name suffix increments and truncates base to stay within 32`() {
        assertEquals("starveil", MultiplexerPolicy.sessionNameFor("starveil", 0))
        assertEquals("starveil-2", MultiplexerPolicy.sessionNameFor("starveil", 1))
        assertEquals("starveil-3", MultiplexerPolicy.sessionNameFor("starveil", 2))
        val longBase = "a".repeat(40)
        val second = MultiplexerPolicy.sessionNameFor(longBase, 1)
        assertEquals(32, second.length)
        assertTrue(second.endsWith("-2"))
    }

    @Test
    fun `shell quote escapes single quotes`() {
        assertEquals("'starveil'", MultiplexerPolicy.shellQuote("starveil"))
        assertEquals("'a'\\''b'", MultiplexerPolicy.shellQuote("a'b"))
    }

    @Test
    fun `attach commands cover tmux normal exclusive screen and none`() {
        assertEquals(
            "tmux new-session -A -s 'starveil'",
            MultiplexerPolicy.attachCommand(Multiplexer.TMUX, "starveil", exclusive = false),
        )
        assertEquals(
            "tmux new-session -A -d -s 'starveil' \\; attach-session -d -t 'starveil'",
            MultiplexerPolicy.attachCommand(Multiplexer.TMUX, "starveil", exclusive = true),
        )
        assertEquals(
            "screen -d -R 'starveil'",
            MultiplexerPolicy.attachCommand(Multiplexer.SCREEN, "starveil", exclusive = false),
        )
        assertNull(MultiplexerPolicy.attachCommand(Multiplexer.NONE, "starveil", exclusive = false))
    }

    @Test
    fun `end session has three distinct semantics`() {
        assertEquals(
            MultiplexerPolicy.EndAction.KillTmux("tmux kill-session -t 'starveil'"),
            MultiplexerPolicy.endAction(Multiplexer.TMUX, "starveil"),
        )
        assertEquals(
            MultiplexerPolicy.EndAction.ScreenQuit("screen -S 'starveil' -X quit"),
            MultiplexerPolicy.endAction(Multiplexer.SCREEN, "starveil"),
        )
        assertEquals(
            MultiplexerPolicy.EndAction.DisconnectOnly,
            MultiplexerPolicy.endAction(Multiplexer.NONE, "starveil"),
        )
    }

    @Test
    fun `probe output parsing treats blank as not found and any path as tmux`() {
        assertNull(MultiplexerPolicy.parseProbeOutput(""))
        assertNull(MultiplexerPolicy.parseProbeOutput("  \n"))
        assertEquals(Multiplexer.TMUX, MultiplexerPolicy.parseProbeOutput("/usr/bin/tmux\n"))
    }

    @Test
    fun `probe commands and timeout are pinned`() {
        assertEquals(5_000L, MultiplexerPolicy.PROBE_TIMEOUT_MS)
        assertEquals("command -v tmux", MultiplexerPolicy.PROBE_TMUX_COMMAND)
        assertEquals("command -v screen", MultiplexerPolicy.PROBE_SCREEN_COMMAND)
        assertEquals("loginctl enable-linger <user>", MultiplexerPolicy.LINGER_HINT)
    }

    @Test
    fun `probe cache stores per host and can be cleared for re-probe`() {
        val cache = MultiplexerProbeCache()
        cache.put("h1", ProbeResult.Detected(Multiplexer.TMUX, 100L))
        cache.put("h2", ProbeResult.Failed("timeout", 200L))
        assertEquals(Multiplexer.TMUX, (cache.get("h1") as ProbeResult.Detected).multiplexer)
        assertEquals("timeout", (cache.get("h2") as ProbeResult.Failed).reason)
        cache.clear("h1")
        assertNull(cache.get("h1"))
        cache.clearAll()
        assertNull(cache.get("h2"))
    }
}
