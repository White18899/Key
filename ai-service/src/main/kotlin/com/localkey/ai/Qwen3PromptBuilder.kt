package com.localkey.ai

/**
 * Builds ChatML prompts tailored either for LiquidAI LFM2.5-Instruct (`LFM2_CHATML`)
 * or Qwen 3 (`QWEN3_CHATML` with `/no_think` + empty `<think>` prefill).
 */
object Qwen3PromptBuilder {

    enum class PromptStyle {
        LFM2_CHATML,
        QWEN3_CHATML
    }

    fun styleForProfile(profile: LlmProfile): PromptStyle =
        if (profile == LlmProfile.QUALITY_1_7B) PromptStyle.QWEN3_CHATML else PromptStyle.LFM2_CHATML

    enum class RewriteTone(val label: String) {
        CONCISE("concise"),
        FORMAL("formal"),
        CASUAL("casual"),
        POLITE("polite"),
        HINGLISH("hinglish");

        companion object {
            fun fromLabel(raw: String): RewriteTone =
                entries.firstOrNull { it.label.equals(raw.trim(), ignoreCase = true) } ?: CONCISE
        }
    }

    val STOP_SEQUENCES = arrayOf("<|im_end|>", "<|endoftext|>")

    fun buildGrammarPrompt(
        inputText: String,
        style: PromptStyle = PromptStyle.QWEN3_CHATML
    ): String = chatMl(
        system = "Fix ONLY spelling, grammar, capitalization, and punctuation. Expand shorthand like im->I'm, dont->don't. NEVER delete words or change who is speaking. Output ONLY the corrected text.",
        examples = listOf(
            "hi im sam" to "Hi, I'm Sam.",
            "she dont know yet" to "She doesn't know yet."
        ),
        user = inputText.trim(),
        style = style
    )

    enum class ReplyStance(val id: String) {
        AUTO("auto"),
        AGREE("agree"),
        DECLINE("decline"),
        CASUAL("casual"),
        FORMAL("formal"),
        HINGLISH("hinglish");

        companion object {
            fun fromId(id: String): ReplyStance =
                entries.firstOrNull { it.id == id.trim().lowercase() } ?: AUTO
        }
    }

    fun parseReplyStanceAndDraft(rawDraft: String): Pair<ReplyStance, String> {
        val trimmed = rawDraft.trim()
        val match = Regex("""^\[STANCE:([a-zA-Z]+)]\s*(.*)$""", RegexOption.DOT_MATCHES_ALL)
            .matchEntire(trimmed)
            ?: return ReplyStance.AUTO to trimmed
        return ReplyStance.fromId(match.groupValues[1]) to match.groupValues[2].trim()
    }

    fun buildReplyPrompt(
        incomingMessage: String,
        currentDraft: String = "",
        stance: ReplyStance? = null,
        style: PromptStyle = PromptStyle.QWEN3_CHATML
    ): String {
        val (parsedStance, cleanDraft) = parseReplyStanceAndDraft(currentDraft)
        val effectiveStance = stance ?: parsedStance
        val stanceInstruction = when (effectiveStance) {
            ReplyStance.AUTO ->
                "Given the incoming message, write 3 distinct short reply options (under 10 words each), one per line: line 1 an enthusiastic yes or confirmation, line 2 a polite busy/decline excuse, line 3 a short follow-up question."
            ReplyStance.AGREE ->
                "Given the incoming message, write 3 distinct short affirming or yes reply options (under 10 words each), one per line, varying from casual to clear confirmation."
            ReplyStance.DECLINE ->
                "Given the incoming message, write 3 distinct polite busy or decline reply options (under 10 words each), one per line, optionally suggesting a later time."
            ReplyStance.CASUAL ->
                "Given the incoming message, write 3 relaxed, friendly short reply options (under 10 words each), one per line, sounding like natural texting."
            ReplyStance.FORMAL ->
                "Given the incoming message, write 3 polite, professional short reply options (under 12 words each), one per line."
            ReplyStance.HINGLISH ->
                "Given the incoming message, write 3 natural short Hinglish (Hindi in Latin script mixed with English) reply options (under 10 words each), one per line, matching everyday WhatsApp texting."
        }
        val userPrompt = buildString {
            append("Message: ").append(incomingMessage.trim())
            if (cleanDraft.isNotBlank()) {
                append("\nDraft (optional): ").append(cleanDraft)
            }
        }
        return chatMl(
            system = "$stanceInstruction No numbering, no quotes, no explanation.",
            user = userPrompt,
            style = style
        )
    }

