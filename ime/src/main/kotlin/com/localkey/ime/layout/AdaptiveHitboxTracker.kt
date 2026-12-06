package com.localkey.ime.layout

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Spatial target resolver that combines:
 *  - Subtle upward thumb-parallax compensation on upper rows
 *  - Per-key personal tap offset calibration
 *  - Probabilistic border expansion toward likely next characters from SymSpell
 */
class AdaptiveHitboxTracker(
    initialOffsetsDp: Map<String, Pair<Float, Float>> = emptyMap()
) {
    data class KeyBounds(
        val index: Int,
        val id: String,
        val role: KeyRole,
        val rowIndex: Int,
        val totalRows: Int,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    ) {
        val centerX: Float get() = (left + right) * 0.5f
        val centerY: Float get() = (top + bottom) * 0.5f
        val width: Float get() = (right - left).coerceAtLeast(1f)
        val height: Float get() = (bottom - top).coerceAtLeast(1f)
    }

    private val offsetsDp = LinkedHashMap<String, Pair<Float, Float>>(initialOffsetsDp)

    @Volatile
    var nextCharBoosts: Map<Char, Float> = emptyMap()

    fun updateOffsets(saved: Map<String, Pair<Float, Float>>) {
        offsetsDp.clear()
        offsetsDp.putAll(saved)
    }

    fun exportOffsets(): Map<String, Pair<Float, Float>> = LinkedHashMap(offsetsDp)

    /**
     * Records a private calibration sample when an intended [intendedKey] replaced an accidental
     * tap at ([deltaXFromCenterDp], [deltaYFromCenterDp]) dp from that key's center.
     */
    fun recordCorrectionSample(intendedKey: String, deltaXFromCenterDp: Float, deltaYFromCenterDp: Float) {
        val key = intendedKey.lowercase()
        val prev = offsetsDp[key] ?: (0f to 0f)
        val newDx = (prev.first * 0.82f + deltaXFromCenterDp.coerceIn(-8f, 8f) * 0.18f).coerceIn(-6f, 6f)
        val newDy = (prev.second * 0.82f + deltaYFromCenterDp.coerceIn(-8f, 8f) * 0.18f).coerceIn(-6f, 6f)
        offsetsDp[key] = newDx to newDy
    }

    /**
     * Resolves the best target key index for a tap at ([x], [y]) in grid pixel coordinates.
     */
    fun resolveKeyIndex(
        x: Float,
        y: Float,
        keys: List<KeyBounds>,
        density: Float,
        applyAdaptiveBias: Boolean
    ): Int? {
        if (keys.isEmpty()) return null
        val d = density.coerceAtLeast(1f)
        val rowTolerancePx = 7.5f * d

        // Fast core hit test: clear interior hits always win cleanly without overriding intent
        for (k in keys) {
            val adjY = y - parallaxBiasPx(k.rowIndex, k.totalRows, d, applyAdaptiveBias)
            val coreInsetX = min(k.width * 0.22f, 7f * d)
            val coreInsetY = min(k.height * 0.18f, 6f * d)
            if (x >= k.left + coreInsetX && x <= k.right - coreInsetX &&
                adjY >= k.top + coreInsetY && adjY <= k.bottom - coreInsetY
            ) {
                return k.index
            }
        }

        // Ambiguous border/gap hit: score nearby candidates with personal offset + next-char boost
        var bestIdx: Int? = null
        var bestScore = Float.MAX_VALUE
        val boosts = if (applyAdaptiveBias) nextCharBoosts else emptyMap()

        for (k in keys) {
            val adjY = y - parallaxBiasPx(k.rowIndex, k.totalRows, d, applyAdaptiveBias)
            if (adjY < k.top - rowTolerancePx || adjY > k.bottom + rowTolerancePx) continue

            val learned = offsetsDp[k.id.lowercase()]
            val targetX = k.centerX + (learned?.first ?: 0f) * d
            val targetY = k.centerY + (learned?.second ?: 0f) * d

            val clampedX = x.coerceIn(k.left, k.right)
            val clampedY = adjY.coerceIn(k.top, k.bottom)
            val outsideDist = hypot(x - clampedX, adjY - clampedY)
            val centerDist = hypot(x - targetX, adjY - targetY)

            val likelihood = if (k.role == KeyRole.CHAR && k.id.length == 1) {
                boosts[k.id[0].lowercaseChar()] ?: 0f
            } else {
                0f
            }
            val adaptiveBonusPx = likelihood * min(k.width * 0.16f, 5.5f * d)
            val score = outsideDist * 2.5f + centerDist - adaptiveBonusPx

            if (score < bestScore) {
                bestScore = score
                bestIdx = k.index
            }
        }

        if (bestIdx != null) return bestIdx

        // Fallback if touch started outside row vertical bounds
        var fallbackIdx: Int? = null
        var fallbackDist = Float.MAX_VALUE
        for (k in keys) {
            val dist = hypot(x - k.centerX, y - k.centerY)
            if (dist < fallbackDist) {
                fallbackDist = dist
                fallbackIdx = k.index
            }
        }
        return fallbackIdx
    }

    private fun parallaxBiasPx(rowIndex: Int, totalRows: Int, density: Float, enabled: Boolean): Float {
        if (!enabled || totalRows <= 1 || rowIndex >= totalRows - 1) return 0f
        // Upper rows get slight ~2.2dp upward touch correction to counter thumb angle
        return 2.2f * density
    }
}
