package com.localkey.ime.ui.vitro

import kotlin.math.ceil
import kotlin.math.exp

/**
 * Separable Gaussian tap schedule reaching 3 standard deviations out (`itshedimisawi/vitro`),
 * pairing bilinear sub-pixel sample offsets so each tap covers two adjacent texels cleanly.
 */
class VitroBlurTaps {
    var count: Int = 0
        private set
    var centre: Float = 1f
        private set
    val taps: FloatArray = FloatArray(VitroShaders.MaxBlurTaps * 2)

    private var sigma = -1f

    fun prepare(sigma: Float) {
        val clamped = sigma.coerceAtLeast(0f)
        if (clamped == this.sigma) return
        this.sigma = clamped
        taps.fill(0f)
        val radius = if (clamped > 0f) ceil(3f * clamped).toInt() else 0
        if (radius == 0) {
            count = 0
            centre = 1f
            return
        }
        val weight = { x: Int -> if (x > radius) 0f else exp(-(x * x) / (2f * clamped * clamped)) }
        var total = weight(0)
        for (x in 1..radius) total += 2f * weight(x)
        centre = weight(0) / total
        count = 0
        var x = 1
        while (x <= radius && count < VitroShaders.MaxBlurTaps) {
            val near = weight(x)
            val far = weight(x + 1)
            taps[count * 2] = (x * near + (x + 1) * far) / (near + far)
            taps[count * 2 + 1] = (near + far) / total
            count++
            x += 2
        }
    }
}
