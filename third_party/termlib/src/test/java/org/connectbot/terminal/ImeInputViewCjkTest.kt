package org.connectbot.terminal

import android.content.Context
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.ui.input.key.KeyEvent as ComposeKeyEvent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * CJK / emoji / combining-mark IME commit regressions (B-1).
 *
 * IME commits are delivered to compose mode one DEL per character. Counting
 * UTF-16 units instead of code points/grapheme clusters sent an extra DEL for
 * surrogate pairs and combining sequences; once the compose buffer was empty
 * that DEL fell through to the shell and deleted a remote character.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class)
class ImeInputViewCjkTest {

    private class RecordingEmulator : NoopTerminalEmulator() {
        val codepoints = mutableListOf<Int>()
        val keys = mutableListOf<Int>()
        override fun dispatchKey(modifiers: Int, key: Int) {
            keys += key
        }
        override fun dispatchCharacter(modifiers: Int, codepoint: Int) {
            codepoints += codepoint
        }
    }

    private class Harness {
        val emulator = RecordingEmulator()
        val compose = ComposeMode()
        val handler = KeyboardHandler(emulator).also { it.composeMode = compose }
        val view: ImeInputView
        val connection: InputConnection

        init {
            compose.activate()
            val context = ApplicationProvider.getApplicationContext<Context>()
            view = ImeInputView(context, handler)
            view.isComposeModeActive = true
            // Mirror Terminal.kt's listener wiring: every dispatched key resets
            // the IME buffer and is handled by KeyboardHandler.
            view.setOnKeyListener { _, _, event ->
                if (event.action == KeyEvent.ACTION_DOWN) {
                    view.resetImeBuffer()
                }
                handler.onKeyEvent(ComposeKeyEvent(event))
            }
            connection = view.onCreateInputConnection(EditorInfo())
        }
    }

    @Test
    fun `cjk commit after pinyin sends both codepoints and no stray backspace`() {
        val h = Harness()
        h.connection.setComposingText("nihao", 1)
        assertEquals("nihao", h.compose.buffer)

        h.connection.commitText("你好", 1)

        assertEquals(listOf(0x4F60, 0x597D), h.emulator.codepoints)
        assertTrue("no DEL may reach the shell: ${h.emulator.keys}", h.emulator.keys.isEmpty())
        assertEquals("", h.compose.buffer)
    }

    @Test
    fun `emoji commit deletes one cluster and sends no extra backspace`() {
        val h = Harness()
        h.connection.setComposingText("\uD83D\uDE00", 1)
        assertEquals("\uD83D\uDE00", h.compose.buffer)

        h.connection.commitText("\uD83D\uDE00", 1)

        assertEquals(listOf(0x1F600), h.emulator.codepoints)
        assertTrue("no DEL may reach the shell: ${h.emulator.keys}", h.emulator.keys.isEmpty())
        assertEquals("", h.compose.buffer)
    }

    @Test
    fun `decomposed accent commit deletes one cluster and sends no extra backspace`() {
        val h = Harness()
        val decomposed = "e\u0301"
        h.connection.setComposingText(decomposed, 1)
        assertEquals("\u00E9", h.compose.buffer)

        h.connection.commitText(decomposed, 1)

        assertEquals(listOf(0x00E9), h.emulator.codepoints)
        assertTrue("no DEL may reach the shell: ${h.emulator.keys}", h.emulator.keys.isEmpty())
        assertEquals("", h.compose.buffer)
    }

    @Test
    fun `clearing an emoji composition sends exactly one backspace`() {
        val h = Harness()
        h.connection.setComposingText("\uD83D\uDE00", 1)
        h.connection.setComposingText("", 1)

        assertEquals("", h.compose.buffer)
        assertTrue("no DEL may reach the shell: ${h.emulator.keys}", h.emulator.keys.isEmpty())
    }

    @Test
    fun `compose backspace removes trailing combining marks with their base`() {
        val c = ComposeMode()
        c.activate()
        c.appendText("e\u0301")
        c.deleteLastChar()
        assertEquals("", c.buffer)

        c.appendText("a\u0301b")
        c.deleteLastChar()
        assertEquals("a\u0301", c.buffer)
        c.deleteLastChar()
        assertEquals("", c.buffer)
    }
}
