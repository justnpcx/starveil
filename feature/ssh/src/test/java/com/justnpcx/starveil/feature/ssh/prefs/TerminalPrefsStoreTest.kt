package com.justnpcx.starveil.feature.ssh.prefs

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TerminalPrefsStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `defaults follow the design law`() = runBlocking {
        val store = TerminalPrefsStore(File(tmp.root, "terminal.preferences_pb"))
        val prefs = store.read()
        assertNull(prefs.fontSizeDp)
        assertEquals("jetbrains-mono", prefs.fontFamily)
        assertEquals("dark", prefs.colorScheme)
        assertEquals("standard", prefs.keybarPreset)
        assertTrue(prefs.keybarCtrlB)
        assertTrue(prefs.keybarAlt)
        assertEquals("zh", prefs.inputMode)
    }

    @Test
    fun `write and read round trip every key`() = runBlocking {
        val file = File(tmp.root, "roundtrip.preferences_pb")
        val store = TerminalPrefsStore(file)
        val expected = TerminalPrefsStore.TerminalPrefs(
            fontSizeDp = 14.5,
            fontFamily = "jetbrains-mono",
            colorScheme = "pureblack",
            keybarPreset = "tmux",
            keybarCtrlB = false,
            keybarAlt = true,
            inputMode = "raw",
        )
        store.write(expected)
        assertEquals(expected, store.read())
    }

    @Test
    fun `null font size clears a previous override`() = runBlocking {
        val file = File(tmp.root, "clear.preferences_pb")
        val store = TerminalPrefsStore(file)
        store.write(TerminalPrefsStore.TerminalPrefs(fontSizeDp = 15.0))
        store.write(TerminalPrefsStore.TerminalPrefs(fontSizeDp = null))
        assertNull(store.read().fontSizeDp)
    }

    @Test
    fun `unknown preset or input mode is rejected`() = runBlocking {
        val store = TerminalPrefsStore(File(tmp.root, "invalid.preferences_pb"))
        try {
            store.write(TerminalPrefsStore.TerminalPrefs(keybarPreset = "huge"))
            throw AssertionError("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // ok
        }
        try {
            store.write(TerminalPrefsStore.TerminalPrefs(inputMode = "pinyin"))
            throw AssertionError("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // ok
        }
    }

    @Test
    fun `registry keys are the seven synced terminal keys`() {
        assertEquals(
            setOf(
                "term_font_size_dp",
                "term_font_family",
                "term_color_scheme",
                "keybar_preset",
                "keybar_ctrl_b",
                "keybar_alt",
                "input_mode",
            ),
            TerminalPrefsStore.REGISTRY_KEYS,
        )
    }
}
