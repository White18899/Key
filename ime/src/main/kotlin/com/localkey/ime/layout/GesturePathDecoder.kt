package com.localkey.ime.layout

import com.localkey.ime.spell.SuggestionCandidate
import com.localkey.ime.spell.SymSpellEngine
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin offline glide/swipe decoder matching a finger polyline against
 * keyboard key centers using resampled monotonic alignment, corner coverage,
 * arc-length consistency, and SymSpell frequency + bigram priors.
 */
object GesturePathDecoder {

    data class PathPoint(
        val x: Float,
        val y: Float,
        val tMs: Long = 0L
    )

    private const val RESAMPLE_COUNT = 28

    fun decode(
        points: List<PathPoint>,
        charKeyCenters: Map<Char, Pair<Float, Float>>,
        keyWidthPx: Float,
        spellEngine: SymSpellEngine,
        previousWord: String? = null,
        limit: Int = 3
    ): List<SuggestionCandidate> {
        if (points.size < 2 || charKeyCenters.isEmpty() || keyWidthPx <= 1f) return emptyList()

        val resampled = resamplePath(points, RESAMPLE_COUNT)
        if (resampled.size < 2) return emptyList()

        val firstPt = resampled.first()
        val lastPt = resampled.last()
        val startChars = nearbyChars(firstPt, charKeyCenters, keyWidthPx, maxRadiusKeys = 1.35f)
        val endChars = nearbyChars(lastPt, charKeyCenters, keyWidthPx, maxRadiusKeys = 1.35f)
        if (startChars.isEmpty() || endChars.isEmpty()) return emptyList()

        val candidates = spellEngine.swipeCandidates(
            startChars = startChars.keys,
            endChars = endChars.keys,
            previousWord = previousWord,
            maxWords = 280
        )
        if (candidates.isEmpty()) return emptyList()

        val actualArcKeys = arcLength(resampled) / keyWidthPx
        val salientPoints = extractSalientPoints(resampled, keyWidthPx)

        val scored = ArrayList<SuggestionCandidate>(candidates.size)
        for (entry in candidates) {
            val word = entry.word
            val collapsed = collapseRepeats(word)
            if (collapsed.isEmpty()) continue

            val startAnchorDist = startChars[word.first()] ?: 1.6f
            val endAnchorDist = endChars[word.last()] ?: 1.6f

            val alignmentAvgDist = computeMonotonicAlignmentCost(
                collapsed = collapsed,
                path = resampled,
                centers = charKeyCenters,
                keyWidthPx = keyWidthPx
            )
            if (alignmentAvgDist > 1.85f) continue

            val idealArcKeys = computeIdealArcKeys(collapsed, charKeyCenters, keyWidthPx)
            val cornerDetourLoss = computeCornerDetourLoss(
                collapsed = collapsed,
                salientPoints = salientPoints,
                centers = charKeyCenters,
                keyWidthPx = keyWidthPx
            )
            val lengthDiffKeys = abs(actualArcKeys - idealArcKeys)
            val lengthPenalty = (lengthDiffKeys - 0.85f).coerceAtLeast(0f) * 1.15f
            val repeatHintPenalty = if (word.length != collapsed.length && actualArcKeys < 0.7f) 0.45f else 0f

            val spatialPenalty =
                alignmentAvgDist * 5.8 +
                    (startAnchorDist + endAnchorDist) * 3.1 +
                    cornerDetourLoss * 4.2 +
                    lengthPenalty * 1.6 +
                    repeatHintPenalty

            val totalScore = entry.baseScore - spatialPenalty
            scored.add(
                SuggestionCandidate(
                    text = word,
                    editDistance = 0,
                    score = totalScore,
                    isCorrection = false
                )
            )
        }

        return scored
            .sortedByDescending { it.score }
            .take(limit)
    }

