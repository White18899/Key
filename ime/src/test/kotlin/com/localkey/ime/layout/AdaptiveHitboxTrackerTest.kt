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

    @Test
    fun edgeInsetMarginTapsOnHomeRowResolveToAAndL() {
        val tracker = AdaptiveHitboxTracker()
        val keyQ = AdaptiveHitboxTracker.KeyBounds(0, "q", KeyRole.CHAR, 0, 4, 0f, 0f, 96f, 90f)
        val keyA = AdaptiveHitboxTracker.KeyBounds(1, "a", KeyRole.CHAR, 1, 4, 50f, 108f, 146f, 198f)
        val keyL = AdaptiveHitboxTracker.KeyBounds(2, "l", KeyRole.CHAR, 1, 4, 854f, 108f, 950f, 198f)
        val keys = listOf(keyQ, keyA, keyL)

        // Tap inside the 0.5u outer left margin of row 2 hits 'a', and right margin hits 'l'
        assertEquals(1, tracker.resolveKeyIndex(16f, 155f, keys, density = 2f, applyAdaptiveBias = true))
        assertEquals(2, tracker.resolveKeyIndex(984f, 155f, keys, density = 2f, applyAdaptiveBias = true))
    }
}
