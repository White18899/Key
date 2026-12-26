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

enum class GlassBackdropMode(val id: String, val displayName: String) {
    CRYSTAL_BOTANICAL("botanical", "Botanical"),
    PRISM_AURORA("aurora", "Aurora"),
    CUSTOM_PHOTO("custom_photo", "My Photo"),
    LIVE_APP_BLUR("live_app", "Live Blur");

    companion object {
        fun fromId(id: String?): GlassBackdropMode =
            entries.firstOrNull { it.id == id } ?: CRYSTAL_BOTANICAL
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

    fun getGlassBackdropMode(): GlassBackdropMode =
        GlassBackdropMode.fromId(prefs.getString(KEY_GLASS_BACKDROP_MODE, GlassBackdropMode.CRYSTAL_BOTANICAL.id))

    fun setGlassBackdropMode(mode: GlassBackdropMode) {
        prefs.edit().putString(KEY_GLASS_BACKDROP_MODE, mode.id).apply()
    }

    fun getGlassBackdropOpacity(): Float =
        prefs.getFloat(KEY_GLASS_BACKDROP_OPACITY, 0.55f).coerceIn(0.0f, 1.0f)

    fun setGlassBackdropOpacity(opacity: Float) {
        prefs.edit().putFloat(KEY_GLASS_BACKDROP_OPACITY, opacity.coerceIn(0.0f, 1.0f)).apply()
    }

    fun getGlassBackdropRevision(): Long =
        prefs.getLong(KEY_GLASS_BACKDROP_REV, 0L)

    fun bumpGlassBackdropRevision() {
        prefs.edit().putLong(KEY_GLASS_BACKDROP_REV, getGlassBackdropRevision() + 1L).apply()
    }

    fun isGlassBlurEnabled(): Boolean =
        prefs.getBoolean(KEY_GLASS_BLUR_ENABLED, true)

    fun setGlassBlurEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GLASS_BLUR_ENABLED, enabled).apply()
    }

    fun getAppWhiteBgOverride(packageName: String?): Boolean? {
        val pkg = packageName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val raw = prefs.getString(KEY_WHITE_BG_OVERRIDES, "") ?: ""
        if (raw.isBlank()) return null
        raw.split(';').forEach { entry ->
            val parts = entry.split('=')
            if (parts.size == 2 && parts[0] == pkg) {
                return when (parts[1]) {
                    "1" -> true
                    "0" -> false
                    else -> null
                }
            }
        }
        return null
    }

    fun setAppWhiteBgOverride(packageName: String?, whiteBg: Boolean?) {
        val pkg = packageName?.trim()?.takeIf { it.isNotEmpty() } ?: return
        val map = LinkedHashMap<String, String>()
        val raw = prefs.getString(KEY_WHITE_BG_OVERRIDES, "") ?: ""
        if (raw.isNotBlank()) {
            raw.split(';').forEach { entry ->
                val parts = entry.split('=')
                if (parts.size == 2 && parts[0].isNotBlank()) {
                    map[parts[0]] = parts[1]
                }
            }
        }
        if (whiteBg == null) {
            map.remove(pkg)
        } else {
            map[pkg] = if (whiteBg) "1" else "0"
        }
        val encoded = map.entries.toList().takeLast(40).joinToString(";") { "${it.key}=${it.value}" }
        prefs.edit().putString(KEY_WHITE_BG_OVERRIDES, encoded).apply()
    }

    fun registerChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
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
        private const val KEY_GLASS_BACKDROP_MODE = "glass_backdrop_mode"
        private const val KEY_GLASS_BACKDROP_OPACITY = "glass_backdrop_opacity"
        private const val KEY_GLASS_BACKDROP_REV = "glass_backdrop_rev"
        private const val KEY_GLASS_BLUR_ENABLED = "glass_blur_enabled"
        private const val KEY_WHITE_BG_OVERRIDES = "white_bg_app_overrides"
        private const val KEY_NGRAM_REVISION = "ngram_revision"
        private const val KEY_RECENT_EMOJIS = "recent_emojis"
        private const val KEY_TOUCH_CALIBRATION = "touch_calibration_dp"
        private const val MAX_RECENTS = 32

        private val DEFAULT_RECENTS = listOf("😂", "❤️", "👍", "🔥", "😭", "🙏", "😊", "✨")
    }
}
