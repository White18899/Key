package com.localkey.storage.ime

import android.content.Context
import android.content.SharedPreferences

enum class KeyboardTheme(val id: String, val displayName: String) {
    DYNAMIC_MATERIAL_YOU("dynamic", "Dynamic (Material You)"),
    LIQUID_GLASS("liquid_glass", "Liquid Glass (Refractive)"),
    MATERIAL_OBSIDIAN("obsidian", "Graphite Obsidian"),
    AMOLED_BLACK("amoled", "AMOLED Pure Black"),
    MINIMAL_BORDERLESS("borderless", "Minimal Borderless");

    companion object {
        fun fromId(id: String?): KeyboardTheme =
            entries.firstOrNull { it.id == id } ?: DYNAMIC_MATERIAL_YOU
    }
}

enum class KeyboardHeightPreset(
    val id: String,
    val displayName: String,
    val keyHeightDp: Int,
    val numberRowHeightDp: Int,
    val fontScale: Float
) {
    COMPACT("compact", "Compact", 40, 34, 0.94f),
    STANDARD("standard", "Standard", 44, 36, 1.0f),
    TALL("tall", "Tall", 48, 39, 1.04f),
    EXTRA_TALL("xl", "Extra Tall", 52, 42, 1.08f);

    companion object {
        fun fromId(id: String?): KeyboardHeightPreset =
            entries.firstOrNull { it.id == id } ?: TALL
    }
}

enum class OneHandedMode(val id: String, val displayName: String) {
    OFF("off", "Full Width"),
    LEFT("left", "Left Handed"),
    RIGHT("right", "Right Handed");

    companion object {
        fun fromId(id: String?): OneHandedMode =
            entries.firstOrNull { it.id == id } ?: OFF
    }
}

/**
 * Shared preferences for keyboard theme, height preset, 5th number row toggle,
 * recent emojis, and private per-key touch calibration offsets.
 */
class ImePreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getTheme(): KeyboardTheme =
        KeyboardTheme.fromId(prefs.getString(KEY_THEME, KeyboardTheme.DYNAMIC_MATERIAL_YOU.id))

    fun setTheme(theme: KeyboardTheme) {
        prefs.edit().putString(KEY_THEME, theme.id).apply()
    }

    fun getHeightPreset(): KeyboardHeightPreset =
        KeyboardHeightPreset.fromId(prefs.getString(KEY_HEIGHT_PRESET, KeyboardHeightPreset.TALL.id))

    fun setHeightPreset(preset: KeyboardHeightPreset) {
        prefs.edit().putString(KEY_HEIGHT_PRESET, preset.id).apply()
    }

    fun getOneHandedMode(): OneHandedMode =
        OneHandedMode.fromId(prefs.getString(KEY_ONE_HANDED, OneHandedMode.OFF.id))

    fun setOneHandedMode(mode: OneHandedMode) {
        prefs.edit().putString(KEY_ONE_HANDED, mode.id).apply()
    }

    fun isNumberRowEnabled(): Boolean =
        prefs.getBoolean(KEY_NUMBER_ROW, true)

    fun setNumberRowEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NUMBER_ROW, enabled).apply()
    }

    fun isSmartFormattingEnabled(): Boolean =
        prefs.getBoolean(KEY_SMART_FORMATTING, true)

    fun setSmartFormattingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SMART_FORMATTING, enabled).apply()
    }

    fun getNgramRevision(): Long =
        prefs.getLong(KEY_NGRAM_REVISION, 0L)

    fun bumpNgramRevision() {
        prefs.edit().putLong(KEY_NGRAM_REVISION, getNgramRevision() + 1L).apply()
    }

    fun getRecentEmojis(): List<String> {
        val raw = prefs.getString(KEY_RECENT_EMOJIS, "") ?: ""
        if (raw.isBlank()) return DEFAULT_RECENTS
        return raw.split('\t').filter { it.isNotEmpty() }.ifEmpty { DEFAULT_RECENTS }
    }

    fun recordRecentEmoji(emoji: String) {
        val current = getRecentEmojis().toMutableList()
        current.remove(emoji)
        current.add(0, emoji)
        val trimmed = current.take(MAX_RECENTS)
        prefs.edit().putString(KEY_RECENT_EMOJIS, trimmed.joinToString("\t")).apply()
    }

    fun getTouchCalibration(): Map<String, Pair<Float, Float>> {
        val raw = prefs.getString(KEY_TOUCH_CALIBRATION, "") ?: ""
        if (raw.isBlank()) return emptyMap()
        val out = LinkedHashMap<String, Pair<Float, Float>>()
        raw.split(';').forEach { entry ->
            val parts = entry.split(':')
            if (parts.size == 3 && parts[0].isNotBlank()) {
                val dx = parts[1].toFloatOrNull()
                val dy = parts[2].toFloatOrNull()
                if (dx != null && dy != null) {
                    out[parts[0]] = dx to dy
                }
            }
        }
        return out
    }

    fun saveTouchCalibration(offsets: Map<String, Pair<Float, Float>>) {
        val encoded = offsets.entries.joinToString(";") { (k, v) ->
            "$k:${"%.2f".format(v.first)}:${"%.2f".format(v.second)}"
        }
        prefs.edit().putString(KEY_TOUCH_CALIBRATION, encoded).apply()
    }

    companion object {
        private const val PREFS_NAME = "localkey_ime_prefs"
        private const val KEY_THEME = "keyboard_theme"
        private const val KEY_HEIGHT_PRESET = "keyboard_height_preset"
        private const val KEY_ONE_HANDED = "one_handed_mode"
        private const val KEY_NUMBER_ROW = "show_number_row"
        private const val KEY_SMART_FORMATTING = "smart_formatting_enabled"
        private const val KEY_NGRAM_REVISION = "ngram_revision"
        private const val KEY_RECENT_EMOJIS = "recent_emojis"
        private const val KEY_TOUCH_CALIBRATION = "touch_calibration_dp"
        private const val MAX_RECENTS = 32

        private val DEFAULT_RECENTS = listOf("😂", "❤️", "👍", "🔥", "😭", "🙏", "😊", "✨")
    }
}
