package com.localkey.ime.ui.vitro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VitroOpticsTest {

    @Test
    fun blurTapsNormalizeWeightsToUnity() {
        val taps = VitroBlurTaps()
        taps.prepare(VitroOptics.blurSigma(2.5f * 3f))
        assertTrue(taps.count > 0)
        var total = taps.centre
        for (i in 0 until taps.count) {
            total += 2f * taps.taps[i * 2 + 1]
        }
        assertEquals(1f, total, 0.01f)
    }

    @Test
    fun darkBendLiftsBlacksAndHoldsHighlights() {
        val nearBlack = VitroOptics.darkBend(0.0f)
        val highlight = VitroOptics.darkBend(0.95f)
        assertTrue("Expected positive black lift, got $nearBlack", nearBlack > 0.1f)
        assertTrue("Expected negative highlight hold, got $highlight", highlight < -0.3f)
    }

    @Test
    fun glassShadeStaysWithinUnitChannelBounds() {
        val shade = VitroGlassShade(
            saturation = 1.1f,
            veil = 0.5f,
            darkness = 1f,
            tintRed = 0.1f,
            tintGreen = 0.2f,
            tintBlue = 0.3f,
            tintStrength = 0.15f,
            dimming = 0.14f
        )
        val sample = floatArrayOf(0.85f, 0.25f, 0.25f)
        shade.through(sample)
        for (c in sample) {
            assertTrue("Channel out of bounds: $c", c in 0f..1f)
        }
    }

    @Test
    fun presetsPreserveVitroDefaults() {
        assertEquals(2.5f, VitroGlass.Regular.blurRadiusDp, 0.001f)
        assertEquals(12f, VitroGlass.Regular.refractionHeightDp, 0.001f)
        assertEquals(26f, VitroGlass.Regular.refractionAmountDp, 0.001f)
        assertEquals(-45f, VitroGlass.Regular.lightAngle, 0.001f)
        assertTrue(VitroGlass.Identity.isIdentity)
        assertEquals(VitroAppearance.Dark, VitroGlass.Dock.appearance)
    }
}
