package com.localkey.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VadSilenceTrackerTest {

    @Test
    fun triggersAutoStopAfterPostSpeechSilenceOrInitialTimeout() {
        var now = 10_000L
        val tracker = VadSilenceTracker(
            postSpeechSilenceMs = 2_000L,
            initialNoSpeechTimeoutMs = 6_000L,
            nowProvider = { now }
        )

        val quietFrame = FloatArray(512) { 0.001f }
        val loudFrame = FloatArray(512) { 0.1f }

        // Initial silence < 6s -> keep waiting
        now += 3_000L
        assertEquals(VadDecision.WAITING_FOR_SPEECH, tracker.update(quietFrame, sileroSpeechDetected = false))
        assertFalse(tracker.isCurrentlySpeaking)

        // Speech detected
        now += 500L
        assertEquals(VadDecision.SPEECH_ACTIVE, tracker.update(loudFrame, sileroSpeechDetected = true))
        assertTrue(tracker.isCurrentlySpeaking)

        // Short pause (1.0s < 2.0s) -> keep active
        now += 1_000L
        assertEquals(VadDecision.SPEECH_ACTIVE, tracker.update(quietFrame, sileroSpeechDetected = false))

        // Pause exceeds 2.0s -> auto-stop
        now += 1_100L
        assertEquals(VadDecision.STOP_SILENCE_AFTER_SPEECH, tracker.update(quietFrame, sileroSpeechDetected = false))

        // Reset and test initial timeout without any speech
        tracker.reset()
        now += 6_100L
        assertEquals(VadDecision.STOP_INITIAL_TIMEOUT, tracker.update(quietFrame, sileroSpeechDetected = false))
    }

    @Test
    fun defaultPostSpeechSilenceIsFastUnderOneSecond() {
        var now = 1_000L
        val fastTracker = VadSilenceTracker(nowProvider = { now })
        val loud = FloatArray(512) { 0.1f }
        val quiet = FloatArray(512) { 0.001f }

        assertEquals(VadDecision.SPEECH_ACTIVE, fastTracker.update(loud, sileroSpeechDetected = true))
        now += 1_000L
        assertEquals(VadDecision.STOP_SILENCE_AFTER_SPEECH, fastTracker.update(quiet, sileroSpeechDetected = false))
    }
}
