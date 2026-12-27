package com.justnpcx.starveil.feature.ssh.ui.terminal

import kotlin.math.ceil
import kotlin.math.floor

/** The key bar's fixed and paged keys, data-driven for the later editor. */
enum class KeyId {
    ESC,
    CTRL,
    CTRL_C,
    TAB,
    LEFT,
    RIGHT,
    UP,
    DOWN,
    CTRL_B,
    CTRL_R,
    CTRL_L,
    ALT,
    CTRL_A,
    CTRL_E,
    CTRL_U,
    CTRL_W,
    CTRL_K,
    HOME,
    END,
    PGUP,
    PGDN,
    CTRL_D,
    CTRL_Z,
    PIPE,
    TILDE,
    SHIFT_TAB,
}

enum class KeyAccent { NORMAL, DANGER }

data class KeyDef(
    val id: KeyId,
    val label: String,
    val second: KeyId? = null,
    val repeatable: Boolean = false,
    val accent: KeyAccent = KeyAccent.NORMAL,
)

enum class KeybarPreset(val id: String) {
    STANDARD("standard"),
    TMUX("tmux"),
    MINIMAL("minimal"),
    ;

    companion object {
        fun fromId(id: String): KeybarPreset = entries.firstOrNull { it.id == id } ?: STANDARD
    }
}

/** Geometry and paging math pinned by the task book §设计律 (all in dp). */
object KeybarMath {
    const val KEY_WIDTH = 34f
    const val KEY_GAP = 3f
    const val PAGE_STEP = 37f
    const val FIXED_WIDTH = 193f
    const val PAGE_SIDE = 16f
    const val MIN_PAGE_SIZE = 3

    fun middleWidth(screenWidthDp: Float): Float = (screenWidthDp - FIXED_WIDTH).coerceAtLeast(0f)

    fun pageSize(middleWidthDp: Float): Int =
        maxOf(MIN_PAGE_SIZE, floor((middleWidthDp - PAGE_SIDE) / PAGE_STEP).toInt())

    fun onePageWidth(pageSize: Int): Float = pageSize * PAGE_STEP - KEY_GAP

    fun peekWidth(middleWidthDp: Float, pageSize: Int): Float =
        middleWidthDp - onePageWidth(pageSize) - KEY_GAP

    fun metrics(keyCount: Int, screenWidthDp: Float): KeybarMetrics {
        val middle = middleWidth(screenWidthDp)
        val pageSize = pageSize(middle)
        val paged = keyCount > pageSize
        val pageCount = if (paged) ceil(keyCount.toFloat() / pageSize).toInt() else 1
        return KeybarMetrics(
            middleWidth = middle,
            pageSize = pageSize,
            onePageWidth = onePageWidth(pageSize),
            peekWidth = if (paged) peekWidth(middle, pageSize) else 0f,
            pageCount = pageCount,
            paged = paged,
        )
    }

    /** Scroll offsets in dp for each page; the last page is left-snapped. */
    fun pageOffsets(keyCount: Int, metrics: KeybarMetrics): List<Float> {
        if (!metrics.paged) return listOf(0f)
        val maxOffset = ((keyCount - metrics.pageSize) * PAGE_STEP).coerceAtLeast(0f)
        return (0 until metrics.pageCount).map { page ->
            (page * metrics.pageSize * PAGE_STEP).coerceAtMost(maxOffset)
        }
    }

    fun nearestPage(offsetDp: Float, offsets: List<Float>): Int {
        if (offsets.isEmpty()) return 0
        var best = 0
        var bestDistance = Float.MAX_VALUE
        offsets.forEachIndexed { index, value ->
            val distance = kotlin.math.abs(offsetDp - value)
            if (distance < bestDistance) {
                bestDistance = distance
                best = index
            }
        }
        return best
    }

    fun pageForKeyIndex(index: Int, pageSize: Int): Int =
        (index.coerceAtLeast(0)) / pageSize.coerceAtLeast(1)
}

