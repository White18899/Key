package com.localkey.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SttAudioProcessorTest {

    @Test
    fun extractsSpeechWindowAndNormalizesLowMicGain() {
        val silent = FloatArray(512) { 0.0005f }
        val speech = FloatArray(512) { i -> if (i % 2 == 0) 0.05f else -0.05f }
        val frames = listOf(silent, silent, silent, speech, speech, silent, silent, silent, silent, silent)
        val flags = listOf(false, false, false, true, true, false, false, false, false, false)

        val trimmed = SttAudioProcessor.extractSpeechWindow(frames, flags, paddingFrames = 1)
        // Frame indices 2..5 => 4 frames * 512 samples = 2048 samples
        assertEquals(2048, trimmed.size)

        val normalized = SttAudioProcessor.normalizeGain(trimmed)
        assertTrue(normalized.isNotEmpty())
        val peak = normalized.maxOf { kotlin.math.abs(it) }
        assertTrue("Expected boosted peak near 0.5-0.65, got $peak", peak in 0.45f..0.70f)
    }

    @Test
    fun rejectsNearZeroAudioAndStripsWhisperSoundEffectTags() {
        val deadFrames = listOf(FloatArray(512) { 0.0002f }, FloatArray(512) { -0.0002f })
        val empty = SttAudioProcessor.extractSpeechWindow(deadFrames, listOf(false, false))
        assertEquals(0, empty.size)
        assertEquals(0, SttAudioProcessor.normalizeGain(FloatArray(512) { 0.001f }).size)

        assertEquals("", SttAudioProcessor.cleanTranscript("(static) (clippers buzzing)"))
        assertEquals("", SttAudioProcessor.cleanTranscript(" [BLANK_AUDIO] (music) "))
        assertEquals("Hello world", SttAudioProcessor.cleanTranscript("(static) Hello world [snicker]"))
    }

    @Test
    fun streamingAgcBoostsQuietSpeechWithoutBoostingAmbientSilence() {
        val agc = SttAudioProcessor.StreamingAgc()
        val roomNoise = FloatArray(512) { 0.0003f }
        val quietSpeech = FloatArray(512) { i -> if (i % 2 == 0) 0.006f else -0.006f }

        val noiseOut = agc.process(roomNoise)
        assertTrue(VadSilenceTracker.computeRms(noiseOut) < 0.001f)

        var lastRms = 0f
        repeat(6) {
            lastRms = VadSilenceTracker.computeRms(agc.process(quietSpeech))
        }
        assertTrue("Expected AGC to lift quiet 0.006 speech above 0.04, got $lastRms", lastRms >= 0.04f)
    }
}
