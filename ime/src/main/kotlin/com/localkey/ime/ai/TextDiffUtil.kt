package com.localkey.ime.ai

data class PendingAiEdit(
    val originalText: String,
    val proposedText: String,
    val label: String
)

/**
 * Produces compact human-readable inline diff summaries for the keyboard status/preview strip.
 */
object TextDiffUtil {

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

    private val WHITESPACE_REGEX = Regex("\\s+")
}