data class KeybarMetrics(
    val middleWidth: Float,
    val pageSize: Int,
    val onePageWidth: Float,
    val peekWidth: Float,
    val pageCount: Int,
    val paged: Boolean,
)

/** The full key catalogue. Labels are the on-key faces; caret notation is kept. */
object KeyCatalog {
    private val defs: Map<KeyId, KeyDef> = listOf(
        KeyDef(KeyId.ESC, "ESC"),
        KeyDef(KeyId.CTRL, "CTRL", second = KeyId.CTRL_B),
        KeyDef(KeyId.CTRL_C, "^C", accent = KeyAccent.DANGER),
        KeyDef(KeyId.TAB, "TAB", second = KeyId.SHIFT_TAB),
        KeyDef(KeyId.LEFT, "←", second = KeyId.HOME, repeatable = true),
        KeyDef(KeyId.RIGHT, "→", second = KeyId.END, repeatable = true),
        KeyDef(KeyId.UP, "↑", second = KeyId.PGUP, repeatable = true),
        KeyDef(KeyId.DOWN, "↓", second = KeyId.PGDN, repeatable = true),
        KeyDef(KeyId.CTRL_B, "^B"),
        KeyDef(KeyId.CTRL_R, "^R"),
        KeyDef(KeyId.CTRL_L, "^L"),
        KeyDef(KeyId.ALT, "ALT"),
        KeyDef(KeyId.CTRL_A, "^A"),
        KeyDef(KeyId.CTRL_E, "^E"),
        KeyDef(KeyId.CTRL_U, "^U"),
        KeyDef(KeyId.CTRL_W, "^W"),
        KeyDef(KeyId.CTRL_K, "^K"),
        KeyDef(KeyId.HOME, "Home"),
        KeyDef(KeyId.END, "End"),
        KeyDef(KeyId.PGUP, "PgUp"),
        KeyDef(KeyId.PGDN, "PgDn"),
        KeyDef(KeyId.CTRL_D, "^D"),
        KeyDef(KeyId.CTRL_Z, "^Z"),
        KeyDef(KeyId.PIPE, "|"),
        KeyDef(KeyId.TILDE, "~"),
        KeyDef(KeyId.SHIFT_TAB, "Shift+Tab"),
    ).associateBy { it.id }

    fun def(id: KeyId): KeyDef = defs.getValue(id)

    val leftFixed: List<KeyDef> = listOf(def(KeyId.ESC), def(KeyId.CTRL), def(KeyId.CTRL_C))
    val rightFixed: List<KeyDef> = listOf(def(KeyId.UP), def(KeyId.DOWN))
}

/** Preset base order plus the ^B / Alt insert-or-remove rules. */
object KeybarPresets {

    private val standardBase = listOf(
        KeyId.TAB, KeyId.LEFT, KeyId.RIGHT,
        KeyId.CTRL_R, KeyId.CTRL_L,
        KeyId.CTRL_A,
        KeyId.CTRL_E, KeyId.CTRL_U, KeyId.CTRL_W, KeyId.CTRL_K,
        KeyId.HOME, KeyId.END, KeyId.PGUP, KeyId.PGDN,
        KeyId.CTRL_D, KeyId.CTRL_Z, KeyId.PIPE, KeyId.TILDE,
    )

    private val tmuxBase = listOf(
        KeyId.TAB, KeyId.LEFT, KeyId.RIGHT, KeyId.CTRL_A,
        KeyId.CTRL_E, KeyId.CTRL_R, KeyId.CTRL_L, KeyId.HOME,
        KeyId.END, KeyId.PGUP, KeyId.PGDN, KeyId.CTRL_U,
        KeyId.CTRL_W, KeyId.CTRL_K, KeyId.PIPE, KeyId.TILDE,
        KeyId.CTRL_D, KeyId.CTRL_Z,
    )

    private val minimalBase = listOf(KeyId.TAB, KeyId.LEFT, KeyId.RIGHT)

