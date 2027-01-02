package com.localkey.ai

/**
 * Zero-dependency stateful accumulator for Telegram TinyASR's JSON event arrays
 * (`commit`, `partial`, `replace`, `eou`) returned by `tinyasr_session_push` and
 * `tinyasr_session_finish`.
 */
class TinyAsrEventParser {

    data class WordToken(
        val text: String,
        val join: Boolean
    )

    private val committedWords = mutableListOf<WordToken>()
    private var partialWords: List<WordToken> = emptyList()
    var lastEouProbability: Float = 0f
        private set

    fun reset() {
        committedWords.clear()
        partialWords = emptyList()
        lastEouProbability = 0f
    }

    fun applyEventsJson(json: String) {
        val trimmed = json.trim()
        if (trimmed.isEmpty() || !trimmed.startsWith("[")) return
        var idx = 1
        while (idx < trimmed.length) {
            idx = skipWsAndCommas(trimmed, idx)
            if (idx >= trimmed.length || trimmed[idx] == ']') break
            if (trimmed[idx] != '{') {
                idx++
                continue
            }
            val endObj = findMatchingBrace(trimmed, idx)
            if (endObj < 0) break
            handleEventObject(trimmed.substring(idx, endObj + 1))
            idx = endObj + 1
        }
    }

    fun currentText(includePartials: Boolean = true): String {
        val all = if (includePartials && partialWords.isNotEmpty()) {
            committedWords + partialWords
        } else {
            committedWords
        }
        return formatTokens(all)
    }

    private fun handleEventObject(obj: String) {
        val type = extractStringField(obj, "type") ?: return
        when (type) {
            "commit" -> {
                committedWords.addAll(extractWordsArray(obj, "words"))
                partialWords = emptyList()
            }
            "replace" -> {
                committedWords.clear()
                committedWords.addAll(extractWordsArray(obj, "words"))
                partialWords = emptyList()
            }
            "partial" -> {
                val open = extractWordsArray(obj, "open")
                val tail = extractWordsArray(obj, "tail")
                partialWords = open + tail
            }
            "eou" -> {
                val p = extractNumberField(obj, "p")
                if (p != null) {
                    lastEouProbability = p
                }
            }
        }
    }

    companion object {
        fun formatTokens(tokens: List<WordToken>): String {
            if (tokens.isEmpty()) return ""
            val sb = StringBuilder()
            for (tok in tokens) {
                val t = tok.text
                if (t.isEmpty()) continue
                if (sb.isNotEmpty() && !tok.join && !sb.endsWith("\n")) {
                    sb.append(' ')
                }
                sb.append(t)
            }
            return sb.toString().trim(' ')
        }

        private fun skipWsAndCommas(s: String, start: Int): Int {
            var i = start
            while (i < s.length && (s[i].isWhitespace() || s[i] == ',')) i++
            return i
        }

        private fun findMatchingBrace(s: String, openIdx: Int): Int {
            var depth = 0
            var inStr = false
            var esc = false
            for (i in openIdx until s.length) {
                val c = s[i]
                if (esc) {
                    esc = false
                    continue
                }
                if (inStr) {
                    if (c == '\\') esc = true
                    else if (c == '"') inStr = false
                    continue
                }
                when (c) {
                    '"' -> inStr = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) return i
                    }
                }
            }
            return -1
        }

        private fun findMatchingBracket(s: String, openIdx: Int): Int {
            var depth = 0
            var inStr = false
            var esc = false
            for (i in openIdx until s.length) {
                val c = s[i]
                if (esc) {
                    esc = false
                    continue
                }
                if (inStr) {
                    if (c == '\\') esc = true
                    else if (c == '"') inStr = false
                    continue
                }
                when (c) {
                    '"' -> inStr = true
                    '[' -> depth++
                    ']' -> {
                        depth--
                        if (depth == 0) return i
                    }
                }
            }
            return -1
        }

        private fun extractKeyColonPos(obj: String, key: String): Int? {
            val needle = "\"$key\""
            var idx = 0
            while (idx < obj.length) {
                val found = obj.indexOf(needle, idx)
                if (found < 0) return null
                // Verify we are at depth 1 (not inside a string or nested object if needed)
                var colon = found + needle.length
                while (colon < obj.length && obj[colon].isWhitespace()) colon++
                if (colon < obj.length && obj[colon] == ':') {
                    var valStart = colon + 1
                    while (valStart < obj.length && obj[valStart].isWhitespace()) valStart++
                    return valStart
                }
                idx = found + needle.length
            }
            return null
        }

        private fun extractStringField(obj: String, key: String): String? {
            val start = extractKeyColonPos(obj, key) ?: return null
            if (start >= obj.length || obj[start] != '"') return null
            return parseJsonString(obj, start)?.first
        }

        private fun extractNumberField(obj: String, key: String): Float? {
            val start = extractKeyColonPos(obj, key) ?: return null
            var end = start
            while (end < obj.length && (obj[end].isDigit() || obj[end] == '.' || obj[end] == '-')) {
                end++
            }
            if (end == start) return null
            return obj.substring(start, end).toFloatOrNull()
        }

        private fun extractWordsArray(obj: String, key: String): List<WordToken> {
            val start = extractKeyColonPos(obj, key) ?: return emptyList()
            if (start >= obj.length || obj[start] != '[') return emptyList()
            val endArr = findMatchingBracket(obj, start)
            if (endArr < 0) return emptyList()
            val arr = obj.substring(start + 1, endArr)
            val result = mutableListOf<WordToken>()
            var idx = 0
            while (idx < arr.length) {
                idx = skipWsAndCommas(arr, idx)
                if (idx >= arr.length) break
                if (arr[idx] != '{') {
                    idx++
                    continue
                }
                val endItem = findMatchingBrace(arr, idx)
                if (endItem < 0) break
                val item = arr.substring(idx, endItem + 1)
                val wordText = extractStringField(item, "text")
                if (wordText != null) {
                    val join = Regex("\"join\"\\s*:\\s*true").containsMatchIn(item)
                    result.add(WordToken(text = wordText, join = join))
                }
                idx = endItem + 1
            }
            return result
        }

        private fun parseJsonString(s: String, quoteIdx: Int): Pair<String, Int>? {
            val sb = StringBuilder()
            var i = quoteIdx + 1
            while (i < s.length) {
                val c = s[i]
                if (c == '"') return sb.toString() to (i + 1)
                if (c == '\\' && i + 1 < s.length) {
                    val next = s[i + 1]
                    when (next) {
                        '"', '\\', '/' -> {
                            sb.append(next)
                            i += 2
                        }
                        'n' -> {
                            sb.append('\n')
                            i += 2
                        }
                        'r' -> {
                            sb.append('\r')
                            i += 2
                        }
                        't' -> {
                            sb.append('\t')
                            i += 2
                        }
                        'u' -> {
                            if (i + 5 < s.length) {
                                val code = s.substring(i + 2, i + 6).toIntOrNull(16)
                                if (code != null) sb.append(code.toChar())
                                i += 6
                            } else {
                                i += 2
                            }
                        }
                        else -> {
                            sb.append(next)
                            i += 2
                        }
                    }
                    continue
                }
                sb.append(c)
                i++
            }
            return null
        }
    }
}
