package com.localkey.ime.spell

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import kotlin.math.ln
import kotlin.math.min

data class SuggestionCandidate(
    val text: String,
    val editDistance: Int,
    val score: Double,
    val isCorrection: Boolean
)

/**
 * Fast offline SymSpell (maxEditDistance = 2, prefixLength = 7) + Bigram (KenLM-style)
 * predictor with personal N-gram overlay. Designed to execute in < 5 ms per keystroke.
 */
class SymSpellEngine(
    private val maxEditDistance: Int = 2,
    private val prefixLength: Int = 7,
    private val personalStore: PersonalNgramStore = PersonalNgramStore()
) {
    private data class DictEntry(val word: String, val freq: Long)

    private val entries = ArrayList<DictEntry>(4096)
    private val wordToId = HashMap<String, Int>(4096)
    private val deletes = HashMap<String, MutableList<Int>>(16384)
    private val staticBigrams = HashMap<String, MutableList<Pair<String, Long>>>(1024)
    private val defaultNextWords = listOf("the", "to", "and", "is", "in", "for", "that", "it")

    fun loadFromStreams(unigramStream: InputStream, bigramStream: InputStream? = null) {
        BufferedReader(InputStreamReader(unigramStream)).use { reader ->
            reader.forEachLine { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEachLine
                val parts = trimmed.split('\t', ' ')
                if (parts.isEmpty()) return@forEachLine
                val word = parts[0].lowercase()
                val freq = parts.getOrNull(1)?.toLongOrNull() ?: 1L
                addWord(word, freq)
            }
        }
        if (bigramStream != null) {
            BufferedReader(InputStreamReader(bigramStream)).use { reader ->
                reader.forEachLine { line ->
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEachLine
                    val parts = trimmed.split('\t', ' ')
                    if (parts.size >= 3) {
                        val w1 = parts[0].lowercase()
                        val w2 = parts[1].lowercase()
                        val freq = parts[2].toLongOrNull() ?: 1L
                        staticBigrams.getOrPut(w1) { mutableListOf() }.add(w2 to freq)
                    }
                }
            }
            staticBigrams.values.forEach { list -> list.sortByDescending { it.second } }
        }
        seedHinglishVocabulary()
    }

    fun seedHinglishVocabulary() {
        HINGLISH_SEED_WORDS.forEach { (w, freq) ->
            addWord(w, freq)
        }
    }

    fun addWord(wordRaw: String, frequency: Long) {
        val word = wordRaw.trim().lowercase()
        if (word.isEmpty()) return
        val existingId = wordToId[word]
        if (existingId != null) {
            val prev = entries[existingId]
            if (frequency > prev.freq) {
                entries[existingId] = DictEntry(word, frequency)
            }
            return
        }

        val id = entries.size
        entries.add(DictEntry(word, frequency))
        wordToId[word] = id

        val prefix = if (word.length > prefixLength) word.substring(0, prefixLength) else word
        val wordDeletes = generateDeletes(prefix, maxEditDistance)
        for (del in wordDeletes) {
            deletes.getOrPut(del) { ArrayList(2) }.add(id)
        }
    }

    /**
     * Suggests corrections + completions for the current word being typed,
     * or next-word predictions if [currentWord] is empty.
     */
    fun suggest(
        currentWord: String,
        previousWord: String? = null,
        limit: Int = 3
    ): List<SuggestionCandidate> {
        val prevLower = previousWord?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (currentWord.isBlank()) {
            return predictNextWords(prevLower, limit)
        }

        val queryLower = currentWord.lowercase()
        // SymSpell delete-hash lookup
        val candidateIds = collectCandidateIds(queryLower)
        val scored = ArrayList<SuggestionCandidate>(candidateIds.size + 8)
        val seenWords = HashSet<String>()

        scoreEditCandidates(
            currentWord = currentWord,
            queryLower = queryLower,
            prevLower = prevLower,
            candidateIds = candidateIds,
            scored = scored,
            seenWords = seenWords
        )

        // Exact contraction suggestion in top strip (e.g. "dont" -> "don't", "im" -> "I'm")
        UNAMBIGUOUS_CONTRACTIONS[queryLower]?.let { expanded ->
            val lowerExpanded = expanded.lowercase()
            if (seenWords.add(lowerExpanded)) {
                scored.add(
                    SuggestionCandidate(
                        text = matchContractionCase(currentWord, expanded),
                        editDistance = 1,
                        score = 18.0,
                        isCorrection = true
                    )
                )
            }
        }

        // Fast prefix completion for partial typing (e.g. "keyb" -> "keyboard")
        if (queryLower.length >= 2) {
            for (entry in entries) {
                if (entry.word.length > queryLower.length &&
                    entry.word.startsWith(queryLower) &&
                    seenWords.add(entry.word)
                ) {
                    val baseScore = ln(1.0 + entry.freq.toDouble()) + 2.0
                    val personal = personalStore.unigramBonus(entry.word)
                    val bigram = bigramScore(prevLower, entry.word)
                    val lengthPenalty = (entry.word.length - queryLower.length) * 0.4
                    scored.add(
                        SuggestionCandidate(
                            text = matchCase(currentWord, entry.word),
                            editDistance = 0,
                            score = baseScore + personal + bigram - lengthPenalty,
                            isCorrection = false
                        )
                    )
                }
            }
        }

        return scored
            .sortedWith(compareByDescending<SuggestionCandidate> { if (it.editDistance == 0) 1 else 0 }.thenByDescending { it.score })
            .take(limit)
    }

    private fun collectCandidateIds(queryLower: String): LinkedHashSet<Int> {
        val queryPrefix = if (queryLower.length > prefixLength) {
            queryLower.substring(0, prefixLength)
        } else {
            queryLower
        }
        val candidateIds = LinkedHashSet<Int>()
        wordToId[queryLower]?.let { candidateIds.add(it) }

        val queryDeletes = generateDeletes(queryPrefix, min(maxEditDistance, queryPrefix.length))
        queryDeletes.add(queryPrefix)
        for (del in queryDeletes) {
            deletes[del]?.let { candidateIds.addAll(it) }
            // Also check if `del` itself is an exact dictionary word (handles extra char typo)
            wordToId[del]?.let { candidateIds.add(it) }
        }
        return candidateIds
    }

    private fun scoreEditCandidates(
        currentWord: String,
        queryLower: String,
        prevLower: String?,
        candidateIds: Set<Int>,
        scored: MutableList<SuggestionCandidate>,
        seenWords: MutableSet<String>
    ) {
        for (id in candidateIds) {
            val entry = entries[id]
            val dist = damerauLevenshtein(queryLower, entry.word, maxEditDistance)
            if (dist <= maxEditDistance) {
                seenWords.add(entry.word)
                val weightedDist = weightedEditDistance(queryLower, entry.word, maxEditDistance)
                val baseScore = ln(1.0 + entry.freq.toDouble())
                val personal = personalStore.unigramBonus(entry.word)
                val bigram = bigramScore(prevLower, entry.word)
                val distPenalty = weightedDist * 7.2 + if (dist >= 2) 3.8 else 0.0
                val total = baseScore + personal + bigram - distPenalty
                scored.add(
                    SuggestionCandidate(
                        text = matchCase(currentWord, entry.word),
                        editDistance = dist,
                        score = total,
                        isCorrection = dist > 0
                    )
                )
            }
        }
    }

    /**
     * Computes normalized likelihoods [0f..1f] for the next character a user is likely
     * to type given [currentWord] and [previousWord], used to expand ambiguous edge hitboxes.
     */
    fun nextCharLikelihoods(currentWord: String, previousWord: String? = null): Map<Char, Float> {
        val weights = HashMap<Char, Double>()
        if (currentWord.isBlank()) {
            val preds = predictNextWords(previousWord, limit = 10)
            preds.forEach { cand ->
                val ch = cand.text.firstOrNull()?.lowercaseChar() ?: return@forEach
                if (ch in 'a'..'z') {
                    weights[ch] = maxOf(weights[ch] ?: 0.0, cand.score.coerceAtLeast(1.0))
                }
            }
        } else {
            val prefix = currentWord.lowercase()
            val targetIdx = prefix.length
            var scanned = 0
            for (entry in entries) {
                if (entry.word.length > targetIdx && entry.word.startsWith(prefix)) {
                    val ch = entry.word[targetIdx]
                    if (ch in 'a'..'z') {
                        val score = ln(1.0 + entry.freq.toDouble()) + personalStore.unigramBonus(entry.word)
                        weights[ch] = (weights[ch] ?: 0.0) + score
                        scanned++
                        if (scanned >= 80) break
                    }
                }
            }
        }
        val maxW = weights.values.maxOrNull() ?: return emptyMap()
        if (maxW <= 0.0) return emptyMap()
        return weights.mapValues { (_, w) -> (w / maxW).toFloat().coerceIn(0f, 1f) }
    }

    fun predictNextWords(previousWord: String?, limit: Int = 3): List<SuggestionCandidate> {
        val prevLower = previousWord?.trim()?.lowercase()
        val combined = LinkedHashMap<String, Double>()

        if (!prevLower.isNullOrEmpty()) {
            personalStore.topPersonalNextWords(prevLower, limit * 2).forEach { (w, bonus) ->
                combined[w] = bonus + 12.0
            }
            staticBigrams[prevLower]?.take(limit * 2)?.forEach { (w, freq) ->
                val score = ln(1.0 + freq.toDouble()) + 6.0
                combined[w] = maxOf(combined[w] ?: 0.0, score)
            }
        }

        for (fallback in defaultNextWords) {
            if (combined.size >= limit) break
            combined.putIfAbsent(fallback, 1.0)
        }

        return combined.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { (word, score) ->
                SuggestionCandidate(
                    text = word,
                    editDistance = 0,
                    score = score,
                    isCorrection = false
                )
            }
    }

    data class SwipeLexiconEntry(
        val word: String,
        val baseScore: Double
    )

    /**
     * Returns top-scored alphabetic dictionary + personal words matching candidate
     * [startChars] and [endChars] for offline swipe/glide path decoding.
     */
    fun swipeCandidates(
        startChars: Set<Char>,
        endChars: Set<Char>,
        previousWord: String? = null,
        maxWords: Int = 260
    ): List<SwipeLexiconEntry> {
        if (startChars.isEmpty() || endChars.isEmpty()) return emptyList()
        val prevLower = previousWord?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val collected = ArrayList<SwipeLexiconEntry>(maxWords)
        val seen = HashSet<String>(maxWords)

        for (entry in entries) {
            val w = entry.word
            if (w.length < 2) continue
            val first = w[0]
            val last = w[w.length - 1]
            if (first !in startChars || last !in endChars) continue
            if (!w.all { it in 'a'..'z' }) continue
            if (seen.add(w)) {
                val score = ln(1.0 + entry.freq.toDouble()) +
                    personalStore.unigramBonus(w) +
                    bigramScore(prevLower, w)
                collected.add(SwipeLexiconEntry(w, score))
            }
        }

        val (personalUnigrams, _) = personalStore.exportSnapshot()
        for ((w, count) in personalUnigrams) {
            if (w.length < 2 || w[0] !in startChars || w[w.length - 1] !in endChars) continue
            if (!w.all { it in 'a'..'z' }) continue
            if (seen.add(w)) {
                val score = ln(1.0 + count.toDouble()) * 2.0 +
                    personalStore.unigramBonus(w) +
                    bigramScore(prevLower, w)
                collected.add(SwipeLexiconEntry(w, score))
            }
        }

        collected.sortByDescending { it.baseScore }
        return if (collected.size > maxWords) collected.subList(0, maxWords) else collected
    }

    fun recordCommittedWord(previousWord: String?, word: String, allowLearning: Boolean) {
        if (!allowLearning) return
        personalStore.recordWord(previousWord, word)
    }

    fun clearPersonalLearning() {
        personalStore.clear()
    }

    fun exportPersonalNgrams(): Pair<Map<String, Int>, Map<String, Int>> =
        personalStore.exportSnapshot()

    fun importPersonalNgrams(unigrams: Map<String, Int>, bigrams: Map<String, Int>) {
        personalStore.importSnapshot(unigrams, bigrams)
    }

    fun replacePersonalNgrams(unigrams: Map<String, Int>, bigrams: Map<String, Int>) {
        personalStore.replaceSnapshot(unigrams, bigrams)
    }

    fun confirmOriginalWord(word: String, allowLearning: Boolean) {
        if (!allowLearning) return
        personalStore.confirmWord(word)
    }

    fun isKnownWord(word: String): Boolean {
        val lower = word.trim().lowercase()
        if (lower.isEmpty()) return false
        return wordToId.containsKey(lower) || personalStore.wordCount(lower) >= 3
    }

    /**
     * Returns top auto-correction if the typed word is NOT in the dictionary and has
     * a confident edit-distance 1 match (or edit-distance 2 only for words of length >= 5),
     * or is a standalone `"i"` / unambiguous missing-apostrophe contraction (`dont`, `wont`, `im`).
     */
    fun bestAutoCorrection(currentWord: String, previousWord: String?): String? {
        if (currentWord.isEmpty()) return null
        if (currentWord.any { !it.isLetter() && it != '\'' }) return null
        val lower = currentWord.lowercase()
        if (currentWord == "i") return "I"
        if (lower in PROTECTED_SHORT_WORDS) return null
        if (personalStore.wordCount(lower) >= 3) return null

        UNAMBIGUOUS_CONTRACTIONS[lower]?.let { expanded ->
            return matchContractionCase(currentWord, expanded)
        }

        if (currentWord.length < 3) return null
        if (wordToId.containsKey(lower)) return null

        val prevLower = previousWord?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val candidateIds = collectCandidateIds(lower)
        val scored = ArrayList<SuggestionCandidate>(candidateIds.size)
        val seenWords = HashSet<String>()
        scoreEditCandidates(
            currentWord = currentWord,
            queryLower = lower,
            prevLower = prevLower,
            candidateIds = candidateIds,
            scored = scored,
            seenWords = seenWords
        )

        val maxAllowedDist = if (lower.length >= 5) 2 else 1
        val top = scored
            .asSequence()
            .filter { it.isCorrection && it.editDistance in 1..maxAllowedDist }
            .sortedByDescending { it.score }
            .firstOrNull() ?: return null

        if (kotlin.math.abs(top.text.length - lower.length) > 1 && lower.length < 5) return null
        // For short 3-letter words, only auto-correct confident neighbor-key slips / transpositions
        if (lower.length == 3) {
            val wDist = weightedEditDistance(lower, top.text.lowercase(), 1)
            if (wDist > 0.85) return null
        }
        return top.text
    }

    private fun matchContractionCase(template: String, canonical: String): String =
        when {
            template.length > 1 && template.all { it.isUpperCase() } -> canonical.uppercase()
            canonical.startsWith("I'") -> canonical
            template.firstOrNull()?.isUpperCase() == true ->
                canonical.replaceFirstChar { it.titlecase() }
            else -> canonical
        }

    private fun weightedEditDistance(a: String, b: String, maxLimit: Int): Double {
        if (a == b) return 0.0
        val lenA = a.length
        val lenB = b.length
        if (kotlin.math.abs(lenA - lenB) > maxLimit) return (maxLimit + 1).toDouble()

        val dp = Array(lenA + 1) { DoubleArray(lenB + 1) }
        for (i in 0..lenA) dp[i][0] = i.toDouble()
        for (j in 0..lenB) dp[0][j] = j.toDouble()

        for (i in 1..lenA) {
            for (j in 1..lenB) {
                val subCost = QwertySpatialModel.substitutionCost(a[i - 1], b[j - 1])
                var value = min(
                    min(dp[i - 1][j] + 1.0, dp[i][j - 1] + 1.0),
                    dp[i - 1][j - 1] + subCost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    value = min(value, dp[i - 2][j - 2] + 0.55)
                }
                dp[i][j] = value
            }
        }
        return dp[lenA][lenB]
    }

    companion object {
        private val UNAMBIGUOUS_CONTRACTIONS = mapOf(
            "im" to "I'm",
            "ive" to "I've",
            "dont" to "don't",
            "cant" to "can't",
            "wont" to "won't",
            "didnt" to "didn't",
            "doesnt" to "doesn't",
            "isnt" to "isn't",
            "arent" to "aren't",
            "wasnt" to "wasn't",
            "werent" to "weren't",
            "havent" to "haven't",
            "hasnt" to "hasn't",
            "hadnt" to "hadn't",
            "wouldnt" to "wouldn't",
            "couldnt" to "couldn't",
            "shouldnt" to "shouldn't",
            "youre" to "you're",
            "youve" to "you've",
            "youll" to "you'll",
            "youd" to "you'd",
            "theyre" to "they're",
            "theyve" to "they've",
            "theyll" to "they'll",
            "thats" to "that's",
            "whats" to "what's",
            "heres" to "here's",
            "theres" to "there's",
            "wheres" to "where's",
            "whos" to "who's",
            "hes" to "he's",
            "shes" to "she's",
            "weve" to "we've"
        )

        private val PROTECTED_SHORT_WORDS = setOf(
            "dev", "api", "apk", "upi", "csm", "bro", "ok", "lol", "idk", "brb",
            "dm", "pm", "ai", "ui", "ux", "tts", "stt", "vtt", "gpu", "cpu",
            "ram", "adb", "git", "pr", "qa", "raww", "idhi", "adhi", "niku", "repu",
            // Short Hinglish / Romanized Hindi words protected against forced English overrides
            "kal", "aaj", "kya", "kyu", "bol", "sun", "hum", "tum", "aap", "woh",
            "yeh", "sab", "bas", "hai", "ho", "ko", "ka", "ki", "ke", "se", "pe",
            "ab", "mat", "kar", "de", "le", "na", "nhi", "hn"
        )

        private val HINGLISH_SEED_WORDS = listOf(
            "bhai" to 12000L, "yaar" to 11000L, "haan" to 12000L, "nahi" to 12000L, "nhi" to 9000L,
            "kya" to 12000L, "acha" to 11000L, "accha" to 11000L, "theek" to 10500L, "thik" to 9500L,
            "kal" to 10500L, "aaj" to 10500L, "abhi" to 11000L, "baad" to 9500L, "pehle" to 9000L,
            "bhaiya" to 8500L, "didi" to 8000L, "ghar" to 9500L, "kaam" to 9500L, "paisa" to 8500L,
            "paise" to 9000L, "bhej" to 8500L, "bhejo" to 8500L, "karo" to 10000L, "karna" to 9500L,
            "karke" to 9000L, "karte" to 8500L, "chalo" to 9500L, "chale" to 8000L, "milte" to 8500L,
            "subah" to 8500L, "raat" to 8500L, "shaam" to 8000L, "sham" to 8000L, "khana" to 9000L,
            "paani" to 8000L, "chai" to 9500L, "bahut" to 9500L, "bohot" to 8500L, "thoda" to 8500L,
            "zyada" to 8000L, "jyada" to 8000L, "samajh" to 8500L, "samjhe" to 7500L, "bolo" to 9000L,
            "suno" to 8500L, "dekho" to 9500L, "dekh" to 8500L, "lekin" to 9500L, "kyunki" to 8500L,
            "matlab" to 9500L, "waise" to 8500L, "pata" to 9500L, "kaun" to 8500L, "kahan" to 9000L,
            "kidhar" to 7500L, "kab" to 9000L, "kaise" to 9500L, "kitna" to 8500L, "kitne" to 8000L,
            "mera" to 9500L, "mere" to 9500L, "meri" to 9000L, "tera" to 8500L, "tere" to 8500L,
            "teri" to 8000L, "tumhara" to 7500L, "humara" to 7500L, "sabko" to 7500L, "kuch" to 9500L,
            "bilkul" to 9000L, "zaroor" to 8000L, "shukriya" to 7500L, "namaste" to 8500L, "jaldi" to 9500L,
            "ruko" to 8500L, "arrey" to 8000L, "arre" to 8500L, "chhodo" to 7500L, "chhod" to 7000L,
            "pakka" to 9000L, "jugaad" to 7500L, "mast" to 9000L, "sahi" to 10000L, "galat" to 8500L,
            "batao" to 8500L, "bata" to 8000L, "aao" to 8000L, "jao" to 8000L, "raha" to 9500L,
            "rahi" to 9000L, "rahe" to 8500L, "mein" to 10500L, "hain" to 9500L, "tha" to 9000L,
            "thi" to 8500L, "theekh" to 7000L, "dost" to 8500L, "office" to 9500L, "meeting" to 9500L
        )
    }

    private fun bigramScore(prevLower: String?, candidateLower: String): Double {
        if (prevLower.isNullOrEmpty()) return 0.0
        val personal = personalStore.bigramBonus(prevLower, candidateLower)
        val staticMatch = staticBigrams[prevLower]?.firstOrNull { it.first == candidateLower }
        val staticBonus = if (staticMatch != null) ln(1.0 + staticMatch.second.toDouble()) * 2.0 else 0.0
        return personal + staticBonus
    }

    private fun generateDeletes(word: String, maxDist: Int): MutableSet<String> {
        val result = HashSet<String>()
        if (maxDist <= 0 || word.isEmpty()) return result
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(word to 0)
        while (queue.isNotEmpty()) {
            val (current, depth) = queue.removeFirst()
            if (depth >= maxDist || current.length <= 1) continue
            for (i in current.indices) {
                val deleted = current.removeRange(i, i + 1)
                if (result.add(deleted) && depth + 1 < maxDist) {
                    queue.add(deleted to depth + 1)
                }
            }
        }
        return result
    }

    private fun matchCase(template: String, replacement: String): String {
        if (replacement == "i" && template.length == 1) return "I"
        return when {
            template.length > 1 && template.all { it.isUpperCase() } -> replacement.uppercase()
            template.firstOrNull()?.isUpperCase() == true ->
                replacement.replaceFirstChar { it.titlecase() }
            else -> replacement
        }
    }

    private fun damerauLevenshtein(a: String, b: String, maxLimit: Int): Int {
        if (a == b) return 0
        val lenA = a.length
        val lenB = b.length
        if (kotlin.math.abs(lenA - lenB) > maxLimit) return maxLimit + 1

        val dp = Array(lenA + 1) { IntArray(lenB + 1) }
        for (i in 0..lenA) dp[i][0] = i
        for (j in 0..lenB) dp[0][j] = j

        for (i in 1..lenA) {
            var rowMin = Int.MAX_VALUE
            for (j in 1..lenB) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var value = min(
                    min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    value = min(value, dp[i - 2][j - 2] + cost)
                }
                dp[i][j] = value
                if (value < rowMin) rowMin = value
            }
            if (rowMin > maxLimit) return maxLimit + 1
        }
        return dp[lenA][lenB]
    }
}
