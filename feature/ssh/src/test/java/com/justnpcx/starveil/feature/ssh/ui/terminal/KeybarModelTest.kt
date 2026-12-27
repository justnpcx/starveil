package com.justnpcx.starveil.feature.ssh.ui.terminal

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeybarModelTest {

    // ---- Geometry / paging math (C-3) ----

    @Test
    fun `keybar geometry matches design law at all required widths`() {
        val at320 = KeybarMath.metrics(keyCount = 20, screenWidthDp = 320f)
        assertEquals(127f, at320.middleWidth, 0.001f)
        assertEquals(3, at320.pageSize)
        assertEquals(108f, at320.onePageWidth, 0.001f)
        assertEquals(16f, at320.peekWidth, 0.001f)

        val at360 = KeybarMath.metrics(keyCount = 20, screenWidthDp = 360f)
        assertEquals(167f, at360.middleWidth, 0.001f)
        assertEquals(4, at360.pageSize)
        assertEquals(145f, at360.onePageWidth, 0.001f)
        assertEquals(19f, at360.peekWidth, 0.001f)

        val at390 = KeybarMath.metrics(keyCount = 20, screenWidthDp = 390f)
        assertEquals(197f, at390.middleWidth, 0.001f)
        assertEquals(4, at390.pageSize)
        assertEquals(49f, at390.peekWidth, 0.001f)

        val at412 = KeybarMath.metrics(keyCount = 20, screenWidthDp = 412f)
        assertEquals(219f, at412.middleWidth, 0.001f)
        assertEquals(5, at412.pageSize)
        assertEquals(34f, at412.peekWidth, 0.001f)

        val landscape = KeybarMath.metrics(keyCount = 20, screenWidthDp = 780f)
        assertEquals(587f, landscape.middleWidth, 0.001f)
        assertEquals(15, landscape.pageSize)
        assertEquals(552f, landscape.onePageWidth, 0.001f)
        assertEquals(32f, landscape.peekWidth, 0.001f)
        assertEquals(2, landscape.pageCount)
    }

    @Test
    fun `peek stays within the sixteen to fifty two dp window across widths`() {
        for (width in 320..800) {
            val metrics = KeybarMath.metrics(keyCount = 25, screenWidthDp = width.toFloat())
            assertTrue(
                "width=$width peek=${metrics.peekWidth}",
                metrics.peekWidth in 16f..52f,
            )
        }
    }

    @Test
    fun `page size never drops below three`() {
        assertEquals(3, KeybarMath.pageSize(0f))
        assertEquals(3, KeybarMath.pageSize(100f))
    }

    @Test
    fun `minimal both switches five keys pages in two at 320 and one at 412`() {
        val keys = KeybarPresets.middleKeyIds(KeybarPreset.MINIMAL, ctrlB = true, alt = true)
        assertEquals(5, keys.size)

        val narrow = KeybarMath.metrics(keys.size, 320f)
        assertTrue(narrow.paged)
        assertEquals(2, narrow.pageCount)
        assertEquals(listOf(0f, 74f), KeybarMath.pageOffsets(keys.size, narrow))

        val wide = KeybarMath.metrics(keys.size, 412f)
        assertFalse(wide.paged)
        assertEquals(1, wide.pageCount)
        assertEquals(listOf(0f), KeybarMath.pageOffsets(keys.size, wide))
    }

    @Test
    fun `minimal both off three keys never pages`() {
        val keys = KeybarPresets.middleKeyIds(KeybarPreset.MINIMAL, ctrlB = false, alt = false)
        assertEquals(3, keys.size)
        val metrics = KeybarMath.metrics(keys.size, 320f)
        assertFalse(metrics.paged)
        assertEquals(1, metrics.pageCount)
        assertEquals(listOf(0f), KeybarMath.pageOffsets(keys.size, metrics))
    }

    @Test
    fun `page offsets snap the last page to the left edge`() {
        val keys = KeybarPresets.middleKeyIds(KeybarPreset.TMUX, ctrlB = true, alt = true)
        assertEquals(20, keys.size)
        val metrics = KeybarMath.metrics(keys.size, 360f)
        assertEquals(4, metrics.pageSize)
        assertEquals(5, metrics.pageCount)
        val offsets = KeybarMath.pageOffsets(keys.size, metrics)
        assertEquals(listOf(0f, 148f, 296f, 444f, 592f), offsets)
        assertEquals(0, KeybarMath.nearestPage(10f, offsets))
        assertEquals(2, KeybarMath.nearestPage(300f, offsets))
        assertEquals(4, KeybarMath.nearestPage(1000f, offsets))
    }

    @Test
    fun `page for key index maps a key to its page`() {
        assertEquals(0, KeybarMath.pageForKeyIndex(0, 4))
        assertEquals(0, KeybarMath.pageForKeyIndex(3, 4))
        assertEquals(1, KeybarMath.pageForKeyIndex(4, 4))
        assertEquals(4, KeybarMath.pageForKeyIndex(19, 4))
    }

    // ---- Presets and switches (C-3) ----

    @Test
    fun `tmux both switches match the full required order`() {
        assertEquals(
            listOf(
                KeyId.CTRL_B, KeyId.ALT, KeyId.TAB, KeyId.LEFT, KeyId.RIGHT,
                KeyId.CTRL_A, KeyId.CTRL_E, KeyId.CTRL_R, KeyId.CTRL_L,
                KeyId.HOME, KeyId.END, KeyId.PGUP, KeyId.PGDN,
                KeyId.CTRL_U, KeyId.CTRL_W, KeyId.CTRL_K,
                KeyId.PIPE, KeyId.TILDE, KeyId.CTRL_D, KeyId.CTRL_Z,
            ),
            KeybarPresets.middleKeyIds(KeybarPreset.TMUX, ctrlB = true, alt = true),
        )
    }

    @Test
    fun `tmux with ctrl b off and alt on puts ALT first`() {
        val keys = KeybarPresets.middleKeyIds(KeybarPreset.TMUX, ctrlB = false, alt = true)
        assertEquals(KeyId.ALT, keys.first())
        assertEquals(19, keys.size)
        assertEquals(KeyId.TAB, keys[1])
    }

    @Test
    fun `tmux ctrl b on alt off starts with ctrl b`() {
        val keys = KeybarPresets.middleKeyIds(KeybarPreset.TMUX, ctrlB = true, alt = false)
        assertEquals(KeyId.CTRL_B, keys.first())
        assertEquals(19, keys.size)
    }

    @Test
    fun `standard base has eighteen keys and switches add two`() {
        val base = KeybarPresets.middleKeyIds(KeybarPreset.STANDARD, ctrlB = false, alt = false)
        assertEquals(18, base.size)
        assertEquals(KeyId.TAB, base.first())
        assertEquals(KeyId.TILDE, base.last())

        val ctrlOnly = KeybarPresets.middleKeyIds(KeybarPreset.STANDARD, ctrlB = true, alt = false)
        assertEquals(19, ctrlOnly.size)
        assertEquals(KeyId.CTRL_B, ctrlOnly[3])

        val altOnly = KeybarPresets.middleKeyIds(KeybarPreset.STANDARD, ctrlB = false, alt = true)
        assertEquals(19, altOnly.size)
        assertEquals(KeyId.ALT, altOnly[5])

        val both = KeybarPresets.middleKeyIds(KeybarPreset.STANDARD, ctrlB = true, alt = true)
        assertEquals(20, both.size)
        assertEquals(KeyId.CTRL_B, both[3])
        assertEquals(KeyId.ALT, both[6])
    }

    @Test
    fun `minimal presets follow insert rules`() {
        assertEquals(
            listOf(KeyId.TAB, KeyId.LEFT, KeyId.RIGHT),
            KeybarPresets.middleKeyIds(KeybarPreset.MINIMAL, ctrlB = false, alt = false),
        )
        assertEquals(
            listOf(KeyId.TAB, KeyId.LEFT, KeyId.RIGHT, KeyId.CTRL_B),
            KeybarPresets.middleKeyIds(KeybarPreset.MINIMAL, ctrlB = true, alt = false),
        )
        assertEquals(
            listOf(KeyId.TAB, KeyId.LEFT, KeyId.RIGHT, KeyId.ALT),
            KeybarPresets.middleKeyIds(KeybarPreset.MINIMAL, ctrlB = false, alt = true),
        )
        assertEquals(
            listOf(KeyId.TAB, KeyId.LEFT, KeyId.RIGHT, KeyId.CTRL_B, KeyId.ALT),
            KeybarPresets.middleKeyIds(KeybarPreset.MINIMAL, ctrlB = true, alt = true),
        )
    }

    @Test
    fun `preset id falls back to standard`() {
        assertEquals(KeybarPreset.STANDARD, KeybarPreset.fromId("standard"))
        assertEquals(KeybarPreset.TMUX, KeybarPreset.fromId("tmux"))
        assertEquals(KeybarPreset.MINIMAL, KeybarPreset.fromId("minimal"))
        assertEquals(KeybarPreset.STANDARD, KeybarPreset.fromId("unknown"))
    }

    @Test
    fun `anchor moves to the next surviving key when the anchored one is removed`() {
        val old = KeybarPresets.middleKeyIds(KeybarPreset.TMUX, ctrlB = true, alt = true)
        val new = KeybarPresets.middleKeyIds(KeybarPreset.TMUX, ctrlB = true, alt = false)
        assertEquals(KeyId.TAB, KeybarPresets.anchorAfterChange(old, new, KeyId.ALT))
        assertEquals(KeyId.CTRL_B, KeybarPresets.anchorAfterChange(old, new, KeyId.CTRL_B))
        assertEquals(KeyId.CTRL_B, KeybarPresets.anchorAfterChange(old, new, null))
        assertEquals(KeyId.CTRL_B, KeybarPresets.anchorAfterChange(emptyList(), new, KeyId.ESC))
    }

    @Test
    fun `catalogue exposes the required second keys and repeat flags`() {
        assertEquals(KeyId.CTRL_B, KeyCatalog.def(KeyId.CTRL).second)
        assertEquals(KeyId.HOME, KeyCatalog.def(KeyId.LEFT).second)
        assertEquals(KeyId.END, KeyCatalog.def(KeyId.RIGHT).second)
        assertEquals(KeyId.PGUP, KeyCatalog.def(KeyId.UP).second)
        assertEquals(KeyId.PGDN, KeyCatalog.def(KeyId.DOWN).second)
        assertEquals(KeyId.SHIFT_TAB, KeyCatalog.def(KeyId.TAB).second)
        assertTrue(KeyCatalog.def(KeyId.LEFT).repeatable)
        assertTrue(KeyCatalog.def(KeyId.DOWN).repeatable)
        assertFalse(KeyCatalog.def(KeyId.ESC).repeatable)
        assertFalse(KeyCatalog.def(KeyId.TAB).repeatable)
        assertFalse(KeyCatalog.def(KeyId.CTRL_C).repeatable)
        assertEquals(KeyAccent.DANGER, KeyCatalog.def(KeyId.CTRL_C).accent)
        assertEquals(3, KeyCatalog.leftFixed.size)
        assertEquals(2, KeyCatalog.rightFixed.size)
    }

    // ---- Modifier state (C-3) ----

    @Test
    fun `ctrl cycles off armed off on tap and locked turns off on tap`() {
        var state = ModifierState()
        state = state.tapCtrl()
        assertEquals(CtrlState.ARMED, state.ctrl)
        state = state.tapCtrl()
        assertEquals(CtrlState.OFF, state.ctrl)
        state = state.longPressCtrl()
        assertEquals(CtrlState.LOCKED, state.ctrl)
        state = state.tapCtrl()
        assertEquals(CtrlState.OFF, state.ctrl)
    }

    @Test
    fun `long press from armed locks`() {
        val state = ModifierState().tapCtrl().longPressCtrl()
        assertEquals(CtrlState.LOCKED, state.ctrl)
    }

    @Test
    fun `consuming a key clears armed but keeps locked`() {
        val armed = ModifierState().tapCtrl().tapAlt()
        val afterArmed = armed.afterKeyConsumed()
        assertEquals(CtrlState.OFF, afterArmed.ctrl)
        assertEquals(AltState.OFF, afterArmed.alt)

        val locked = ModifierState().longPressCtrl().tapAlt().afterKeyConsumed()
        assertEquals(CtrlState.LOCKED, locked.ctrl)
        assertEquals(AltState.OFF, locked.alt)
    }

    @Test
    fun `clear one shot keeps a lock`() {
        assertEquals(CtrlState.OFF, ModifierState().tapCtrl().tapAlt().clearOneShot().ctrl)
        assertEquals(AltState.OFF, ModifierState().tapAlt().clearOneShot().alt)
        assertEquals(CtrlState.LOCKED, ModifierState().longPressCtrl().clearOneShot().ctrl)
    }

    // ---- Key bytes (C-3) ----

    @Test
    fun `fixed key byte sequences match xterm defaults`() {
        assertArrayEquals(byteArrayOf(0x1b), KeyBytes.bytesFor(KeyId.ESC))
        assertArrayEquals(byteArrayOf(0x03), KeyBytes.bytesFor(KeyId.CTRL_C))
        assertArrayEquals(byteArrayOf(0x09), KeyBytes.bytesFor(KeyId.TAB))
        assertArrayEquals("\u001b[Z".toByteArray(), KeyBytes.bytesFor(KeyId.SHIFT_TAB))
        assertArrayEquals("\u001b[D".toByteArray(), KeyBytes.bytesFor(KeyId.LEFT))
        assertArrayEquals("\u001b[C".toByteArray(), KeyBytes.bytesFor(KeyId.RIGHT))
        assertArrayEquals("\u001b[A".toByteArray(), KeyBytes.bytesFor(KeyId.UP))
        assertArrayEquals("\u001b[B".toByteArray(), KeyBytes.bytesFor(KeyId.DOWN))
        assertArrayEquals("\u001b[H".toByteArray(), KeyBytes.bytesFor(KeyId.HOME))
        assertArrayEquals("\u001b[F".toByteArray(), KeyBytes.bytesFor(KeyId.END))
        assertArrayEquals("\u001b[5~".toByteArray(), KeyBytes.bytesFor(KeyId.PGUP))
        assertArrayEquals("\u001b[6~".toByteArray(), KeyBytes.bytesFor(KeyId.PGDN))
        assertArrayEquals(byteArrayOf(0x02), KeyBytes.bytesFor(KeyId.CTRL_B))
        assertArrayEquals(byteArrayOf(0x0b), KeyBytes.bytesFor(KeyId.CTRL_K))
        assertArrayEquals(byteArrayOf(0x1a), KeyBytes.bytesFor(KeyId.CTRL_Z))
        assertArrayEquals(byteArrayOf(0x7c), KeyBytes.bytesFor(KeyId.PIPE))
        assertArrayEquals(byteArrayOf(0x7e), KeyBytes.bytesFor(KeyId.TILDE))
    }

    @Test
    fun `modifier keys produce no bytes`() {
        val state = ModifierState().tapCtrl().tapAlt()
        val (bytes, next) = KeyBytes.encodeKey(KeyId.CTRL, state)
        assertTrue(bytes.isEmpty())
        assertEquals(state, next)
        val (altBytes, altNext) = KeyBytes.encodeKey(KeyId.ALT, state)
        assertTrue(altBytes.isEmpty())
        assertEquals(state, altNext)
    }

    @Test
    fun `ctrl armed rewrites arrows and clears after one key`() {
        val state = ModifierState().tapCtrl()
        val (bytes, next) = KeyBytes.encodeKey(KeyId.LEFT, state)
        assertArrayEquals("\u001b[1;5D".toByteArray(), bytes)
        assertEquals(CtrlState.OFF, next.ctrl)
        val (second, _) = KeyBytes.encodeKey(KeyId.LEFT, next)
        assertArrayEquals("\u001b[D".toByteArray(), second)
    }

    @Test
    fun `ctrl locked applies to every key`() {
        val state = ModifierState().longPressCtrl()
        val (first, next) = KeyBytes.encodeKey(KeyId.UP, state)
        assertArrayEquals("\u001b[1;5A".toByteArray(), first)
        assertEquals(CtrlState.LOCKED, next.ctrl)
        val (second, _) = KeyBytes.encodeKey(KeyId.UP, next)
        assertArrayEquals("\u001b[1;5A".toByteArray(), second)
    }

    @Test
    fun `alt prefixes escape once`() {
        val state = ModifierState().tapAlt()
        val (first, next) = KeyBytes.encodeKey(KeyId.PIPE, state)
        assertArrayEquals(byteArrayOf(0x1b, 0x7c), first)
        assertEquals(AltState.OFF, next.alt)
        val (second, _) = KeyBytes.encodeKey(KeyId.PIPE, next)
        assertArrayEquals(byteArrayOf(0x7c), second)
    }

    @Test
    fun `ctrl plus alt combines control variant and escape prefix`() {
        val state = ModifierState().tapCtrl().tapAlt()
        val (bytes, next) = KeyBytes.encodeKey(KeyId.RIGHT, state)
        assertArrayEquals(byteArrayOf(0x1b) + "\u001b[1;5C".toByteArray(), bytes)
        assertEquals(CtrlState.OFF, next.ctrl)
        assertEquals(AltState.OFF, next.alt)
    }

    @Test
    fun `keyboard input ctrl transforms single ascii letter`() {
        val state = ModifierState().tapCtrl()
        val (bytes, next) = KeyBytes.transformKeyboardInput("c".toByteArray(), state)
        assertArrayEquals(byteArrayOf(0x03), bytes)
        assertEquals(CtrlState.OFF, next.ctrl)
        val (upper, _) = KeyBytes.transformKeyboardInput("Z".toByteArray(), ModifierState().tapCtrl())
        assertArrayEquals(byteArrayOf(0x1a), upper)
    }

    @Test
    fun `keyboard input non ascii clears one shot but keeps lock`() {
        val armed = ModifierState().tapCtrl().tapAlt()
        val (bytes, next) = KeyBytes.transformKeyboardInput("中".toByteArray(), armed)
        assertArrayEquals(byteArrayOf(0x1b) + "中".toByteArray(), bytes)
        assertEquals(CtrlState.OFF, next.ctrl)
        assertEquals(AltState.OFF, next.alt)

        val locked = ModifierState().longPressCtrl()
        val (lockedBytes, lockedNext) = KeyBytes.transformKeyboardInput("中".toByteArray(), locked)
        assertArrayEquals("中".toByteArray(), lockedBytes)
        assertEquals(CtrlState.LOCKED, lockedNext.ctrl)
    }

    @Test
    fun `keyboard input alt prefixes escape and multi byte ascii does not ctrl transform`() {
        val state = ModifierState().tapCtrl().tapAlt()
        val (bytes, next) = KeyBytes.transformKeyboardInput("ab".toByteArray(), state)
        assertArrayEquals(byteArrayOf(0x1b) + "ab".toByteArray(), bytes)
        assertEquals(CtrlState.ARMED, next.ctrl)
        assertEquals(AltState.OFF, next.alt)
    }

    @Test
    fun `empty keyboard input leaves modifiers untouched`() {
        val state = ModifierState().tapCtrl().tapAlt()
        val (bytes, next) = KeyBytes.transformKeyboardInput(ByteArray(0), state)
        assertTrue(bytes.isEmpty())
        assertEquals(state, next)
    }

    @Test
    fun `spoken labels read caret keys and arrows aloud`() {
        assertEquals("Ctrl+C", KeyBytes.spokenLabel("^C"))
        assertEquals("Ctrl+B", KeyBytes.spokenLabel("^B"))
        assertEquals("Left", KeyBytes.spokenLabel("←"))
        assertEquals("Right", KeyBytes.spokenLabel("→"))
        assertEquals("Up", KeyBytes.spokenLabel("↑"))
        assertEquals("Down", KeyBytes.spokenLabel("↓"))
        assertEquals("ESC", KeyBytes.spokenLabel("ESC"))
        assertEquals("Shift+Tab", KeyBytes.spokenLabel("Shift+Tab"))
    }

    // ---- Font math (C-4) ----

    @Test
    fun `auto font targets 44 columns at 360dp and clamps elsewhere`() {
        val at360 = TerminalFontMath.autoFontSize(360f)
        assertEquals(13.0303, at360, 0.0001)
        assertEquals(44, TerminalFontMath.columns(344.0, at360))
        assertEquals(10.0, TerminalFontMath.autoFontSize(200f), 0.0001)
        assertEquals(18.0, TerminalFontMath.autoFontSize(900f), 0.0001)
    }

    @Test
    fun `columns and rows follow glyph and line height formulas`() {
        assertEquals(44, TerminalFontMath.columns(344.0, 13.0))
        assertEquals(0, TerminalFontMath.columns(344.0, 0.0))
        assertEquals(45, TerminalFontMath.rows(800.0, 13.0303))
        assertEquals(0, TerminalFontMath.rows(10.0, 13.0))
        assertEquals(0, TerminalFontMath.rows(800.0, 0.0))
    }

    @Test
    fun `step rounds current value then moves one dp within limits`() {
        assertEquals(14.0, TerminalFontMath.stepFontSize(13.03, 1), 0.0001)
        assertEquals(12.0, TerminalFontMath.stepFontSize(13.03, -1), 0.0001)
        assertEquals(15.0, TerminalFontMath.stepFontSize(13.6, 1), 0.0001)
        assertEquals(18.0, TerminalFontMath.stepFontSize(18.0, 1), 0.0001)
        assertEquals(10.0, TerminalFontMath.stepFontSize(10.0, -1), 0.0001)
    }

    @Test
    fun `pinch snaps to half dp and clamps`() {
        assertEquals(13.0, TerminalFontMath.snapPinch(13.24), 0.0001)
        assertEquals(13.5, TerminalFontMath.snapPinch(13.26), 0.0001)
        assertEquals(10.0, TerminalFontMath.snapPinch(2.0), 0.0001)
        assertEquals(18.0, TerminalFontMath.snapPinch(40.0), 0.0001)
    }

    @Test
    fun `format and effective precedence match the sheet`() {
        assertEquals("13.0", TerminalFontMath.formatDp(13.03))
        assertEquals("17.5", TerminalFontMath.formatDp(17.5))
        assertEquals(12.0, TerminalFontMath.effectiveFontSize(12.0, 14.0, 360f), 0.0001)
        assertEquals(14.0, TerminalFontMath.effectiveFontSize(null, 14.0, 360f), 0.0001)
        assertEquals(
            TerminalFontMath.autoFontSize(360f),
            TerminalFontMath.effectiveFontSize(null, null, 360f),
            0.0001,
        )
    }
}