    fun middleKeyIds(
        preset: KeybarPreset,
        ctrlB: Boolean,
        alt: Boolean,
    ): List<KeyId> {
        val base = when (preset) {
            KeybarPreset.STANDARD -> standardBase.toMutableList().apply {
                if (ctrlB) add(indexOf(KeyId.RIGHT) + 1, KeyId.CTRL_B)
                if (alt) add(indexOf(KeyId.CTRL_L) + 1, KeyId.ALT)
            }
            KeybarPreset.TMUX -> tmuxBase.toMutableList().apply {
                if (ctrlB) add(0, KeyId.CTRL_B)
                if (alt) {
                    val after = indexOf(KeyId.CTRL_B)
                    add(if (after >= 0) after + 1 else 0, KeyId.ALT)
                }
            }
            KeybarPreset.MINIMAL -> minimalBase.toMutableList().apply {
                if (ctrlB) add(KeyId.CTRL_B)
                if (alt) {
                    val after = indexOf(KeyId.CTRL_B)
                    add(if (after >= 0) after + 1 else size, KeyId.ALT)
                }
            }
        }
        return base
    }

    fun middleKeys(
        preset: KeybarPreset,
        ctrlB: Boolean,
        alt: Boolean,
    ): List<KeyDef> = middleKeyIds(preset, ctrlB, alt).map { KeyCatalog.def(it) }

    /**
     * When a preset/switch change removes the anchored key, the anchor moves to
     * the next key from the old order that survives; otherwise the same key stays.
     */
    fun anchorAfterChange(old: List<KeyId>, new: List<KeyId>, anchor: KeyId?): KeyId? {
        if (anchor == null) return new.firstOrNull()
        if (anchor in new) return anchor
        val start = old.indexOf(anchor)
        if (start < 0) return new.firstOrNull()
        for (i in start + 1 until old.size) {
            if (old[i] in new) return old[i]
        }
        for (i in start - 1 downTo 0) {
            if (old[i] in new) return old[i]
        }
        return new.firstOrNull()
    }
}

/** Sticky modifier state: Ctrl has off / armed-once / locked. */
enum class CtrlState { OFF, ARMED, LOCKED }

enum class AltState { OFF, ARMED }

data class ModifierState(
    val ctrl: CtrlState = CtrlState.OFF,
    val alt: AltState = AltState.OFF,
) {
    val ctrlActive: Boolean get() = ctrl != CtrlState.OFF
    val altActive: Boolean get() = alt == AltState.ARMED

    /** Tap on Ctrl: off -> armed, armed -> off, locked -> off. */
    fun tapCtrl(): ModifierState = copy(
        ctrl = when (ctrl) {
            CtrlState.OFF -> CtrlState.ARMED
            CtrlState.ARMED, CtrlState.LOCKED -> CtrlState.OFF
        },
    )

    /** Long press (550ms) on Ctrl: locks; armed becomes locked. */
    fun longPressCtrl(): ModifierState = copy(ctrl = CtrlState.LOCKED)

    fun tapAlt(): ModifierState = copy(
        alt = if (alt == AltState.OFF) AltState.ARMED else AltState.OFF,
    )

    /** A key consumed the one-shot state; a lock survives. */
    fun afterKeyConsumed(): ModifierState = copy(
        ctrl = if (ctrl == CtrlState.ARMED) CtrlState.OFF else ctrl,
        alt = AltState.OFF,
    )

    /** Session switch / background / Chinese composition start or commit. */
    fun clearOneShot(): ModifierState = copy(
        ctrl = if (ctrl == CtrlState.ARMED) CtrlState.OFF else ctrl,
        alt = AltState.OFF,
    )
}

/** Raw byte sequences for the key faces (xterm-compatible defaults). */
object KeyBytes {
    private const val ESC = 0x1b.toByte()
    private val ESC_PREFIX = byteArrayOf(ESC)

