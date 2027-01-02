package com.localkey.ime.ai

data class PendingAiEdit(
    val originalText: String,
    val proposedText: String,
    val label: String
)

enum class AiPreviewMode(val tabLabel: String) {
    ASK("Ask"),
    CODE("Code"),
    MATH("Math"),
    FIX("Fix"),
    REPLY("Reply"),
    TONE("Tone");

    fun isAssistantMode(): Boolean =
        this == ASK || this == CODE || this == MATH
}

enum class AiPreviewStatus {
    IDLE,
    LOADING,
    READY,
    APPLIED,
    EMPTY_INPUT,
    ERROR
}

enum class DiffSegmentType {
    EQUAL,
    REMOVED,
    ADDED
}

data class DiffSegment(
    val text: String,
    val type: DiffSegmentType
)

data class AiPreviewState(
    val isVisible: Boolean = false,
    val mode: AiPreviewMode = AiPreviewMode.ASK,
    val tone: String = "concise",
    val replyStance: String = "auto",
    val status: AiPreviewStatus = AiPreviewStatus.IDLE,
    val llmLabel: String = "1.2B",
    val sourceLabel: String = "",
    val promptText: String = "",
    val promptCursor: Int = 0,
    val isPromptFocused: Boolean = false,
    val hasClipboardText: Boolean = false,
    val hasFieldDraft: Boolean = false,
    val originalText: String = "",
    val streamingText: String = "",
    val proposedText: String = "",
    val replyContext: String = "",
    val replyOptions: List<String> = emptyList(),
    val statusMessage: String = ""
) {
    fun toPendingEdit(): PendingAiEdit? {
        if (proposedText.isBlank()) return null
        val label = when (mode) {
            AiPreviewMode.ASK -> "Answer"
            AiPreviewMode.CODE -> "Code"
            AiPreviewMode.MATH -> "Math"
            AiPreviewMode.FIX -> "Grammar"
            AiPreviewMode.TONE -> "Tone ($tone)"
            AiPreviewMode.REPLY -> "Reply"
        }
        return PendingAiEdit(originalText = originalText, proposedText = proposedText, label = label)
    }
}

/**
 * Pure cursor-aware editor operations for the AI command bar prompt field.
 * Preserves surrogate pairs cleanly when stepping, inserting, or deleting around words.
 */
object AiPromptEditor {

    data class EditResult(
        val text: String,
        val cursor: Int
    )

    fun clampCursor(text: String, cursor: Int): Int {
        val raw = cursor.coerceIn(0, text.length)
        return if (raw > 0 && raw < text.length && Character.isLowSurrogate(text[raw]) &&
            Character.isHighSurrogate(text[raw - 1])
        ) {
            raw - 1
        } else {
            raw
        }
    }

    fun insertAt(text: String, cursor: Int, delta: String): EditResult {
        if (delta.isEmpty()) return EditResult(text, clampCursor(text, cursor))
        val pos = clampCursor(text, cursor)
        val nextText = text.substring(0, pos) + delta + text.substring(pos)
        return EditResult(nextText, pos + delta.length)
    }

    fun backspaceAt(text: String, cursor: Int): EditResult {
        val pos = clampCursor(text, cursor)
        if (pos <= 0 || text.isEmpty()) return EditResult(text, 0)
        val charCount = Character.charCount(Character.codePointBefore(text, pos))
        val deleteStart = (pos - charCount).coerceAtLeast(0)
        val nextText = text.substring(0, deleteStart) + text.substring(pos)
        return EditResult(nextText, deleteStart)
    }

    fun backspaceWordAt(text: String, cursor: Int): EditResult {
        val pos = clampCursor(text, cursor)
        if (pos <= 0 || text.isEmpty()) return EditResult(text, 0)
        var start = pos
        while (start > 0 && text[start - 1].isWhitespace()) {
            start--
        }
        while (start > 0 && !text[start - 1].isWhitespace()) {
            start--
        }
        val nextText = text.substring(0, start) + text.substring(pos)
        return EditResult(nextText, start)
    }

    fun moveCursor(text: String, cursor: Int, steps: Int): Int {
        var pos = clampCursor(text, cursor)
        if (steps == 0 || text.isEmpty()) return pos
        val dir = if (steps > 0) 1 else -1
        repeat(kotlin.math.abs(steps)) {
            if (dir > 0) {
                if (pos < text.length) {
                    pos = (pos + Character.charCount(Character.codePointAt(text, pos))).coerceAtMost(text.length)
                }
            } else {
                if (pos > 0) {
                    pos = (pos - Character.charCount(Character.codePointBefore(text, pos))).coerceAtLeast(0)
                }
            }
        }
        return pos
    }
}

/**
 * Produces compact word-level diffs, streaming preview sanitization, and reply parsing
 * for the AI Preview Tab.
 */
object TextDiffUtil {

