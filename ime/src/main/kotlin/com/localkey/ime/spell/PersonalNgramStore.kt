package com.localkey.ime.spell

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ln

/**
 * In-memory (and persistable) personal unigram + bigram frequency overlay.
 * Always bypassed in password, OTP, and incognito contexts.
 */
class PersonalNgramStore(
    private val maxUnigrams: Int = 25_000,
    private val maxBigrams: Int = 25_000
) {
    private val unigrams = ConcurrentHashMap<String, Int>()
    private val bigrams = ConcurrentHashMap<String, Int>()

    fun recordWord(previousWord: String?, currentWord: String) {
        val cleanCurrent = normalizeWord(currentWord)
        if (cleanCurrent.length < 2) return

        if (unigrams.size < maxUnigrams || unigrams.containsKey(cleanCurrent)) {
            unigrams.merge(cleanCurrent, 1) { old, inc -> (old + inc).coerceAtMost(10_000) }
        }

        val cleanPrev = previousWord?.let(::normalizeWord)
        if (!cleanPrev.isNullOrEmpty()) {
            val key = "$cleanPrev\t$cleanCurrent"
            if (bigrams.size < maxBigrams || bigrams.containsKey(key)) {
                bigrams.merge(key, 1) { old, inc -> (old + inc).coerceAtMost(10_000) }
            }
        }
    }

    fun unigramBonus(wordLower: String): Double {
        val count = unigrams[wordLower] ?: return 0.0
        return ln(1.0 + count.toDouble()) * 2.5
    }

    fun wordCount(wordLower: String): Int = unigrams[wordLower] ?: 0

    fun confirmWord(word: String) {
        val clean = normalizeWord(word)
        if (clean.length < 2) return
        if (unigrams.size < maxUnigrams || unigrams.containsKey(clean)) {
            unigrams.merge(clean, 3) { old, _ -> maxOf(old, 3) }
        }
    }

    fun bigramBonus(prevLower: String?, candidateLower: String): Double {
        if (prevLower.isNullOrEmpty()) return 0.0
        val count = bigrams["$prevLower\t$candidateLower"] ?: return 0.0
        return ln(1.0 + count.toDouble()) * 4.0
    }

    fun topPersonalNextWords(prevLower: String, limit: Int): List<Pair<String, Double>> {
        val prefix = "$prevLower\t"
        return bigrams.entries
            .asSequence()
            .filter { it.key.startsWith(prefix) }
            .sortedByDescending { it.value }
            .take(limit)
            .map { entry ->
                entry.key.substringAfter('\t') to (ln(1.0 + entry.value.toDouble()) * 4.0)
            }
            .toList()
    }

    fun exportSnapshot(): Pair<Map<String, Int>, Map<String, Int>> =
        unigrams.toMap() to bigrams.toMap()

    fun importSnapshot(savedUnigrams: Map<String, Int>, savedBigrams: Map<String, Int>) {
        savedUnigrams.forEach { (k, v) ->
            if (unigrams.size < maxUnigrams) unigrams.putIfAbsent(k, v)
        }
        savedBigrams.forEach { (k, v) ->
            if (bigrams.size < maxBigrams) bigrams.putIfAbsent(k, v)
        }
    }

    fun replaceSnapshot(savedUnigrams: Map<String, Int>, savedBigrams: Map<String, Int>) {
        unigrams.clear()
        bigrams.clear()
        importSnapshot(savedUnigrams, savedBigrams)
    }

    fun removeWord(word: String): Boolean {
        val clean = normalizeWord(word)
        if (clean.isEmpty()) return false
        val removed = unigrams.remove(clean) != null
        bigrams.keys.removeAll { it.startsWith("$clean\t") || it.endsWith("\t$clean") }
        return removed
    }

    fun clear() {
        unigrams.clear()
        bigrams.clear()
    }

    private fun normalizeWord(raw: String): String =
        raw.trim().lowercase().filter { it.isLetter() || it == '\'' }
}
