package com.localkey.ai

import java.io.File

/**
 * Generates Kokoro-compatible IPA phoneme entries (`word || p h o n e m e s`) for
 * out-of-vocabulary (OOV) words such as Indian names, Tenglish/Hinglish Romanized words,
 * and common consonant acronyms, persisting them into `lexicon-custom.txt`.
 *
 * Necessary in `sherpa-onnx v2.x` where runtime `espeak-ng-data` is ignored and OOV words
 * outside `lexicon-en-us.txt` would otherwise be silently skipped during TTS synthesis.
 */
class KokoroOovLexicon {

    private val knownWords = HashSet<String>(180_000)
    private var loadedSignature: String? = null

    @Synchronized
    fun ensureWords(
        text: String,
        baseLexicons: List<File>,
        customLexiconFile: File
    ): Boolean {
        val signature = baseLexicons.joinToString("|") { "${it.absolutePath}:${it.length()}" } +
            "|custom:${customLexiconFile.absolutePath}:${customLexiconFile.exists()}"
        if (loadedSignature != signature) {
            knownWords.clear()
            baseLexicons.forEach(::loadWordKeysIntoSet)
            if (customLexiconFile.exists()) {
                loadWordKeysIntoSet(customLexiconFile)
            }
            loadedSignature = signature
        }

        val candidates = WORD_TOKEN_REGEX.findAll(text)
            .map { it.value.lowercase() }
            .distinct()
            .filter { it.isNotEmpty() && !knownWords.contains(it) }
            .toList()

        if (candidates.isEmpty()) return false

        val linesToAppend = ArrayList<String>(candidates.size)
        for (word in candidates) {
            val ipa = phonemizeWordToIpa(word)
            if (ipa.isNotBlank()) {
                linesToAppend += "$word || $ipa"
                knownWords += word
            }
        }
        if (linesToAppend.isEmpty()) return false

        customLexiconFile.parentFile?.mkdirs()
        customLexiconFile.appendText(linesToAppend.joinToString(separator = "\n", postfix = "\n"))
        loadedSignature = baseLexicons.joinToString("|") { "${it.absolutePath}:${it.length()}" } +
            "|custom:${customLexiconFile.absolutePath}:${customLexiconFile.exists()}"
        return true
    }

    private fun loadWordKeysIntoSet(file: File) {
        if (!file.exists()) return
        runCatching {
            file.bufferedReader(Charsets.UTF_8).use { reader ->
                reader.forEachLine { line ->
                    if (line.isEmpty() || line[0] == '#') return@forEachLine
                    val sep = line.indexOf(" || ")
                    if (sep <= 0) return@forEachLine
                    val word = line.substring(0, sep).trim().lowercase()
                    // Only single-word keys need OOV lookup; phrases contain spaces.
                    if (word.isNotEmpty() && !word.contains(' ')) {
                        knownWords += word
                    }
                }
            }
        }
    }

