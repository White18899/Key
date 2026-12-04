package com.localkey.ai

enum class TtsBackend {
    KOKORO_EN,
    PIPER_HI,
    VITS_JA_OR_OS_FALLBACK
}

data class TtsVoiceProfile(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val languageTag: String,
    val packId: String,
    val backend: TtsBackend,
    val defaultSpeakerId: Int
)

/**
 * Curated Option A voice catalog:
 *  - English (US/UK): Kokoro-82M (af_heart, af_bella, bf_emma, bm_george)
 *  - Hindi: Piper VITS (vits-piper-hi_IN-priyamvada-medium)
 *  - Japanese: Imported VITS pack or Android offline TTS fallback
 */
object TtsVoiceCatalog {

    const val PACK_KOKORO_EN = "kokoro-en"
    const val PACK_PIPER_HI = "piper-hi"
    const val PACK_VITS_JA = "vits-ja"

    val voices: List<TtsVoiceProfile> = listOf(
        TtsVoiceProfile("af_heart", "Heart (US Female)", "Heart · US", "en-US", PACK_KOKORO_EN, TtsBackend.KOKORO_EN, 0),
        TtsVoiceProfile("af_bella", "Bella (US Female)", "Bella · US", "en-US", PACK_KOKORO_EN, TtsBackend.KOKORO_EN, 1),
        TtsVoiceProfile("bf_emma", "Emma (UK Female)", "Emma · UK", "en-GB", PACK_KOKORO_EN, TtsBackend.KOKORO_EN, 2),
        TtsVoiceProfile("bm_george", "George (UK Male)", "George · UK", "en-GB", PACK_KOKORO_EN, TtsBackend.KOKORO_EN, 3),
        TtsVoiceProfile("hi_priyamvada", "Priyamvada (Hindi Female)", "Priyamvada · HI", "hi-IN", PACK_PIPER_HI, TtsBackend.PIPER_HI, 0),
        TtsVoiceProfile("ja_vits", "Japanese (VITS / Offline)", "JA · VITS", "ja-JP", PACK_VITS_JA, TtsBackend.VITS_JA_OR_OS_FALLBACK, 0),
        TtsVoiceProfile("ja_fallback", "Japanese (OS Offline TTS)", "JA · OS", "ja-JP", PACK_VITS_JA, TtsBackend.VITS_JA_OR_OS_FALLBACK, 0)
    )

    fun resolve(voiceId: String): TtsVoiceProfile =
        voices.firstOrNull { it.id.equals(voiceId.trim(), ignoreCase = true) } ?: voices.first()

    fun shortLabel(voiceId: String): String = resolve(voiceId).shortLabel
}