    fun buildRewritePrompt(
        inputText: String,
        tone: RewriteTone,
        style: PromptStyle = PromptStyle.QWEN3_CHATML
    ): String {
        if (tone == RewriteTone.HINGLISH) {
            return chatMl(
                system = "Translate Romanized Hindi / Hinglish (or mixed Hinglish-English) into clear, natural English while preserving names, numbers, and speaker intent. Output ONLY the natural English sentence.",
                examples = listOf("bhai kal subah 10 baje call karna pakka" to "Bro, definitely call me tomorrow morning at 10."),
                user = inputText.trim(),
                style = style
            )
        }
        val (guidance, sampleOutput) = when (tone) {
            RewriteTone.CONCISE -> "brief and direct while keeping all facts" to "I'm Sam."
            RewriteTone.FORMAL -> "professional and well-structured" to "Hello, my name is Sam."
            RewriteTone.CASUAL -> "friendly, natural, and relaxed" to "Hey, I'm Sam!"
            RewriteTone.POLITE -> "warm, courteous, and respectful" to "Hello, I'm Sam. Nice to meet you."
            RewriteTone.HINGLISH -> "" to ""
        }
        return chatMl(
            system = "Rewrite the text in a ${tone.label} tone ($guidance). Keep the original meaning and speaker pronouns exact (e.g. 'im' means 'I'm' — never drop words like 'I am'). Output ONLY the rewritten text.",
            examples = listOf("hi im sam" to sampleOutput),
            user = inputText.trim(),
            style = style
        )
    }

    fun buildSimplifyPrompt(
        inputText: String,
        style: PromptStyle = PromptStyle.QWEN3_CHATML
    ): String = chatMl(
        system = "Explain or rewrite the text in plain, simple everyday English using short, easy-to-hear sentences. Keep all key facts, numbers, and names accurate. Output ONLY the simplified text.",
        examples = listOf(
            "Notwithstanding the aforementioned stipulation, remittance is deferred." to
                "Even with that rule, the payment is delayed."
        ),
        user = inputText.trim(),
        style = style
    )

    enum class AssistantMode(val id: String) {
        ASK("ask"),
        CODE("code"),
        MATH("math");

        companion object {
            fun fromId(id: String?): AssistantMode =
                entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: ASK
        }
    }

    fun buildAssistantPrompt(
        query: String,
        mode: AssistantMode,
        style: PromptStyle = PromptStyle.QWEN3_CHATML
    ): String {
        val systemPrompt = when (mode) {
            AssistantMode.ASK ->
                "You are a concise on-keyboard assistant. Answer directly in 2-4 crisp sentences or short bullets. Be accurate, practical, and omit filler or disclaimers."
            AssistantMode.CODE ->
                "You are an expert software engineer assistant inside a mobile keyboard. Provide a clean, copy-ready code snippet, command, or exact bug fix first, followed by at most 1 short sentence explaining why."
            AssistantMode.MATH ->
                "You are a math and logic solver. Show brief step-by-step calculation and clearly give the final answer on the last line prefixed with 'Answer: '. Be exact."
        }
        return chatMl(
            system = systemPrompt,
            user = query.trim(),
            style = style
        )
    }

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
            .replace("<|startoftext|>", "")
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

    private fun chatMl(
        system: String,
        user: String,
        examples: List<Pair<String, String>> = emptyList(),
        style: PromptStyle = PromptStyle.QWEN3_CHATML
    ): String = buildString {
        val effectiveSystem = if (style == PromptStyle.QWEN3_CHATML) "$system /no_think" else system
        val assistantPrefix = if (style == PromptStyle.QWEN3_CHATML) "<think>\n\n</think>\n\n" else ""
        append("<|im_start|>system\n").append(effectiveSystem).append("<|im_end|>\n")
        examples.forEach { (exIn, exOut) ->
            append("<|im_start|>user\n").append(exIn).append("<|im_end|>\n")
            append("<|im_start|>assistant\n").append(assistantPrefix).append(exOut).append("<|im_end|>\n")
        }
        append("<|im_start|>user\n").append(user).append("<|im_end|>\n")
        append("<|im_start|>assistant\n").append(assistantPrefix)
    }

    private val THINK_BLOCK_REGEX = Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE)
    private val LEADING_BULLET_REGEX = Regex("^(\\d+[.):]|[-*•])\\s*")
}
