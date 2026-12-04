package com.localkey.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsTextSegmenterTest {

    @Test
    fun splitsLongMultiLineTenglishIntoLowLatencyChunks() {
        val input = """
            Okasari idhi check cheyu idhey na
            And csm surya niku sponsors kosam chepthadu vallaavi add cheyu
            Ok adhi ey upi ki vellidi I mean ey person kki vellidhi
            Repu morning fastgaa vachestha raww bus stop ki
        """.trimIndent()

        val segments = TtsTextSegmenter.splitIntoSegments(input)
        assertTrue(segments.size >= 6)
        assertEquals("Okasari idhi check cheyu idhey na", segments.first())
        assertTrue(segments.all { it.split(Regex("\\s+")).size <= 9 })
    }

    @Test
    fun preservesShortSingleSentenceIntact() {
        assertEquals(
            listOf("Hi, I am Nithin!"),
            TtsTextSegmenter.splitIntoSegments("Hi, I am Nithin!")
        )
    }

    @Test
    fun splitsLongCommaClauseWithoutTrailingOneWordOrphan() {
        val segments = TtsTextSegmenter.splitIntoSegments(
            "One two three four five six seven eight nine ten"
        )
        assertEquals(2, segments.size)
        assertEquals("One two three four five", segments[0])
        assertEquals("six seven eight nine ten", segments[1])
    }
}