    companion object {
        private val WORD_TOKEN_REGEX = Regex("[A-Za-z]+")
        private val LETTER_IPA = mapOf(
            'a' to listOf("e", "ɪ"),
            'b' to listOf("b", "iː"),
            'c' to listOf("s", "iː"),
            'd' to listOf("d", "iː"),
            'e' to listOf("iː"),
            'f' to listOf("ɛ", "f"),
            'g' to listOf("d", "ʒ", "iː"),
            'h' to listOf("e", "ɪ", "t", "ʃ"),
            'i' to listOf("a", "ɪ"),
            'j' to listOf("d", "ʒ", "e", "ɪ"),
            'k' to listOf("k", "e", "ɪ"),
            'l' to listOf("ɛ", "l"),
            'm' to listOf("ɛ", "m"),
            'n' to listOf("ɛ", "n"),
            'o' to listOf("o", "ʊ"),
            'p' to listOf("p", "iː"),
            'q' to listOf("k", "j", "uː"),
            'r' to listOf("ɑː", "ɹ"),
            's' to listOf("ɛ", "s"),
            't' to listOf("t", "iː"),
            'u' to listOf("j", "uː"),
            'v' to listOf("v", "iː"),
            'w' to listOf("d", "ʌ", "b", "ə", "l", "j", "uː"),
            'x' to listOf("ɛ", "k", "s"),
            'y' to listOf("w", "a", "ɪ"),
            'z' to listOf("z", "iː")
        )

        private val SPELLED_ACRONYMS = setOf(
            "upi", "otp", "csm", "api", "sdk", "apk", "url", "sms", "pdf",
            "usb", "cpu", "gpu", "ssd", "emi", "kyc", "gst", "pan", "atm",
            "tts", "stt", "llm", "ai", "ui", "ux", "id", "tv", "ac", "hr", "pr"
        )

        fun phonemizeWordToIpa(rawWord: String): String {
            val word = rawWord.trim().lowercase().filter { it in 'a'..'z' }
            if (word.isEmpty()) return ""

            if (word in SPELLED_ACRONYMS || (word.length in 2..4 && word.none { it in "aeiouy" })) {
                return word.flatMap { ch -> LETTER_IPA[ch].orEmpty() }.joinToString(" ")
            }

            // Collapse 3+ repeated letters (e.g. "faaaast" -> "faast", "rawww" -> "raww").
            val compact = buildString {
                for (ch in word) {
                    val len = length
                    if (len >= 2 && this[len - 1] == ch && this[len - 2] == ch) continue
                    append(ch)
                }
            }

            val phones = ArrayList<String>(compact.length * 2)
            var i = 0
            val n = compact.length
            while (i < n) {
                val rem = n - i
                fun starts(s: String): Boolean = compact.startsWith(s, i)

                when {
                    // Long / diphthong vowel groups (South-Asian Romanization + English friendly)
                    starts("aww") || starts("au") || starts("aw") -> {
                        phones += "ɑː"
                        i += if (starts("aww")) 3 else 2
                    }
                    starts("aa") -> {
                        phones += "ɑː"; i += 2
                    }
                    starts("ee") || starts("ii") || starts("ea") || starts("ie") -> {
                        phones += "iː"; i += 2
                    }
                    starts("oo") || starts("uu") -> {
                        phones += "uː"; i += 2
                    }
                    starts("ai") || (starts("ay") && (i + 2 >= n || compact[i + 2] !in "aeiou")) -> {
                        phones += "a"; phones += "ɪ"; i += 2
                    }
                    starts("ei") || (starts("ey") && (i + 2 >= n || compact[i + 2] !in "aeiou")) -> {
                        phones += "e"; phones += "ɪ"; i += 2
                    }
                    starts("ey") -> {
                        phones += "e"; phones += "ɪ"; i += 1
                    }
                    starts("ou") || starts("ow") -> {
                        phones += "a"; phones += "ʊ"; i += 2
                    }
                    starts("oi") || starts("oy") -> {
                        phones += "ɔ"; phones += "ɪ"; i += 2
                    }

                    // Multi-letter consonants
                    starts("chh") -> {
                        phones += "t"; phones += "ʃ"; i += 3
                    }
                    starts("ksh") -> {
                        phones += "k"; phones += "ʃ"; i += 3
                    }
                    starts("ch") -> {
                        phones += "t"; phones += "ʃ"; i += 2
                    }
                    starts("sh") -> {
                        phones += "ʃ"; i += 2
                    }
                    starts("zh") -> {
                        phones += "ʒ"; i += 2
                    }
                    starts("ph") -> {
                        // Initial ph -> /f/ (phone, photo); medial -> /p/ + aspirate feel ("chepthadu")
                        phones += if (i == 0) "f" else "p"
                        i += 2
                    }
                    starts("th") -> {
                        // Most OOV "th" words in South-Asian names/Tenglish (Nithin, vachestha, chepthadu)
                        // use soft dental /t/ rather than English interdental /θ/.
                        phones += "t"; i += 2
                    }
                    starts("dh") -> {
                        phones += "d"; i += 2
                    }
                    starts("bh") -> {
                        phones += "b"; i += 2
                    }
                    starts("gh") -> {
                        phones += "ɡ"; i += 2
                    }
                    starts("kh") -> {
                        phones += "k"; i += 2
                    }
                    starts("jh") -> {
                        phones += "d"; phones += "ʒ"; i += 2
                    }
                    starts("ng") -> {
                        phones += "ŋ"
                        if (i + 2 < n && compact[i + 2] in "aeiouy") {
                            phones += "ɡ"
                        }
                        i += 2
                    }
                    starts("qu") -> {
                        phones += "k"; phones += "w"; i += 2
                    }

                    // Collapse geminate consonants cleanly (kk, ll, tt, vv, etc.)
                    rem >= 2 && compact[i] == compact[i + 1] && compact[i] !in "aeiou" -> {
                        val single = singleCharPhones(compact[i], i, n, compact)
                        phones.addAll(single)
                        i += 2
                    }

                    else -> {
                        phones.addAll(singleCharPhones(compact[i], i, n, compact))
                        i += 1
                    }
                }
            }
            return phones.joinToString(" ")
        }

        private fun singleCharPhones(ch: Char, idx: Int, len: Int, word: String): List<String> = when (ch) {
            'a' -> when {
                idx == 0 && len <= 2 -> listOf("ʌ")
                idx == len - 1 -> listOf("ɑː")
                idx > 0 && idx < len - 1 -> listOf("ʌ")
                else -> listOf("ɑː")
            }
            'e' -> when {
                idx == 0 -> listOf("ɛ")
                idx == len - 1 -> listOf("e", "ɪ")
                else -> listOf("ɛ")
            }
            'i' -> if (idx == len - 1) listOf("iː") else listOf("ɪ")
            'o' -> listOf("o", "ʊ")
            'u' -> listOf("uː")
            'y' -> when {
                idx == len - 1 -> listOf("iː")
                idx + 1 < len && word[idx + 1] in "aeiou" -> listOf("j")
                else -> listOf("ɪ")
            }
            'b' -> listOf("b")
            'c' -> if (idx + 1 < len && word[idx + 1] in "eiy") listOf("s") else listOf("k")
            'd' -> listOf("d")
            'f' -> listOf("f")
            'g' -> listOf("ɡ")
            'h' -> if (idx == len - 1) emptyList() else listOf("h")
            'j' -> listOf("d", "ʒ")
            'k' -> listOf("k")
            'l' -> listOf("l")
            'm' -> listOf("m")
            'n' -> listOf("n")
            'p' -> listOf("p")
            'q' -> listOf("k")
            'r' -> listOf("ɹ")
            's' -> listOf("s")
            't' -> listOf("t")
            'v' -> listOf("v")
            'w' -> listOf("w")
            'x' -> listOf("k", "s")
            'z' -> listOf("z")
            else -> emptyList()
        }
    }
}
