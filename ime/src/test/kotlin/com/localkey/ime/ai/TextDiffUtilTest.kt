package com.localkey.ime.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test
    fun computesWordLevelDiffSegmentsForPreviewHighlight() {
        val segments = TextDiffUtil.computeWordDiffSegments(
            original = "I goes home soon",
            corrected = "I will go home soon"
        )
        assertEquals(
            listOf(
                DiffSegment("I", DiffSegmentType.EQUAL),
                DiffSegment("goes", DiffSegmentType.REMOVED),
                DiffSegment("will go", DiffSegmentType.ADDED),
                DiffSegment("home soon", DiffSegmentType.EQUAL)
            ),
            segments
        )
    }

    @Test
    fun sanitizesStreamingThinkBlocksAndParsesReplyOptions() {
        assertEquals(
            "",
            TextDiffUtil.sanitizeStreamingPreview("<think>checking grammar...")
        )
        assertEquals(
            "Sounds good, see you at 6!",
            TextDiffUtil.sanitizeStreamingPreview("<think>done</think>\nSounds good, see you at 6!<|im_end|>")
        )
        assertEquals(
            listOf("Sure, on my way!", "Give me 10 mins", "Can we do 7 PM instead?"),
            TextDiffUtil.parseReplyOptions(
                "<think>drafting</think>\n1. Sure, on my way!\n- Give me 10 mins\n• Can we do 7 PM instead?\n4. Extra line"
            )
        )
    }

    @Test
    fun convertsAiPreviewStateToPendingEditWhenReady() {
        assertNull(AiPreviewState(isVisible = true, mode = AiPreviewMode.FIX, proposedText = "").toPendingEdit())
        val edit = AiPreviewState(
            isVisible = true,
            mode = AiPreviewMode.TONE,
            tone = "formal",
            status = AiPreviewStatus.READY,
            originalText = "hey u there",
            proposedText = "Hello, are you available?"
        ).toPendingEdit()
        assertEquals("Tone (formal)", edit?.label)
        assertEquals("hey u there", edit?.originalText)
        assertEquals("Hello, are you available?", edit?.proposedText)
    }

    @Test
    fun aiPromptEditorMovesInsertsAndDeletesAtMiddleCursor() {
        val inserted = AiPromptEditor.insertAt("hi there", 3, "good ")
        assertEquals("hi good there", inserted.text)
        assertEquals(8, inserted.cursor)

        val steppedLeft = AiPromptEditor.moveCursor(inserted.text, inserted.cursor, -5)
        assertEquals(3, steppedLeft)

        val afterBackspace = AiPromptEditor.backspaceAt("hi there", 3)
        assertEquals("hithere", afterBackspace.text)
        assertEquals(2, afterBackspace.cursor)

        val afterWordBackspace = AiPromptEditor.backspaceWordAt("write an email quickly", 15)
        assertEquals("write an quickly", afterWordBackspace.text)
        assertEquals(9, afterWordBackspace.cursor)
    }

    @Test
    fun aiPromptEditorPreservesSurrogatePairs() {
        val text = "hi \uD83D\uDE00 ok"
        val cur = AiPromptEditor.moveCursor(text, 3, 1)
        assertEquals(5, cur)
        val back = AiPromptEditor.backspaceAt(text, cur)
        assertEquals("hi  ok", back.text)
        assertEquals(3, back.cursor)
    }
}
