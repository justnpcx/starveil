package com.justnpcx.starveil.feature.ssh.ui.terminal

import java.nio.charset.StandardCharsets

/**
 * Terminal paste payload builder. Strips ESC and C0 control characters while
 * keeping tab/newline, and wraps the result in bracketed-paste markers only
 * when the remote enabled DECSET 2004.
 */
object TerminalPaste {
    fun sanitize(text: String): Pair<String, Boolean> {
        val out = StringBuilder(text.length)
        var removed = false
        text.forEach { ch ->
            val code = ch.code
            val keep = ch == '\t' || ch == '\n' || (code >= 0x20 && code != 0x7f)
            if (keep) {
                out.append(ch)
            } else if (ch != '\r') {
                removed = true
            }
        }
        return out.toString() to removed
    }

    fun payload(text: String, bracketed: Boolean): Pair<ByteArray, Boolean> {
        val (clean, removed) = sanitize(text)
        val wrapped = if (bracketed) "\u001b[200~$clean\u001b[201~" else clean
        return wrapped.toByteArray(StandardCharsets.UTF_8) to removed
    }
}
