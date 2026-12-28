package com.justnpcx.starveil.feature.ssh.ui.terminal

import java.nio.charset.StandardCharsets

/**
 * Terminal paste/insert pipeline. Strips ESC and C0 control characters while
 * keeping tab/newline (carriage returns are dropped silently), strips C1/DEL
 * too, and removes the bracketed-paste end sequence `ESC[201~` so pasted text
 * cannot terminate the bracketed region early. Bracketed markers wrap the
 * payload only when the remote enabled DECSET 2004.
 */
object TerminalPaste {
    const val MAX_BYTES = 1_048_576
    private const val BRACKETED_END = "\u001b[201~"

    fun sanitize(text: String): Pair<String, Boolean> {
        var removed = false
        var working = text
        if (working.contains(BRACKETED_END)) {
            removed = true
            working = working.replace(BRACKETED_END, "")
        }
        val out = StringBuilder(working.length)
        working.forEach { ch ->
            val code = ch.code
            when {
                ch == '\r' -> removed = true
                ch == '\t' || ch == '\n' -> out.append(ch)
                code < 0x20 || code == 0x7f || code in 0x80..0x9f -> removed = true
                else -> out.append(ch)
            }
        }
        return out.toString() to removed
    }

    fun sanitizedPayload(clean: String, bracketed: Boolean): ByteArray {
        val wrapped = if (bracketed) "\u001b[200~$clean\u001b[201~" else clean
        return wrapped.toByteArray(StandardCharsets.UTF_8)
    }

    fun payload(text: String, bracketed: Boolean): Pair<ByteArray, Boolean> {
        val (clean, removed) = sanitize(text)
        return sanitizedPayload(clean, bracketed) to removed
    }

    fun exceedsLimit(text: String): Boolean =
        text.toByteArray(StandardCharsets.UTF_8).size > MAX_BYTES

    fun lineCount(clean: String): Int =
        if (clean.isEmpty()) 0 else clean.split('\n').size

    fun isMultiline(clean: String): Boolean = clean.contains('\n')
}

sealed interface InsertPlan {
    /** Single clean line: send immediately. */
    data class Send(val payload: ByteArray, val removed: Boolean) : InsertPlan

    /** Multi-line or control characters stripped: confirm before sending. */
    data class Warn(
        val payload: ByteArray,
        val lineCount: Int,
        val removed: Boolean,
        val singleLine: Boolean,
    ) : InsertPlan

    data object TooLarge : InsertPlan

    data object Empty : InsertPlan
}

/** Shared by clipboard paste and common-command insertion. */
object TerminalInputPipeline {
    fun prepare(text: String, bracketed: Boolean): InsertPlan {
        if (text.isEmpty()) return InsertPlan.Empty
        if (TerminalPaste.exceedsLimit(text)) return InsertPlan.TooLarge
        val (clean, removed) = TerminalPaste.sanitize(text)
        val payload = TerminalPaste.sanitizedPayload(clean, bracketed)
        val multiline = TerminalPaste.isMultiline(clean)
        val lines = TerminalPaste.lineCount(clean).coerceAtLeast(1)
        if (multiline || removed) {
            return InsertPlan.Warn(
                payload = payload,
                lineCount = lines,
                removed = removed,
                singleLine = !multiline,
            )
        }
        return InsertPlan.Send(payload = payload, removed = false)
    }
}
