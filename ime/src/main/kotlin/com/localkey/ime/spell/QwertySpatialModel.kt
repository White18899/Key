package com.localkey.ime.spell

import kotlin.math.hypot

/**
 * Physical QWERTY key geometry used to weight adjacent-key typing slips much lower
 * than distant substitutions when ranking corrections.
 */
object QwertySpatialModel {

    private data class KeyPos(val row: Float, val col: Float)

    private val keyPositions: Map<Char, KeyPos> = buildMap {
        val row0 = "qwertyuiop"
        val row1 = "asdfghjkl"
        val row2 = "zxcvbnm"
        row0.forEachIndexed { i, c -> put(c, KeyPos(0f, i.toFloat())) }
        row1.forEachIndexed { i, c -> put(c, KeyPos(1f, i + 0.35f)) }
        row2.forEachIndexed { i, c -> put(c, KeyPos(2f, i + 1.05f)) }
    }

    fun distance(a: Char, b: Char): Float {
        val la = a.lowercaseChar()
        val lb = b.lowercaseChar()
        if (la == lb) return 0f
        val pa = keyPositions[la] ?: return 3f
        val pb = keyPositions[lb] ?: return 3f
        return hypot(pa.row - pb.row, pa.col - pb.col)
    }

    fun isNeighbor(a: Char, b: Char): Boolean = distance(a, b) in 0.01f..1.35f

    /**
     * Weighted character substitution cost:
     *  - exact char = 0.0
     *  - adjacent key = 0.35
     *  - near key (<= 2.0 keys) = 0.72
     *  - distant key = 1.18
     */
    fun substitutionCost(a: Char, b: Char): Double {
        val d = distance(a, b)
        return when {
            d == 0f -> 0.0
            d <= 1.35f -> 0.35
            d <= 2.05f -> 0.72
            else -> 1.18
        }
    }
}
