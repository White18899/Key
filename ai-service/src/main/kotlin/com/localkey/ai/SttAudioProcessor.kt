package com.localkey.ai

import kotlin.math.abs

/**
 * Signal conditioning and hallucination filtering for 16 kHz mono STT audio.
 */
object SttAudioProcessor {

    private val WHISPER_TAG_REGEX = Regex("""(\([^)]{1,64}\)|\[[^\]]{1,64}\])""")

    /** Subtracts per-frame DC offset to remove hardware mic bias before VAD/ASR. */
    fun removeDcOffset(samples: FloatArray): FloatArray {
        if (samples.isEmpty()) return samples
        var sum = 0.0
        for (s in samples) sum += s
        val mean = (sum / samples.size).toFloat()
        if (abs(mean) < 1e-5f) return samples
        return FloatArray(samples.size) { i -> (samples[i] - mean).coerceIn(-1.0f, 1.0f) }
    }

    /**
     * Extracts the active speech segment window bounded by [paddingFrames] before the first
     * detected speech frame and after the last detected speech frame.
     * Falls back to full clip only when overall peak RMS meets [minFallbackRms].
     */
    fun extractSpeechWindow(
        frames: List<FloatArray>,
        speechFlags: List<Boolean>,
        paddingFrames: Int = 8,
        minFallbackRms: Float = 0.008f
    ): FloatArray {
        if (frames.isEmpty()) return FloatArray(0)
        val firstSpeech = speechFlags.indexOfFirst { it }
        val lastSpeech = speechFlags.indexOfLast { it }

        val startFrame: Int
        val endFrame: Int
        if (firstSpeech >= 0 && lastSpeech >= firstSpeech) {
            startFrame = (firstSpeech - paddingFrames).coerceAtLeast(0)
            endFrame = (lastSpeech + paddingFrames).coerceAtMost(frames.lastIndex)
        } else {
            val peakRms = frames.maxOfOrNull { VadSilenceTracker.computeRms(it) } ?: 0f
            if (peakRms < minFallbackRms) return FloatArray(0)
            startFrame = 0
            endFrame = frames.lastIndex
        }

        var totalSamples = 0
        for (i in startFrame..endFrame) {
            totalSamples += frames[i].size
        }
        val out = FloatArray(totalSamples)
        var offset = 0
        for (i in startFrame..endFrame) {
            val f = frames[i]
            System.arraycopy(f, 0, out, offset, f.size)
            offset += f.size
        }
        return out
    }

    /**
     * Gently normalizes low-level built-in mic audio while refusing near-zero/dead streams
     * that cause Whisper to hallucinate background sound tags.
     */
    fun normalizeGain(
        samples: FloatArray,
        targetPeak: Float = 0.65f,
        minActivePeak: Float = 0.004f,
        maxGain: Float = 10.0f
    ): FloatArray {
        if (samples.isEmpty()) return FloatArray(0)
        var peakAbs = 0f
        for (s in samples) {
            val a = abs(s)
            if (a > peakAbs) peakAbs = a
        }
        if (peakAbs < minActivePeak) return FloatArray(0)
        if (peakAbs >= 0.35f) return samples
        val gain = minOf(targetPeak / peakAbs, maxGain)
        return FloatArray(samples.size) { i -> (samples[i] * gain).coerceIn(-0.98f, 0.98f) }
    }

    /**
     * Strips Whisper non-speech caption artifacts such as `(static)`, `(clippers buzzing)`,
     * `[BLANK_AUDIO]`, or `(music)` so silence/noise hallucinations are never typed.
     */
    fun cleanTranscript(raw: String): String {
        val stripped = WHISPER_TAG_REGEX.replace(raw, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        val hasAlphanumeric = stripped.any { it.isLetterOrDigit() }
        return if (hasAlphanumeric) stripped else ""
    }
}
