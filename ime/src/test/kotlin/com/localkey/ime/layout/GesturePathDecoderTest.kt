package com.localkey.ime.layout

import com.localkey.ime.spell.SymSpellEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GesturePathDecoderTest {

    private fun qwertyCenters(keyWidth: Float = 100f, keyHeight: Float = 120f): Map<Char, Pair<Float, Float>> {
        val map = LinkedHashMap<Char, Pair<Float, Float>>()
        val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
        val rowOffsets = listOf(0f, 0.5f, 1.5f)
        rows.forEachIndexed { rIdx, row ->
            val y = (rIdx + 0.5f) * keyHeight
            row.forEachIndexed { cIdx, ch ->
                val x = (rowOffsets[rIdx] + cIdx + 0.5f) * keyWidth
                map[ch] = x to y
            }
        }
        return map
    }

    private fun buildSwipePolyline(
        word: String,
        centers: Map<Char, Pair<Float, Float>>,
        jitterX: Float = 0f,
        jitterY: Float = 0f
    ): List<GesturePathDecoder.PathPoint> {
        val pts = ArrayList<GesturePathDecoder.PathPoint>()
        var t = 0L
        word.forEachIndexed { idx, ch ->
            val c = centers[ch]!!
            val targetX = c.first + if (idx == 0 || idx == word.lastIndex) jitterX else 0f
            val targetY = c.second + if (idx == 0 || idx == word.lastIndex) jitterY else 0f
            if (pts.isEmpty()) {
                pts.add(GesturePathDecoder.PathPoint(targetX, targetY, t))
            } else {
                val prev = pts.last()
                val steps = 4
                for (s in 1..steps) {
                    val f = s.toFloat() / steps
                    t += 20L
                    pts.add(
                        GesturePathDecoder.PathPoint(
                            prev.x + (targetX - prev.x) * f,
                            prev.y + (targetY - prev.y) * f,
                            t
                        )
                    )
                }
            }
        }
        return pts
    }

    @Test
    fun decodesExactAndDoubleLetterWordsFromSwipePaths() {
        val engine = SymSpellEngine().apply {
            addWord("hello", 95000)
            addWord("helo", 10)
            addWord("help", 40000)
            addWord("world", 85000)
            addWord("word", 60000)
            addWord("the", 500000)
            addWord("there", 220000)
            addWord("these", 150000)
            addWord("keyboard", 50000)
        }
        val centers = qwertyCenters()

        val helloTop = GesturePathDecoder.decode(
            points = buildSwipePolyline("hello", centers),
            charKeyCenters = centers,
            keyWidthPx = 100f,
            spellEngine = engine
        )
        assertEquals("hello", helloTop.first().text)

        val worldTop = GesturePathDecoder.decode(
            points = buildSwipePolyline("world", centers),
            charKeyCenters = centers,
            keyWidthPx = 100f,
            spellEngine = engine
        )
        assertEquals("world", worldTop.first().text)

        val thereTop = GesturePathDecoder.decode(
            points = buildSwipePolyline("there", centers),
            charKeyCenters = centers,
            keyWidthPx = 100f,
            spellEngine = engine
        )
        assertEquals("there", thereTop.first().text)
    }

    @Test
    fun toleratesSlightSloppyStartAndEndOffsets() {
        val engine = SymSpellEngine().apply {
            addWord("swipe", 45000)
            addWord("wipe", 15000)
            addWord("shape", 25000)
        }
        val centers = qwertyCenters()

        // Slight +32px horizontal slip (~0.32 key width) on start & end anchors
        val res = GesturePathDecoder.decode(
            points = buildSwipePolyline("swipe", centers, jitterX = 32f, jitterY = -18f),
            charKeyCenters = centers,
            keyWidthPx = 100f,
            spellEngine = engine
        )
        assertTrue("Expected 'swipe' as #1, got ${res.map { it.text }}", res.firstOrNull()?.text == "swipe")
    }
}
