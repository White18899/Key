package com.localkey.ime.spell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream

class SymSpellEngineTest {

    private lateinit var engine: SymSpellEngine

    @Before
    fun setup() {
        val unigrams = """
            the 5000000
            hello 430000
            receive 280000
            keyboard 290000
            you 1280000
            your 560000
            good 550000
            morning 390000
            sounds 330000
            thanks 520000
            thank 450000
            localkey 5000
        """.trimIndent()

        val bigrams = """
            thank you 500000
            good morning 330000
            sounds good 320000
        """.trimIndent()

        engine = SymSpellEngine()
        engine.loadFromStreams(
            ByteArrayInputStream(unigrams.toByteArray()),
            ByteArrayInputStream(bigrams.toByteArray())
        )
    }

    @Test
    fun correctsCommonTyposAndTranspositions() {
        assertEquals("the", engine.bestAutoCorrection("teh", null))
        assertEquals("hello", engine.bestAutoCorrection("helo", null))
        assertEquals("receive", engine.bestAutoCorrection("recieve", null))
        assertEquals("keyboard", engine.bestAutoCorrection("keybord", null))
    }

    @Test
    fun preservesCapitalizationOnCorrection() {
        assertEquals("Hello", engine.bestAutoCorrection("Helo", null))
        assertEquals("HELLO", engine.bestAutoCorrection("HELO", null))
    }

    @Test
    fun predictsNextWordFromBigrams() {
        val nextAfterThank = engine.predictNextWords("thank", limit = 3)
        assertEquals("you", nextAfterThank.first().text)

        val nextAfterSounds = engine.predictNextWords("sounds", limit = 3)
        assertEquals("good", nextAfterSounds.first().text)
    }

    @Test
    fun completesPrefixesFast() {
        val suggestions = engine.suggest("keyb", previousWord = null, limit = 3)
        assertTrue(suggestions.any { it.text == "keyboard" })
    }

    @Test
    fun respectsAllowLearningFlagForPersonalNgrams() {
        engine.recordCommittedWord("hello", "worldwide", allowLearning = false)
        assertNull(engine.bestAutoCorrection("hello", null))

        engine.recordCommittedWord("hello", "localkey", allowLearning = true)
        engine.recordCommittedWord("hello", "localkey", allowLearning = true)
        val next = engine.predictNextWords("hello", limit = 1)
        assertNotNull(next.firstOrNull())
        assertEquals("localkey", next.first().text)
    }

    @Test
    fun doesNotMangleShortUnknownWordsAcrossEditDistanceTwo() {
        val sample = SymSpellEngine().apply {
            loadFromStreams(
                ByteArrayInputStream("be 4500000\nit 3800000\nto 4200000\nthe 5000000".toByteArray()),
                null
            )
        }
        assertNull(sample.bestAutoCorrection("dev", null))
        assertNull(sample.bestAutoCorrection("hi", null))
        assertNull(sample.bestAutoCorrection("v2", null))
        assertEquals("the", sample.bestAutoCorrection("teh", null))
    }

    @Test
    fun prioritizesAdjacentQwertyKeySlipsAndPredictsNextChars() {
        val spatial = SymSpellEngine().apply {
            loadFromStreams(
                ByteArrayInputStream("hat 100000\nhad 100000\nhello 400000\nhelp 300000".toByteArray()),
                null
            )
        }
        // 's' is right next to 'a' (d='has' vs 'had'? Test 'hzd' where 'z' neighbors 'a' vs 'd')
        // 'has' -> 'g' neighbors 'h', 'w' neighbors 's'; for "haw" vs "hat": w is adjacent to s/q, d is far from w
        // Direct neighbor test: "hrllo" ('r' neighbors 'e') -> "hello"
        assertEquals("hello", spatial.bestAutoCorrection("hrllo", null))

        val boosts = spatial.nextCharLikelihoods("he", null)
        assertTrue("Expected 'l' boosted after 'he'", (boosts['l'] ?: 0f) > 0.8f)
    }

    @Test
    fun preservesHinglishWordsWithoutOverridingToEnglish() {
        val bilingual = SymSpellEngine().apply {
            loadFromStreams(
                ByteArrayInputStream("hi 1000000\nkay 900000\npal 900000\nhis 5000000\nthe 5000000".toByteArray()),
                null
            )
        }
        assertNull(bilingual.bestAutoCorrection("kya", null))
        assertNull(bilingual.bestAutoCorrection("kal", null))
        assertNull(bilingual.bestAutoCorrection("bhai", null))
        assertNull(bilingual.bestAutoCorrection("acha", null))
        val cands = bilingual.suggest("bha", previousWord = null, limit = 3)
        assertTrue("Expected Hinglish prefix completion 'bhai'", cands.any { it.text == "bhai" })
    }

    @Test
    fun fixesContractionsStandaloneIAndPrefixShadowedTypos() {
        val dictFile = java.io.File("src/main/assets/dicts/en_freq.txt")
        val bigramFile = java.io.File("src/main/assets/dicts/en_bigrams.txt")
        val realEngine = SymSpellEngine()
        dictFile.inputStream().use { u ->
            bigramFile.inputStream().use { b ->
                realEngine.loadFromStreams(u, b)
            }
        }

        // Contractions & standalone "i"
        assertEquals("I", realEngine.bestAutoCorrection("i", null))
        assertEquals("I'm", realEngine.bestAutoCorrection("im", null))
        assertEquals("don't", realEngine.bestAutoCorrection("dont", null))
        assertEquals("won't", realEngine.bestAutoCorrection("wont", null))
        assertEquals("can't", realEngine.bestAutoCorrection("cant", null))

        // Prefix-shadowed typos ("frien" is a prefix of "friend", "becaus" of "because", etc.)
        assertEquals("friend", realEngine.bestAutoCorrection("frien", null))
        assertEquals("because", realEngine.bestAutoCorrection("becaus", null))
        assertEquals("tomorrow", realEngine.bestAutoCorrection("tomorro", null))

        // Real typos from user messaging
        assertEquals("correction", realEngine.bestAutoCorrection("currention", null))
        assertEquals("working", realEngine.bestAutoCorrection("wroking", null))
        assertEquals("pressing", realEngine.bestAutoCorrection("preesing", null))
        assertEquals("probably", realEngine.bestAutoCorrection("probaly", null))
        assertEquals("definitely", realEngine.bestAutoCorrection("defnitely", null))
        assertEquals("separate", realEngine.bestAutoCorrection("seperate", null))
    }

    @Test
    fun singleMissedWordDoesNotPoisonAutocorrectUntilConfirmedOrRepeatedThreeTimes() {
        // Simulating a typo accidentally committed once still allows autocorrect until 3 intentional uses or undo confirmation
        engine.recordCommittedWord(null, "helo", allowLearning = true)
        assertEquals("hello", engine.bestAutoCorrection("helo", null))

        engine.confirmOriginalWord("Nithin", allowLearning = true)
        assertTrue(engine.isKnownWord("Nithin"))
        assertNull(engine.bestAutoCorrection("Nithin", null))
    }
}
