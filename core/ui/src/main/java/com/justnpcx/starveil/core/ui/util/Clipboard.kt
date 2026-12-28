package com.justnpcx.starveil.core.ui.util

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle

/**
 * The app's clipboard access, in one place.
 *
 * Two screens had each written their own write helper and one its own read
 * helper — three copies of the same four lines, which is how one of them ends
 * up with a different clip label or a different null check (K3).
 */

/** Puts [text] on the clipboard under the app's own label. */
fun writeClipboard(context: Context, text: String, label: String) {
    val manager = context.getSystemService(ClipboardManager::class.java) ?: return
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
}

/**
 * Puts terminal output on the clipboard marked sensitive (Android 13+ hides
 * it from clipboard previews) and clears it after [clearAfterMs] when the
 * clipboard still holds the same text (best-effort).
 */
fun writeSensitiveClipboard(
    context: Context,
    text: String,
    label: String,
    clearAfterMs: Long = 60_000L,
) {
    val app = context.applicationContext
    val manager = app.getSystemService(ClipboardManager::class.java) ?: return
    val description = ClipDescription(label, arrayOf(ClipDescription.MIMETYPE_TEXT_PLAIN))
    description.extras = PersistableBundle().apply {
        putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
    }
    manager.setPrimaryClip(ClipData(description, ClipData.Item(text)))
    if (clearAfterMs <= 0L) return
    Handler(Looper.getMainLooper()).postDelayed({
        val currentManager = app.getSystemService(ClipboardManager::class.java) ?: return@postDelayed
        val current = currentManager.primaryClip ?: return@postDelayed
        if (current.itemCount == 0) return@postDelayed
        val currentText = current.getItemAt(0).coerceToText(app)?.toString() ?: return@postDelayed
        if (currentText == text) {
            currentManager.clearPrimaryClip()
        }
    }, clearAfterMs)
}

/**
 * The clipboard's text, trimmed, or null when there is nothing usable.
 *
 * Android 10+ only hands the clipboard to the focused app, so this is called
 * from an interaction (a dialog opening, a paste button) rather than at
 * startup — anywhere else it silently returns null.
 */
fun readClipboardText(context: Context): String? {
    val manager = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = manager.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
}

/** Like [readClipboardText] but preserves leading/trailing whitespace and newlines. */
fun readClipboardRawText(context: Context): String? {
    val manager = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = manager.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()?.takeIf { it.isNotEmpty() }
}
