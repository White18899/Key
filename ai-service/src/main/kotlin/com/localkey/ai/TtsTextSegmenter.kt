package com.localkey.ai

/**
 * Splits long multi-line or multi-sentence text into short, natural speakable segments
 * so pipelined TTS starts playing the first chunk quickly while upcoming chunks synthesize.
 */
object TtsTextSegmenter {

    private val SENTENCE_SPLIT_REGEX = Regex("(?<=[.!?।])\\s+")
    private val CLAUSE_SPLIT_REGEX = Regex("(?<=[,;:\\u2014])\\s+")
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun splitIntoSegments(
        normalizedText: String,
        maxWordsPerSegment: Int = 9,
        maxCharsPerSegment: Int = 68
    ): List<String> {
        val clean = normalizedText.trim()
        if (clean.isEmpty()) return emptyList()

        val result = ArrayList<String>()
        val lines = clean.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }

        for (line in lines) {
            val sentences = line.split(SENTENCE_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
            for (sentence in sentences) {
                val words = sentence.split(WHITESPACE_REGEX)
                if (words.size <= maxWordsPerSegment && sentence.length <= maxCharsPerSegment) {
                    result += sentence
                    continue
                }
                val clauses = sentence.split(CLAUSE_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
                for (clause in clauses) {
                    appendWordBalancedChunks(clause, maxWordsPerSegment, maxCharsPerSegment, result)
                }
            }
        }
        return result
    }

    private fun appendWordBalancedChunks(
        clause: String,
        maxWords: Int,
        maxChars: Int,
        out: MutableList<String>
    ) {
        val words = clause.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        if (words.isEmpty()) return
        if (words.size <= maxWords && clause.length <= maxChars) {
            out += clause
            return
        }

        // Split cleanly into balanced chunks so the trailing chunk isn't a 1-2 word orphan.
        val totalWords = words.size
        val numChunks = maxOf(
            (totalWords + maxWords - 1) / maxWords,
            (clause.length + maxChars - 1) / maxChars
        ).coerceAtLeast(2)
        val baseSize = totalWords / numChunks
        val extra = totalWords % numChunks

        var offset = 0
        for (chunkIdx in 0 until numChunks) {
            val count = baseSize + if (chunkIdx < extra) 1 else 0
            if (count <= 0 || offset >= totalWords) break
            val end = (offset + count).coerceAtMost(totalWords)
            out += words.subList(offset, end).joinToString(" ")
            offset = end
        }
    }
}
