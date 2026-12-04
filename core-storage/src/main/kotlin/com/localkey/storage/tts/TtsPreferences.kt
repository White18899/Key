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

    fun getSpeechSpeed(): Float =
        prefs.getFloat(KEY_SPEECH_SPEED, DEFAULT_SPEECH_SPEED).coerceIn(0.75f, 1.5f)

    fun setSpeechSpeed(speed: Float) {
        prefs.edit().putFloat(KEY_SPEECH_SPEED, speed.coerceIn(0.75f, 1.5f)).apply()
    }

    companion object {
        private const val PREFS_NAME = "localkey_tts_prefs"
        private const val KEY_VOICE_ID = "selected_voice_id"
        private const val KEY_REPLAY_CACHE_ENABLED = "replay_cache_enabled"
        private const val KEY_SPEECH_SPEED = "tts_speech_speed"
        const val DEFAULT_VOICE_ID = "af_heart"
        const val DEFAULT_SPEECH_SPEED = 1.0f
        val SPEED_PRESETS = listOf(0.85f, 1.0f, 1.2f)

        fun nextSpeed(current: Float): Float {
            val idx = SPEED_PRESETS.indexOfFirst { kotlin.math.abs(it - current) < 0.05f }
            return if (idx < 0) 1.0f else SPEED_PRESETS[(idx + 1) % SPEED_PRESETS.size]
        }

        fun formatSpeed(speed: Float): String = when {
            kotlin.math.abs(speed - 0.85f) < 0.05f -> "0.85x"
            kotlin.math.abs(speed - 1.2f) < 0.05f -> "1.2x"
            else -> "1.0x"
        }
    }
}
