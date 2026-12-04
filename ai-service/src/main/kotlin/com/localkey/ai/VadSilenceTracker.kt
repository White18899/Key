package com.localkey.ai

import kotlin.math.sqrt

enum class VadDecision {
    WAITING_FOR_SPEECH,
    SPEECH_ACTIVE,
    STOP_SILENCE_AFTER_SPEECH,
    STOP_INITIAL_TIMEOUT
}

/**
 * Pure-Kotlin state machine coordinating Silero VAD (or energy threshold fallback)
 * with auto-stop timers:
 *  - 2.0s silence after speech ends -> auto-stop & commit
 *  - 6.0s initial silence without speech -> auto-stop
 */
class VadSilenceTracker(
    private val postSpeechSilenceMs: Long = DEFAULT_POST_SPEECH_SILENCE_MS,
    private val initialNoSpeechTimeoutMs: Long = DEFAULT_INITIAL_TIMEOUT_MS,
    private val fallbackRmsThreshold: Float = DEFAULT_RMS_THRESHOLD,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    private var startMs: Long = nowProvider()
    private var hasSeenSpeech = false
    private var lastSpeechMs: Long = startMs
    var isCurrentlySpeaking: Boolean = false
        private set

    fun reset() {
        startMs = nowProvider()
        hasSeenSpeech = false
        lastSpeechMs = startMs
        isCurrentlySpeaking = false
    }

    fun update(samples: FloatArray, sileroSpeechDetected: Boolean?): VadDecision {
        val now = nowProvider()
        val rms = computeRms(samples)
        val speechActive = (sileroSpeechDetected == true) || (rms >= fallbackRmsThreshold)

        if (speechActive) {
            hasSeenSpeech = true
            lastSpeechMs = now
            isCurrentlySpeaking = true
            return VadDecision.SPEECH_ACTIVE
        }

        isCurrentlySpeaking = false
        return if (hasSeenSpeech) {
            if ((now - lastSpeechMs) >= postSpeechSilenceMs) {
                VadDecision.STOP_SILENCE_AFTER_SPEECH
            } else {
                VadDecision.SPEECH_ACTIVE
            }
        } else {
            if ((now - startMs) >= initialNoSpeechTimeoutMs) {
                VadDecision.STOP_INITIAL_TIMEOUT
            } else {
                VadDecision.WAITING_FOR_SPEECH
            }
        }
    }

    companion object {
        const val DEFAULT_POST_SPEECH_SILENCE_MS = 2_000L
        const val DEFAULT_INITIAL_TIMEOUT_MS = 10_000L
        const val DEFAULT_RMS_THRESHOLD = 0.012f

        fun computeRms(samples: FloatArray): Float {
            if (samples.isEmpty()) return 0f
            var sumSq = 0.0
            for (s in samples) {
                sumSq += s * s
            }
            return sqrt(sumSq / samples.size).toFloat()
        }
    }
}
