package com.justnpcx.starveil.feature.ssh.ui.terminal

import android.content.Context
import android.content.SharedPreferences

/**
 * One-time terminal guide dismissal flag. Kept outside the synced terminal
 * preference registry (which only allows its seven registered keys).
 */
class TerminalGuideStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("ssh_terminal_guide", Context.MODE_PRIVATE)

    fun dismissed(): Boolean = prefs.getBoolean(KEY, false)

    fun dismiss() {
        prefs.edit().putBoolean(KEY, true).apply()
    }

    private companion object {
        const val KEY = "guide_dismissed"
    }
}
