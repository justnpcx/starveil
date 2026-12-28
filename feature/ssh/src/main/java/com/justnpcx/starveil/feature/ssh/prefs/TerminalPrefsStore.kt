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
            // Explicit null (adaptive) is distinct from "never written": the
            // marker lets sync materialize an explicit null version instead of
            // silently treating it as absent.
            p[FONT_SIZE_DP_PRESENT] = true
            p[FONT_FAMILY] = prefs.fontFamily
            p[COLOR_SCHEME] = prefs.colorScheme
            p[KEYBAR_PRESET] = prefs.keybarPreset
            p[KEYBAR_CTRL_B] = prefs.keybarCtrlB
            p[KEYBAR_ALT] = prefs.keybarAlt
            p[INPUT_MODE] = prefs.inputMode
        }
    }

    /**
     * Raw explicit-value snapshot used by sync materialization: only keys the
     * user actually wrote are present (defaults never produce records).
     * `term_font_size_dp` maps to null when explicitly reset to adaptive.
     */
    suspend fun explicitSnapshot(): Map<String, Any?> {
        val p = store.data.first()
        val out = LinkedHashMap<String, Any?>()
        if (p.contains(FONT_SIZE_DP)) {
            out["term_font_size_dp"] = p[FONT_SIZE_DP]
        } else if (p[FONT_SIZE_DP_PRESENT] == true) {
            out["term_font_size_dp"] = null
        }
        p[FONT_FAMILY]?.let { out["term_font_family"] = it }
        p[COLOR_SCHEME]?.let { out["term_color_scheme"] = it }
        p[KEYBAR_PRESET]?.let { out["keybar_preset"] = it }
        p[KEYBAR_CTRL_B]?.let { out["keybar_ctrl_b"] = it }
        p[KEYBAR_ALT]?.let { out["keybar_alt"] = it }
        p[INPUT_MODE]?.let { out["input_mode"] = it }
        return out
    }

    /** Write a single registry key explicitly (used when applying a sync record). */
    suspend fun writeRaw(key: String, value: Any?) {
        require(key in REGISTRY_KEYS) { "unknown pref key" }
        when (key) {
            "term_font_size_dp" -> {
                val d = when (value) {
                    null -> null
                    is Number -> value.toDouble().also { require(it.isFinite()) { "invalid font size" } }
                    else -> throw IllegalArgumentException("term_font_size_dp expects number|null")
                }
                store.edit { p ->
                    if (d == null) p.remove(FONT_SIZE_DP) else p[FONT_SIZE_DP] = d
                    p[FONT_SIZE_DP_PRESENT] = true
                }
            }
            "term_font_family" -> {
                val s = value as? String ?: throw IllegalArgumentException("string expected")
                store.edit { p -> p[FONT_FAMILY] = s }
            }
            "term_color_scheme" -> {
                val s = value as? String ?: throw IllegalArgumentException("string expected")
                store.edit { p -> p[COLOR_SCHEME] = s }
            }
            "keybar_preset" -> {
                val s = value as? String ?: throw IllegalArgumentException("string expected")
                require(s in PRESETS) { "unknown keybar preset" }
                store.edit { p -> p[KEYBAR_PRESET] = s }
            }
            "keybar_ctrl_b" -> {
                val b = value as? Boolean ?: throw IllegalArgumentException("boolean expected")
                store.edit { p -> p[KEYBAR_CTRL_B] = b }
            }
            "keybar_alt" -> {
                val b = value as? Boolean ?: throw IllegalArgumentException("boolean expected")
                store.edit { p -> p[KEYBAR_ALT] = b }
            }
            "input_mode" -> {
                val s = value as? String ?: throw IllegalArgumentException("string expected")
                require(s in INPUT_MODES) { "unknown input mode" }
                store.edit { p -> p[INPUT_MODE] = s }
            }
        }
    }

    /** Remove a pref key (tombstone application); the key becomes absent. */
    suspend fun removeRaw(key: String) {
        require(key in REGISTRY_KEYS) { "unknown pref key" }
        store.edit { p ->
            when (key) {
                "term_font_size_dp" -> {
                    p.remove(FONT_SIZE_DP)
                    p.remove(FONT_SIZE_DP_PRESENT)
                }
                "term_font_family" -> p.remove(FONT_FAMILY)
                "term_color_scheme" -> p.remove(COLOR_SCHEME)
                "keybar_preset" -> p.remove(KEYBAR_PRESET)
                "keybar_ctrl_b" -> p.remove(KEYBAR_CTRL_B)
                "keybar_alt" -> p.remove(KEYBAR_ALT)
                "input_mode" -> p.remove(INPUT_MODE)
            }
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
        private val FONT_SIZE_DP_PRESENT = booleanPreferencesKey("term_font_size_dp_present")
        private val FONT_FAMILY = stringPreferencesKey("term_font_family")
        private val COLOR_SCHEME = stringPreferencesKey("term_color_scheme")
        private val KEYBAR_PRESET = stringPreferencesKey("keybar_preset")
        private val KEYBAR_CTRL_B = booleanPreferencesKey("keybar_ctrl_b")
        private val KEYBAR_ALT = booleanPreferencesKey("keybar_alt")
        private val INPUT_MODE = stringPreferencesKey("input_mode")
    }
}
