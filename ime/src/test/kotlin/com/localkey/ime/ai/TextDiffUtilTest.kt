package com.localkey.ime.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class TextDiffUtilTest {

    @Test
    fun summarizesSingleAndMultiWordChanges() {
        assertEquals(
            "\"goes\" -> \"went\"",
            TextDiffUtil.summarizeWordDiff("I goes home now", "I went home now")
        )
        assertEquals(
            "No changes needed",
            TextDiffUtil.summarizeWordDiff("Hello world", "Hello world")
        )
        assertEquals(
            "+ \"please\"",
            TextDiffUtil.summarizeWordDiff("Send it now", "Send it please now")
        )
    }
}