    private fun nearbyChars(
        pt: PathPoint,
        centers: Map<Char, Pair<Float, Float>>,
        keyWidthPx: Float,
        maxRadiusKeys: Float
    ): Map<Char, Float> {
        val ranked = ArrayList<Pair<Char, Float>>(centers.size)
        for ((ch, center) in centers) {
            val dKeys = hypot(pt.x - center.first, pt.y - center.second) / keyWidthPx
            if (dKeys <= maxRadiusKeys) {
                ranked.add(ch to dKeys)
            }
        }
        if (ranked.isEmpty()) {
            var nearestChar: Char? = null
            var bestDist = Float.MAX_VALUE
            for ((ch, center) in centers) {
                val dKeys = hypot(pt.x - center.first, pt.y - center.second) / keyWidthPx
                if (dKeys < bestDist) {
                    bestDist = dKeys
                    nearestChar = ch
                }
            }
            return if (nearestChar != null) mapOf(nearestChar to bestDist) else emptyMap()
        }
        ranked.sortBy { it.second }
        val limitCount = min(4, ranked.size)
        val out = LinkedHashMap<Char, Float>(limitCount)
        for (i in 0 until limitCount) {
            out[ranked[i].first] = ranked[i].second
        }
        return out
    }

    private fun collapseRepeats(word: String): String {
        if (word.length <= 1) return word
        val sb = StringBuilder(word.length)
        var prev = '\u0000'
        for (ch in word) {
            if (ch != prev) {
                sb.append(ch)
                prev = ch
            }
        }
        return sb.toString()
    }

    private fun computeMonotonicAlignmentCost(
        collapsed: String,
        path: List<PathPoint>,
        centers: Map<Char, Pair<Float, Float>>,
        keyWidthPx: Float
    ): Float {
        val m = collapsed.length
        val n = path.size
        if (m == 0 || n == 0) return Float.MAX_VALUE

        val prevRow = FloatArray(n)
        val currRow = FloatArray(n)

        val c0 = centers[collapsed[0]] ?: return Float.MAX_VALUE
        var runningMin = Float.MAX_VALUE
        for (j in 0 until n) {
            val d = hypot(path[j].x - c0.first, path[j].y - c0.second) / keyWidthPx
            // Start char prefers early points along the path
            val positionalBias = j.toFloat() / max(1, n - 1) * 0.8f
            val cost = d + positionalBias
            if (j == 0) {
                prevRow[0] = d
                runningMin = d
            } else {
                prevRow[j] = min(prevRow[j - 1] + d * 0.25f, cost)
                runningMin = min(runningMin, prevRow[j])
            }
        }
        if (m == 1) return prevRow[0]

        for (i in 1 until m) {
            val ci = centers[collapsed[i]] ?: return Float.MAX_VALUE
            var bestPrefix = Float.MAX_VALUE
            for (j in 0 until n) {
                bestPrefix = min(bestPrefix, prevRow[j])
                val d = hypot(path[j].x - ci.first, path[j].y - ci.second) / keyWidthPx
                currRow[j] = bestPrefix + d
            }
            System.arraycopy(currRow, 0, prevRow, 0, n)
        }

        // End char must align near the end of the path
        return prevRow[n - 1] / m.toFloat()
    }

    private fun computeIdealArcKeys(
        collapsed: String,
        centers: Map<Char, Pair<Float, Float>>,
        keyWidthPx: Float
    ): Float {
        if (collapsed.length < 2) return 0f
        var sum = 0f
        for (i in 1 until collapsed.length) {
            val a = centers[collapsed[i - 1]] ?: continue
            val b = centers[collapsed[i]] ?: continue
            sum += hypot(b.first - a.first, b.second - a.second) / keyWidthPx
        }
        return sum
    }