    private val WHITESPACE_REGEX = Regex("\\s+")
    private val THINK_BLOCK_REGEX = Regex("(?s)<think>.*?</think>")
    private val TRAILING_OPEN_THINK_REGEX = Regex("(?s)<think>.*$")
    private val REPLY_BULLET_PREFIX_REGEX = Regex("^(\\d+[.)]|[-*•])\\s*")

    fun summarizeWordDiff(original: String, corrected: String): String {
        val origTrimmed = original.trim()
        val corrTrimmed = corrected.trim()
        if (origTrimmed == corrTrimmed) return "No changes needed"

        val origWords = origTrimmed.split(WHITESPACE_REGEX)
        val corrWords = corrTrimmed.split(WHITESPACE_REGEX)

        var start = 0
        while (start < origWords.size && start < corrWords.size && origWords[start] == corrWords[start]) {
            start++
        }

        var endOrig = origWords.size - 1
        var endCorr = corrWords.size - 1
        while (endOrig >= start && endCorr >= start && origWords[endOrig] == corrWords[endCorr]) {
            endOrig--
            endCorr--
        }

        val oldSlice = if (start <= endOrig) origWords.subList(start, endOrig + 1).joinToString(" ") else ""
        val newSlice = if (start <= endCorr) corrWords.subList(start, endCorr + 1).joinToString(" ") else ""

        return when {
            oldSlice.isNotEmpty() && newSlice.isNotEmpty() -> "\"$oldSlice\" -> \"$newSlice\""
            newSlice.isNotEmpty() -> "+ \"$newSlice\""
            else -> "- \"$oldSlice\""
        }
    }

    /**
     * Computes word-level LCS diff segments so changed words can be highlighted clearly
     * inside the AI Preview Tab without truncating full-sentence rewrites.
     */
    fun computeWordDiffSegments(original: String, corrected: String): List<DiffSegment> {
        val origTrimmed = original.trim()
        val corrTrimmed = corrected.trim()
        if (origTrimmed.isEmpty() && corrTrimmed.isEmpty()) return emptyList()
        if (origTrimmed == corrTrimmed) {
            return listOf(DiffSegment(corrTrimmed, DiffSegmentType.EQUAL))
        }
        if (origTrimmed.isEmpty()) {
            return listOf(DiffSegment(corrTrimmed, DiffSegmentType.ADDED))
        }
        if (corrTrimmed.isEmpty()) {
            return listOf(DiffSegment(origTrimmed, DiffSegmentType.REMOVED))
        }

        val origWords = origTrimmed.split(WHITESPACE_REGEX)
        val corrWords = corrTrimmed.split(WHITESPACE_REGEX)

        // Guard DP table size for unusually huge drafts by falling back to prefix/suffix diff.
        if (origWords.size * corrWords.size > 16_000) {
            return listOf(
                DiffSegment(origTrimmed, DiffSegmentType.REMOVED),
                DiffSegment(corrTrimmed, DiffSegmentType.ADDED)
            )
        }

        val n = origWords.size
        val m = corrWords.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (origWords[i] == corrWords[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val rawSegments = mutableListOf<DiffSegment>()
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                origWords[i] == corrWords[j] -> {
                    rawSegments += DiffSegment(corrWords[j], DiffSegmentType.EQUAL)
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    rawSegments += DiffSegment(origWords[i], DiffSegmentType.REMOVED)
                    i++
                }
                else -> {
                    rawSegments += DiffSegment(corrWords[j], DiffSegmentType.ADDED)
                    j++
                }
            }
        }
        while (i < n) {
            rawSegments += DiffSegment(origWords[i++], DiffSegmentType.REMOVED)
        }
        while (j < m) {
            rawSegments += DiffSegment(corrWords[j++], DiffSegmentType.ADDED)
        }

        val merged = mutableListOf<DiffSegment>()
        for (seg in rawSegments) {
            val prev = merged.lastOrNull()
            if (prev != null && prev.type == seg.type) {
                merged[merged.lastIndex] = prev.copy(text = "${prev.text} ${seg.text}")
            } else {
                merged += seg
            }
        }
        return merged
    }

    /**
     * Strips completed `<think>...</think>` blocks and any incomplete trailing `<think>...`
     * section while tokens are actively streaming from Qwen 3.
     */
    fun sanitizeStreamingPreview(rawStream: String): String =
        rawStream
            .replace(THINK_BLOCK_REGEX, "")
            .replace(TRAILING_OPEN_THINK_REGEX, "")
            .replace("<|im_end|>", "")
            .trim()

    fun parseReplyOptions(fullText: String?, maxCount: Int = 3): List<String> {
        if (fullText.isNullOrBlank()) return emptyList()
        return sanitizeStreamingPreview(fullText)
            .lineSequence()
            .map { it.trim().replace(REPLY_BULLET_PREFIX_REGEX, "").trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(maxCount)
            .toList()
    }
}
