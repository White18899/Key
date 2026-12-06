package com.localkey.ime.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveHitboxTrackerTest {

    @Test
    fun coreHitsStayExactWhileBorderHitsBiasTowardLikelyNextKey() {
        val tracker = AdaptiveHitboxTracker()
        // Simulate 'e' and 'r' side by side (width 100px each, gap 4px)
        val keyE = AdaptiveHitboxTracker.KeyBounds(0, "e", KeyRole.CHAR, 0, 4, 0f, 0f, 98f, 100f)
        val keyR = AdaptiveHitboxTracker.KeyBounds(1, "r", KeyRole.CHAR, 0, 4, 102f, 0f, 200f, 100f)
        val keys = listOf(keyE, keyR)

        // Core hit on 'r' stays 'r' even if 'e' is heavily favored
        tracker.nextCharBoosts = mapOf('e' to 1.0f)
        assertEquals(1, tracker.resolveKeyIndex(150f, 50f, keys, density = 2f, applyAdaptiveBias = true))

        // Dead-center gap / right border between 'e' and 'r' (x = 100.5, slightly on 'r' side)
        // resolves to 'e' when 'e' is strongly predicted next
        assertEquals(0, tracker.resolveKeyIndex(100.5f, 50f, keys, density = 2f, applyAdaptiveBias = true))
    }

    @Test
    fun calibrationShiftsOffsetGraduallyWithinSafeBounds() {
        val tracker = AdaptiveHitboxTracker()
        repeat(15) {
            tracker.recordCorrectionSample("e", 12f, -3f)
        }
        val offset = tracker.exportOffsets()["e"]!!
        assertTrue("Expected clamped dx <= 6dp, got ${offset.first}", offset.first in 3f..6f)
        assertTrue("Expected clamped dy >= -6dp, got ${offset.second}", offset.second in -6f..0f)
    }
}
