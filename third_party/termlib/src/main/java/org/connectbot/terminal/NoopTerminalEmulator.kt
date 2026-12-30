package org.connectbot.terminal

import java.nio.ByteBuffer

/**
 * z71 test seam: a no-op [TerminalEmulator] for Robolectric renders, where
 * the Android-only JNI library (`jni_cb_term`) cannot be loaded. It carries no
 * terminal state and is never used by production code paths.
 */
open class NoopTerminalEmulator : TerminalEmulator {
    override fun writeInput(data: ByteArray, offset: Int, length: Int) = Unit
    override fun writeInput(buffer: ByteBuffer, length: Int) = Unit
    override fun resize(newRows: Int, newCols: Int) = Unit
    override fun dispatchKey(modifiers: Int, key: Int) = Unit
    override fun dispatchCharacter(modifiers: Int, codepoint: Int) = Unit
    override fun clearScreen() = Unit
    override fun setAnsiPalette(ansiColors: IntArray): Int = 0
    override fun setDefaultColors(foreground: Int, background: Int): Int = 0
    override fun applyColorScheme(
        ansiColors: IntArray,
        defaultForeground: Int,
        defaultBackground: Int,
    ) = Unit
    override val dimensions: TerminalDimensions = TerminalDimensions(rows = 24, columns = 80)
    override val autoDetectUrls: Boolean = false
    override val boldAsBright: Boolean = false
    override fun getLastCommandOutput(): String? = null
    override fun getUrls(scope: UrlScanScope): List<TerminalUrl> = emptyList()
    override val isBracketedPasteEnabled: Boolean = false
    override val terminalTitle: String = ""
    override fun getVisibleText(): String = ""
    override fun getFullText(): String = ""
}
