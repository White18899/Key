package com.localkey.storage.ime

import android.content.Context
import android.content.SharedPreferences

enum class KeyboardTheme(val id: String, val displayName: String) {
    MATERIAL_OBSIDIAN("obsidian", "Material Obsidian"),
    AMOLED_BLACK("amoled", "AMOLED Pure Black"),
    MINIMAL_BORDERLESS("borderless", "Minimal Borderless");

    companion object {
        fun fromId(id: String?): KeyboardTheme =
            entries.firstOrNull { it.id == id } ?: MATERIAL_OBSIDIAN
    }
}

/**
 * Shared preferences for keyboard theme, 5th number row toggle, and recent emojis.
 */
class ImePreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getTheme(): KeyboardTheme =
        KeyboardTheme.fromId(prefs.getString(KEY_THEME, KeyboardTheme.MATERIAL_OBSIDIAN.id))

    fun setTheme(theme: KeyboardTheme) {
        prefs.edit().putString(KEY_THEME, theme.id).apply()
    }

    fun isNumberRowEnabled(): Boolean =
        prefs.getBoolean(KEY_NUMBER_ROW, true)

    fun setNumberRowEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NUMBER_ROW, enabled).apply()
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

    companion object {
        private const val PREFS_NAME = "localkey_ime_prefs"
        private const val KEY_THEME = "keyboard_theme"
        private const val KEY_NUMBER_ROW = "show_number_row"
        private const val KEY_RECENT_EMOJIS = "recent_emojis"
        private const val MAX_RECENTS = 32

        private val DEFAULT_RECENTS = listOf("😂", "❤️", "👍", "🔥", "😭", "🙏", "😊", "✨")
    }
}