    fun bytesFor(id: KeyId): ByteArray = when (id) {
        KeyId.ESC -> byteArrayOf(ESC)
        KeyId.CTRL_C -> byteArrayOf(0x03)
        KeyId.TAB -> byteArrayOf(0x09)
        KeyId.SHIFT_TAB -> "\u001b[Z".toByteArray()
        KeyId.LEFT -> "\u001b[D".toByteArray()
        KeyId.RIGHT -> "\u001b[C".toByteArray()
        KeyId.UP -> "\u001b[A".toByteArray()
        KeyId.DOWN -> "\u001b[B".toByteArray()
        KeyId.CTRL_B -> byteArrayOf(0x02)
        KeyId.CTRL_R -> byteArrayOf(0x12)
        KeyId.CTRL_L -> byteArrayOf(0x0c)
        KeyId.CTRL_A -> byteArrayOf(0x01)
        KeyId.CTRL_E -> byteArrayOf(0x05)
        KeyId.CTRL_U -> byteArrayOf(0x15)
        KeyId.CTRL_W -> byteArrayOf(0x17)
        KeyId.CTRL_K -> byteArrayOf(0x0b)
        KeyId.HOME -> "\u001b[H".toByteArray()
        KeyId.END -> "\u001b[F".toByteArray()
        KeyId.PGUP -> "\u001b[5~".toByteArray()
        KeyId.PGDN -> "\u001b[6~".toByteArray()
        KeyId.CTRL_D -> byteArrayOf(0x04)
        KeyId.CTRL_Z -> byteArrayOf(0x1a)
        KeyId.PIPE -> byteArrayOf(0x7c)
        KeyId.TILDE -> byteArrayOf(0x7e)
        KeyId.CTRL, KeyId.ALT -> ByteArray(0)
    }

    private fun ctrlVariant(id: KeyId): ByteArray? = when (id) {
        KeyId.LEFT -> "\u001b[1;5D".toByteArray()
        KeyId.RIGHT -> "\u001b[1;5C".toByteArray()
        KeyId.UP -> "\u001b[1;5A".toByteArray()
        KeyId.DOWN -> "\u001b[1;5B".toByteArray()
        KeyId.HOME -> "\u001b[1;5H".toByteArray()
        KeyId.END -> "\u001b[1;5F".toByteArray()
        KeyId.PGUP -> "\u001b[5;5~".toByteArray()
        KeyId.PGDN -> "\u001b[6;5~".toByteArray()
        else -> null
    }

    /** Encodes a key-bar key with the active modifiers; returns bytes + next state. */
    fun encodeKey(id: KeyId, modifiers: ModifierState): Pair<ByteArray, ModifierState> {
        if (id == KeyId.CTRL || id == KeyId.ALT) return ByteArray(0) to modifiers
        var bytes = bytesFor(id)
        var next = modifiers
        if (modifiers.ctrlActive) {
            bytes = ctrlVariant(id) ?: bytes
            next = next.afterKeyConsumed()
        }
        if (modifiers.altActive) {
            bytes = ESC_PREFIX + bytes
            next = next.copy(alt = AltState.OFF)
        }
        return bytes to next
    }

    /** True for a single ASCII letter, the only input Ctrl rewrites. */
    fun isSingleAsciiLetter(bytes: ByteArray): Boolean =
        bytes.size == 1 && ((bytes[0] in 'a'.code.toByte()..'z'.code.toByte()) ||
            (bytes[0] in 'A'.code.toByte()..'Z'.code.toByte()))

    /** Applies sticky Ctrl/Alt to keyboard/IME output bytes. */
    fun transformKeyboardInput(
        bytes: ByteArray,
        modifiers: ModifierState,
    ): Pair<ByteArray, ModifierState> {
        if (bytes.isEmpty()) return bytes to modifiers
        var out = bytes
        var next = modifiers
        if (modifiers.ctrlActive && isSingleAsciiLetter(bytes)) {
            val lower = (bytes[0].toInt() or 0x20) - 'a'.code + 1
            out = byteArrayOf(lower.toByte())
            next = next.afterKeyConsumed()
        } else if (bytes.any { it.toInt() and 0x80 != 0 }) {
            // Non-ASCII text (e.g. a committed Chinese word) clears the one-shot state.
            next = next.clearOneShot()
        }
        if (modifiers.altActive && out.isNotEmpty()) {
            out = ESC_PREFIX + out
            next = next.copy(alt = AltState.OFF)
        }
        return out to next
    }