    private fun computeCornerDetourLoss(
        collapsed: String,
        salientPoints: List<PathPoint>,
        centers: Map<Char, Pair<Float, Float>>,
        keyWidthPx: Float
    ): Float {
        if (salientPoints.isEmpty()) return 0f
        val wordCenters = collapsed.mapNotNull { centers[it] }
        if (wordCenters.isEmpty()) return Float.MAX_VALUE

        var totalExcess = 0f
        for (pt in salientPoints) {
            var bestDistKeys = Float.MAX_VALUE
            for (k in wordCenters.indices) {
                val c = wordCenters[k]
                val dKey = hypot(pt.x - c.first, pt.y - c.second) / keyWidthPx
                if (dKey < bestDistKeys) bestDistKeys = dKey
                if (k > 0) {
                    val prev = wordCenters[k - 1]
                    val segDist = pointToSegmentDist(pt.x, pt.y, prev.first, prev.second, c.first, c.second) / keyWidthPx
                    if (segDist < bestDistKeys) bestDistKeys = segDist
                }
            }
            // Allow ~0.68 key-width slop around key centers/segments before penalizing extra detours
            val excess = (bestDistKeys - 0.68f).coerceAtLeast(0f)
            totalExcess += excess
        }
        return totalExcess / salientPoints.size.toFloat()
    }

    private fun extractSalientPoints(path: List<PathPoint>, keyWidthPx: Float): List<PathPoint> {
        if (path.size <= 4) return path
        val result = ArrayList<PathPoint>(10)
        result.add(path.first())

        for (i in 1 until path.lastIndex) {
            val p0 = path[i - 1]
            val p1 = path[i]
            val p2 = path[i + 1]
            val v1x = p1.x - p0.x
            val v1y = p1.y - p0.y
            val v2x = p2.x - p1.x
            val v2y = p2.y - p1.y
            val mag1 = hypot(v1x, v1y)
            val mag2 = hypot(v2x, v2y)
            if (mag1 > 1f && mag2 > 1f) {
                val cosTheta = ((v1x * v2x + v1y * v2y) / (mag1 * mag2)).coerceIn(-1f, 1f)
                val angleDeg = Math.toDegrees(acos(cosTheta).toDouble())
                if (angleDeg >= 26.0) {
                    val lastAdded = result.last()
                    if (hypot(p1.x - lastAdded.x, p1.y - lastAdded.y) >= keyWidthPx * 0.45f) {
                        result.add(p1)
                    }
                }
            } else if (i % 4 == 0) {
                result.add(p1)
            }
        }
        result.add(path.last())
        return result
    }

    private fun resamplePath(points: List<PathPoint>, targetCount: Int): List<PathPoint> {
        val totalLen = arcLength(points)
        if (totalLen <= 1f) return listOf(points.first(), points.last())

        val step = totalLen / (targetCount - 1)
        val out = ArrayList<PathPoint>(targetCount)
        out.add(points.first())

        var accumulated = 0f
        var prev = points.first()
        var idx = 1
        while (idx < points.size && out.size < targetCount - 1) {
            val curr = points[idx]
            val segLen = hypot(curr.x - prev.x, curr.y - prev.y)
            if (segLen <= 0.001f) {
                idx++
                continue
            }
            if (accumulated + segLen >= step) {
                val t = ((step - accumulated) / segLen).coerceIn(0f, 1f)
                val nx = prev.x + (curr.x - prev.x) * t
                val ny = prev.y + (curr.y - prev.y) * t
                val nt = (prev.tMs + ((curr.tMs - prev.tMs) * t).toLong())
                val interp = PathPoint(nx, ny, nt)
                out.add(interp)
                prev = interp
                accumulated = 0f
            } else {
                accumulated += segLen
                prev = curr
                idx++
            }
        }
        while (out.size < targetCount) {
            out.add(points.last())
        }
        return out
    }

    private fun arcLength(points: List<PathPoint>): Float {
        var total = 0f
        for (i in 1 until points.size) {
            total += hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
        }
        return total
    }

    private fun pointToSegmentDist(
        px: Float,
        py: Float,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float
    ): Float {
        val abx = bx - ax
        val aby = by - ay
        val lenSq = abx * abx + aby * aby
        if (lenSq <= 0.0001f) return hypot(px - ax, py - ay)
        val t = (((px - ax) * abx + (py - ay) * aby) / lenSq).coerceIn(0f, 1f)
        val projX = ax + abx * t
        val projY = ay + aby * t
        return hypot(px - projX, py - projY)
    }
}
