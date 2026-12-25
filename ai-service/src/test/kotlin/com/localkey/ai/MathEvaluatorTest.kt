package com.localkey.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MathEvaluatorTest {

    @Test
    fun evaluatesArithmeticPowersAndParentheses() {
        val r1 = MathEvaluator.evaluate("(18 * 4.5) + sqrt(144)")
        assertNotNull(r1)
        assertEquals("93", r1!!.formattedValue)

        val r2 = MathEvaluator.evaluate("2^10 - 24")
        assertNotNull(r2)
        assertEquals("1000", r2!!.formattedValue)
    }

    @Test
    fun evaluatesPercentagesAndTipFormats() {
        val r1 = MathEvaluator.evaluate("15% of 240")
        assertNotNull(r1)
        assertEquals("36", r1!!.formattedValue)

        val r2 = MathEvaluator.evaluate("200 + 18%")
        assertNotNull(r2)
        assertEquals("236", r2!!.formattedValue)

        val r3 = MathEvaluator.evaluate("500 - 12.5%")
        assertNotNull(r3)
        assertEquals("437.5", r3!!.formattedValue)
    }

    @Test
    fun rejectsNaturalLanguageAndDivisionByZeroToAllowLlmFallback() {
        assertNull(MathEvaluator.evaluate("10 / 0"))
        assertNull(MathEvaluator.evaluate("42"))
        assertNull(MathEvaluator.evaluate("If a train travels 60 km in 45 min what is speed?"))
    }

    @Test
    fun assistantPromptEnforcesNoThinkAndCleanModeGuidance() {
        val askPrompt = Qwen3PromptBuilder.buildAssistantPrompt("Why is the sky blue?", Qwen3PromptBuilder.AssistantMode.ASK)
        assertTrue(askPrompt.contains("/no_think"))
        assertTrue(askPrompt.contains("Why is the sky blue?"))

        val codePrompt = Qwen3PromptBuilder.buildAssistantPrompt("Git undo last commit", Qwen3PromptBuilder.AssistantMode.CODE)
        assertTrue(codePrompt.contains("/no_think"))
        assertTrue(codePrompt.contains("copy-ready code snippet"))

        val mathPrompt = Qwen3PromptBuilder.buildAssistantPrompt("Solve 2x+5=17", Qwen3PromptBuilder.AssistantMode.MATH)
        assertTrue(mathPrompt.contains("/no_think"))
        assertTrue(mathPrompt.contains("Answer: "))
    }
}
