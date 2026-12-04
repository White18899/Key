package com.localkey.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Qwen3PromptBuilderTest {

    @Test
    fun enforcesNoThinkDirectiveInAllPrompts() {
        val grammar = Qwen3PromptBuilder.buildGrammarPrompt("i goes home")
        val replies = Qwen3PromptBuilder.buildReplyPrompt("Are you free?", "")
        val rewrite = Qwen3PromptBuilder.buildRewritePrompt("Send it fast", Qwen3PromptBuilder.RewriteTone.POLITE)
        val simplify = Qwen3PromptBuilder.buildSimplifyPrompt("Notwithstanding the stipulation")

        assertTrue(grammar.contains("/no_think"))
        assertTrue(grammar.contains("Hi, I'm Sam."))
        assertTrue(replies.contains("/no_think"))
        assertTrue(rewrite.contains("/no_think"))
        assertTrue(rewrite.contains("polite"))
        assertTrue(rewrite.contains("Hello, I'm Sam."))
        assertTrue(simplify.contains("/no_think"))
        assertTrue(simplify.contains("plain, simple everyday English"))
    }

    @Test
    fun stripsThinkBlocksAndStopTokensSafely() {
        val raw = "<think>let me check spelling</think>\nI went home.<|im_end|>"
        assertEquals("I went home.", Qwen3PromptBuilder.stripThinkTags(raw))

        val truncatedThink = "<think>incomplete reasoning without closing tag"
        assertEquals("", Qwen3PromptBuilder.stripThinkTags(truncatedThink))
    }

    @Test
    fun parsesAndDeduplicatesUpToThreeReplyChips() {
        val raw = """
            <think>thinking</think>
            1. "Sounds good!"
            2. On my way
            3. Sounds good!
            - Let's do it
            4. Extra fourth item
        """.trimIndent()

        val chips = Qwen3PromptBuilder.parseReplyChips(raw)
        assertFalse(chips.isEmpty())
        assertEquals(listOf("Sounds good!", "On my way", "Let's do it"), chips)
    }
}
