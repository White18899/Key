package com.localkey.ai

/**
 * Builds Qwen 3 ChatML prompts with `/no_think` enforced so reasoning blocks
 * do not consume keyboard latency or leak into user text.
 */
object Qwen3PromptBuilder {

    enum class RewriteTone(val label: String) {
        CONCISE("concise"),
        FORMAL("formal"),
        CASUAL("casual"),
        POLITE("polite");

        companion object {
            fun fromLabel(raw: String): RewriteTone =
                entries.firstOrNull { it.label.equals(raw.trim(), ignoreCase = true) } ?: CONCISE
        }
    }

    val STOP_SEQUENCES = arrayOf("<|im_end|>", "<|endoftext|>")

    fun buildGrammarPrompt(inputText: String): String = chatMl(
        system = "Fix grammar, spelling, and punctuation only. Preserve meaning, tone, and language. Output ONLY the corrected text, nothing else. /no_think",
        user = inputText.trim()
    )

    fun buildReplyPrompt(incomingMessage: String, currentDraft: String = ""): String {
        val userPrompt = buildString {
            append("Message: ").append(incomingMessage.trim())
            if (currentDraft.isNotBlank()) {
                append("\nDraft (optional): ").append(currentDraft.trim())
            }
        }
        return chatMl(
            system = "Given the incoming message, generate 3 natural short reply options (under 10 words each), separated by newlines. No numbering, no quotes, no explanation. /no_think",
            user = userPrompt
        )
    }

    fun buildRewritePrompt(inputText: String, tone: RewriteTone): String = chatMl(
        system = "Rewrite the text in a ${tone.label} tone. Keep original language and meaning. Output ONLY the rewritten text. /no_think",
        user = inputText.trim()
    )

    fun stripThinkTags(rawOutput: String): String {
        if (rawOutput.isEmpty()) return ""
        val withoutClosedThink = rawOutput.replace(THINK_BLOCK_REGEX, "")
        val openIdx = withoutClosedThink.indexOf("<think>")
        val cleaned = if (openIdx >= 0) {
            withoutClosedThink.substring(0, openIdx)
        } else {
            withoutClosedThink
        }
        return cleaned
            .replace("</think>", "")
            .replace("<|im_end|>", "")
            .replace("<|endoftext|>", "")
            .trim()
    }

    fun parseReplyChips(rawOutput: String, maxChips: Int = 3): List<String> {
        val cleaned = stripThinkTags(rawOutput)
        if (cleaned.isEmpty()) return emptyList()
        return cleaned.lineSequence()
            .map { line ->
                line.trim()
                    .replace(LEADING_BULLET_REGEX, "")
                    .trim()
                    .trim('"', '\'', '`')
                    .trim()
            }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(maxChips)
            .toList()
    }

    private fun chatMl(system: String, user: String): String =
        "<|im_start|>system\n$system<|im_end|>\n" +
            "<|im_start|>user\n$user<|im_end|>\n" +
            "<|im_start|>assistant\n<think>\n\n</think>\n\n"

    private val THINK_BLOCK_REGEX = Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE)
    private val LEADING_BULLET_REGEX = Regex("^(\\d+[.):]|[-*•])\\s*")
}
