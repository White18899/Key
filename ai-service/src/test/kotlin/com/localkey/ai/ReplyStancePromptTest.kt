package com.localkey.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyStancePromptTest {

    @Test
    fun parsesStanceTagFromDraftAndPreservesRemainingDraft() {
        val (stance, draft) = Qwen3PromptBuilder.parseReplyStanceAndDraft("[STANCE:hinglish]\nSounds")
        assertEquals(Qwen3PromptBuilder.ReplyStance.HINGLISH, stance)
        assertEquals("Sounds", draft)
    }

    @Test
    fun buildsStructuredDiverseReplyPromptForAutoStance() {
        val prompt = Qwen3PromptBuilder.buildReplyPrompt("Are you free for dinner tonight?")
        assertTrue(prompt.contains("enthusiastic yes"))
        assertTrue(prompt.contains("busy/decline"))
        assertTrue(prompt.contains("follow-up question"))
        assertTrue(prompt.contains("Message: Are you free for dinner tonight?"))
    }

    @Test
    fun buildsTargetedStancePromptFromTag() {
        val prompt = Qwen3PromptBuilder.buildReplyPrompt(
            incomingMessage = "Can we move the call to 5pm?",
            currentDraft = "[STANCE:decline]"
        )
        assertTrue(prompt.contains("busy or decline"))
        assertTrue(!prompt.contains("[STANCE:"))
    }
}
