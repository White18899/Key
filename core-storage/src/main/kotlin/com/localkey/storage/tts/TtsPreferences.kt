package com.localkey.storage.tts

import android.content.Context
import android.content.SharedPreferences

/**
 * Shared preferences for TTS voice selection, replay cache policy, and LLM profile.
 */
class TtsPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getSelectedVoiceId(): String =
        prefs.getString(KEY_VOICE_ID, DEFAULT_VOICE_ID) ?: DEFAULT_VOICE_ID

    fun setSelectedVoiceId(voiceId: String) {
        prefs.edit().putString(KEY_VOICE_ID, voiceId).apply()
    }

    fun isReplayCacheEnabled(): Boolean =
        prefs.getBoolean(KEY_REPLAY_CACHE_ENABLED, false)

    fun setReplayCacheEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REPLAY_CACHE_ENABLED, enabled).apply()
    }

    companion object {
        private const val PREFS_NAME = "localkey_tts_prefs"
        private const val KEY_VOICE_ID = "selected_voice_id"
        private const val KEY_REPLAY_CACHE_ENABLED = "replay_cache_enabled"
        const val DEFAULT_VOICE_ID = "af_heart"
    }
}
