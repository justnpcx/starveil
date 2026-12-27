package com.justnpcx.starveil.feature.ssh.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Terminal preferences live in a feature-private DataStore (not the SSH DB
 * value table, and not core:data's preferences). The key registry is pinned in
 * task book §数据模型; unknown keys are rejected as a whole by sync (F).
 */
class TerminalPrefsStore(
    private val file: File,
) {
    private val store: DataStore<Preferences> =
        androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
            produceFile = { file },
        )

    data class TerminalPrefs(
        val fontSizeDp: Double? = null,
        val fontFamily: String = DEFAULT_FONT,
        val colorScheme: String = DEFAULT_COLOR,
        val keybarPreset: String = "standard",
        val keybarCtrlB: Boolean = true,
        val keybarAlt: Boolean = true,
        val inputMode: String = "zh",
    )

    suspend fun read(): TerminalPrefs = observe().first()

    /** Live preferences so terminal and settings screens stay in sync. */
    fun observe(): Flow<TerminalPrefs> = store.data.map { p ->
        TerminalPrefs(
            fontSizeDp = p[FONT_SIZE_DP],
            fontFamily = p[FONT_FAMILY] ?: DEFAULT_FONT,
            colorScheme = p[COLOR_SCHEME] ?: DEFAULT_COLOR,
            keybarPreset = p[KEYBAR_PRESET] ?: "standard",
            keybarCtrlB = p[KEYBAR_CTRL_B] ?: true,
            keybarAlt = p[KEYBAR_ALT] ?: true,
            inputMode = p[INPUT_MODE] ?: "zh",
        )
    }

    suspend fun write(prefs: TerminalPrefs) {
        require(prefs.keybarPreset in PRESETS) { "unknown keybar preset" }
        require(prefs.inputMode in INPUT_MODES) { "unknown input mode" }
        store.edit { p ->
            if (prefs.fontSizeDp == null) p.remove(FONT_SIZE_DP) else p[FONT_SIZE_DP] = prefs.fontSizeDp
            p[FONT_FAMILY] = prefs.fontFamily
            p[COLOR_SCHEME] = prefs.colorScheme
            p[KEYBAR_PRESET] = prefs.keybarPreset
            p[KEYBAR_CTRL_B] = prefs.keybarCtrlB
            p[KEYBAR_ALT] = prefs.keybarAlt
            p[INPUT_MODE] = prefs.inputMode
        }
    }

    companion object {
        const val DEFAULT_FONT = "jetbrains-mono"
        const val DEFAULT_COLOR = "dark"
        val PRESETS = setOf("standard", "tmux", "minimal")
        val INPUT_MODES = setOf("zh", "raw")
        val REGISTRY_KEYS = setOf(
            "term_font_size_dp",
            "term_font_family",
            "term_color_scheme",
            "keybar_preset",
            "keybar_ctrl_b",
            "keybar_alt",
            "input_mode",
        )
        private val FONT_SIZE_DP = doublePreferencesKey("term_font_size_dp")
        private val FONT_FAMILY = stringPreferencesKey("term_font_family")
        private val COLOR_SCHEME = stringPreferencesKey("term_color_scheme")
        private val KEYBAR_PRESET = stringPreferencesKey("keybar_preset")
        private val KEYBAR_CTRL_B = booleanPreferencesKey("keybar_ctrl_b")
        private val KEYBAR_ALT = booleanPreferencesKey("keybar_alt")
        private val INPUT_MODE = stringPreferencesKey("input_mode")
    }
}