    /** Reading order for the key's accessibility name (e.g. ^C -> Ctrl+C). */
    fun spokenLabel(label: String): String = when {
        label.startsWith("^") && label.length == 2 -> "Ctrl+${label[1]}"
        label == "←" -> "Left"
        label == "→" -> "Right"
        label == "↑" -> "Up"
        label == "↓" -> "Down"
        else -> label
    }
}

/** Constants for the key interaction timing and terminal sizing. */
object TerminalSpec {
    const val CTRL_LOCK_MS = 550L
    const val REPEAT_DELAY_MS = 400L
    const val REPEAT_INTERVAL_MS = 65L
    const val AUTO_TARGET_COLS = 44
    const val GLYPH_WIDTH_EM = 0.6
    const val LINE_HEIGHT_EM = 1.3
    const val MIN_FONT_DP = 10.0
    const val MAX_FONT_DP = 18.0
    const val PINCH_SNAP_DP = 0.5
    const val TERMINAL_HORIZONTAL_PAD_DP = 16.0
    const val TERMINAL_VERTICAL_PAD_DP = 24.0
    const val SCROLLBACK_LINES = 10_000
}

/** Font-size math from the design law: auto target 44 cols, clamp 10–18 dp. */
object TerminalFontMath {
    fun autoFontSize(screenWidthDp: Float): Double {
        val available = (screenWidthDp - TerminalSpec.TERMINAL_HORIZONTAL_PAD_DP).coerceAtLeast(1.0)
        val raw = available / (TerminalSpec.AUTO_TARGET_COLS * TerminalSpec.GLYPH_WIDTH_EM)
        return raw.coerceIn(TerminalSpec.MIN_FONT_DP, TerminalSpec.MAX_FONT_DP)
    }

    fun columns(availableWidthDp: Double, fontSizeDp: Double): Int {
        if (fontSizeDp <= 0.0) return 0
        return floor(availableWidthDp / (TerminalSpec.GLYPH_WIDTH_EM * fontSizeDp)).toInt()
    }

    fun rows(availableHeightDp: Double, fontSizeDp: Double): Int {
        if (fontSizeDp <= 0.0) return 0
        val usable = (availableHeightDp - TerminalSpec.TERMINAL_VERTICAL_PAD_DP).coerceAtLeast(0.0)
        return floor(usable / (TerminalSpec.LINE_HEIGHT_EM * fontSizeDp)).toInt()
    }

    /** Step by ±1 dp from the rounded actual value, clamped to 10–18. */
    fun stepFontSize(currentDp: Double, delta: Int): Double {
        val base = kotlin.math.round(currentDp).toInt()
        return (base + delta).toDouble().coerceIn(TerminalSpec.MIN_FONT_DP, TerminalSpec.MAX_FONT_DP)
    }

    /** Pinch release snaps to 0.5 dp steps and clamps. */
    fun snapPinch(candidateDp: Double): Double {
        val snapped = kotlin.math.round(candidateDp / TerminalSpec.PINCH_SNAP_DP) * TerminalSpec.PINCH_SNAP_DP
        return snapped.coerceIn(TerminalSpec.MIN_FONT_DP, TerminalSpec.MAX_FONT_DP)
    }

    fun formatDp(valueDp: Double): String = String.format(java.util.Locale.US, "%.1f", valueDp)

    /** Effective display value: host override, else global, else auto. */
    fun effectiveFontSize(
        hostOverride: Double?,
        globalPref: Double?,
        screenWidthDp: Float,
    ): Double = hostOverride ?: globalPref ?: autoFontSize(screenWidthDp)
}
