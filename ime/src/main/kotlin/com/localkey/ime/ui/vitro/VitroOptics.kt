package com.localkey.ime.ui.vitro

import android.graphics.Color
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

enum class VitroAppearance {
    Automatic,
    Light,
    Dark
}

/**
 * Immutable Liquid Glass configuration modeled directly on `itshedimisawi/vitro`'s
 * iOS 26 calibrated glass material parameters.
 */
data class VitroGlass(
    val blurRadiusDp: Float,
    val refractionHeightDp: Float,
    val refractionAmountDp: Float,
    val dispersion: Float,
    val magnification: Float,
    val saturation: Float,
    val brightness: Float,
    val appearance: VitroAppearance,
    val tintColor: Int,
    val tintAlpha: Float,
    val dimming: Float,
    val lightAngle: Float,
    val highlightIntensity: Float,
    val shadowRadiusDp: Float,
    val shadowOffsetDp: Float,
    val shadowOpacity: Float,
    val isInteractive: Boolean,
    val isIdentity: Boolean = false
) {
    fun tint(colorInt: Int, alpha: Float = Color.alpha(colorInt) / 255f): VitroGlass =
        copy(tintColor = colorInt, tintAlpha = alpha.coerceIn(0f, 1f))

    fun interactive(enabled: Boolean = true): VitroGlass =
        copy(isInteractive = enabled)

    fun dimmed(opacity: Float = 0.35f): VitroGlass =
        copy(dimming = opacity.coerceIn(0f, 1f))

    companion object {
        val Regular: VitroGlass = VitroGlass(
            blurRadiusDp = 2.5f,
            refractionHeightDp = 12f,
            refractionAmountDp = 26f,
            dispersion = 0f,
            magnification = 1f,
            saturation = 1.1f,
            brightness = 0.5f,
            appearance = VitroAppearance.Automatic,
            tintColor = Color.TRANSPARENT,
            tintAlpha = 0f,
            dimming = 0f,
            lightAngle = -45f,
            highlightIntensity = 1f,
            shadowRadiusDp = 30f,
            shadowOffsetDp = 8f,
            shadowOpacity = 0.16f,
            isInteractive = false
        )

        val Clear: VitroGlass = Regular.copy(
            blurRadiusDp = 2f,
            saturation = 1f,
            brightness = 0.1f
        )

        val Identity: VitroGlass = Regular.copy(isIdentity = true)

        /** Tuned for the IME floating dock rim: strong curved optical bending, subtle prism edge. */
        val Dock: VitroGlass = Clear.copy(
            blurRadiusDp = 2.5f,
            refractionHeightDp = 16f,
            refractionAmountDp = 28f,
            dispersion = 0.04f,
            saturation = 1.12f,
            brightness = 0.30f,
            appearance = VitroAppearance.Dark,
            dimming = 0.08f,
            highlightIntensity = 0.95f
        )

        /** Tuned for hero toolbar capsules ("AI", quick-reply bar, banners). */
        val HeroCapsule: VitroGlass = Regular.copy(
            blurRadiusDp = 2.2f,
            refractionHeightDp = 11f,
            refractionAmountDp = 22f,
            dispersion = 0.035f,
            brightness = 0.42f,
            appearance = VitroAppearance.Dark,
            dimming = 0.14f,
            highlightIntensity = 0.92f,
            shadowRadiusDp = 14f,
            shadowOffsetDp = 4f,
            shadowOpacity = 0.18f
        )
    }
}

/**
 * Calibrated iOS 26 Liquid Glass optical constants ported from `itshedimisawi/vitro` (`Optics.kt`).
 */
object VitroOptics {
    const val LightVeil = 1.32f
    const val LightFade = 1.34f
    const val LightWash = 0.58f
    const val DarkGain = 0.08f
    const val DarkVivid = 0.18f
    const val DarkLift = 0.19f
    const val DarkShade = 1f
    const val DarkKnee = 0.33f
    const val DarkShadow = 0.15f
    const val DarkRimGain = 0.35f
    const val DarkRimLift = 0.12f
    const val LightRim = 0.91f
    const val LightRimVivid = 0.2f
    const val DarkRimVivid = 0.58f
    const val RimFloor = 0.11f
    const val PressGlow = 0.05f
    const val PressGlowPerGrowth = 0.35f

    const val TintStrength = 0.85f
    const val BlurSigmaPerRadius = 0.57735f
    const val BlurSigmaBase = 0.5f
    const val BlurReach = 3f
    const val MinMagnification = 0.5f

    val LumaWeights = floatArrayOf(0.2126f, 0.7152f, 0.0722f)

    fun blurSigma(radiusPx: Float): Float = radiusPx * BlurSigmaPerRadius + BlurSigmaBase

    fun darkBend(brightness: Float): Float =
        DarkLift * (1f - brightness).pow(16) - DarkShade * max(brightness - DarkKnee, 0f).pow(1.5f)

    fun shownScale(magnification: Float): Float = magnification.coerceAtLeast(MinMagnification)

    fun lightDirection(angleDeg: Float): Pair<Float, Float> {
        val radians = Math.toRadians(angleDeg.toDouble())
        return sin(radians).toFloat() to -cos(radians).toFloat()
    }
}

/**
 * Software shade evaluation matching the shader's colour curve for fallbacks and tone checks.
 */
data class VitroGlassShade(
    val saturation: Float,
    val veil: Float,
    val darkness: Float,
    val tintRed: Float,
    val tintGreen: Float,
    val tintBlue: Float,
    val tintStrength: Float,
    val dimming: Float
) {
    fun through(color: FloatArray) {
        val grey = color[0] * VitroOptics.LumaWeights[0] +
            color[1] * VitroOptics.LumaWeights[1] +
            color[2] * VitroOptics.LumaWeights[2]
        var luma = 0f
        for (channel in 0..2) {
            color[channel] = max(grey + (color[channel] - grey) * saturation, 0f)
            luma += color[channel] * VitroOptics.LumaWeights[channel]
        }
        luma = min(luma, 1f)
        for (channel in 0..2) {
            val value = color[channel]
            var pale = value * (1f + veil)
            var deep = pale
            if (veil >= 0f) {
                pale = value + (luma - value) * VitroOptics.LightWash * veil +
                    veil * (VitroOptics.LightVeil - VitroOptics.LightFade * luma)
                val vivid = max(luma + (value - luma) * (1f + VitroOptics.DarkVivid * veil), 0f)
                deep = max(vivid * (1f + VitroOptics.DarkGain * veil) + veil * VitroOptics.darkBend(luma), 0f)
            }
            val veiled = pale + (deep - pale) * darkness
            val tinted = veiled + (tintChannel(channel) - veiled) * tintStrength
            color[channel] = (tinted * (1f - dimming)).coerceIn(0f, 1f)
        }
    }

    private fun tintChannel(channel: Int): Float = when (channel) {
        0 -> tintRed
        1 -> tintGreen
        else -> tintBlue
    }
}
