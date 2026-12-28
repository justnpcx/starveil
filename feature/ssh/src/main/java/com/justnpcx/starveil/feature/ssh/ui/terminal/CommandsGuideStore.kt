package com.justnpcx.starveil.feature.ssh.ui.terminal

import android.content.Context
import android.content.SharedPreferences

/** One-time "two sources" guide flag for the commands sheet. */
class CommandsGuideStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("ssh_commands_guide", Context.MODE_PRIVATE)

    fun seen(): Boolean = prefs.getBoolean(KEY, false)

    fun markSeen() {
        prefs.edit().putBoolean(KEY, true).apply()
    }

    private companion object {
        const val KEY = "guide_seen"
    }
}
