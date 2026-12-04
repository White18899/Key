package com.localkey.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class KokoroOovLexiconTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun spellsCommonIndianTechAcronymsLetterByLetter() {
        assertEquals("j uː p iː a ɪ", KokoroOovLexicon.phonemizeWordToIpa("upi"))
        assertEquals("s iː ɛ s ɛ m", KokoroOovLexicon.phonemizeWordToIpa("csm"))
        assertEquals("o ʊ t iː p iː", KokoroOovLexicon.phonemizeWordToIpa("otp"))
    }

    @Test
    fun phonemizesIndianNamesAndTenglishWordsToValidTokens() {
        val samples = listOf(
            "Okasari", "idhi", "cheyu", "idhey", "surya", "niku", "kosam",
            "chepthadu", "vallaavi", "adhi", "ey", "ki", "vellidi", "vellidhi",
            "repu", "fastgaa", "vachestha", "raww", "Nithin"
        )
        for (word in samples) {
            val ipa = KokoroOovLexicon.phonemizeWordToIpa(word)
            assertTrue("Expected non-empty IPA for $word", ipa.isNotBlank())
        }
        assertEquals("n ɪ t ɪ n", KokoroOovLexicon.phonemizeWordToIpa("Nithin"))
        assertEquals("s uː ɹ j ɑː", KokoroOovLexicon.phonemizeWordToIpa("Surya"))
        assertEquals("t ʃ e ɪ j uː", KokoroOovLexicon.phonemizeWordToIpa("cheyu"))
    }

    @Test
    fun appendsOnlyUnknownWordsToCustomLexiconFile() {
        val dir = tempFolder.newFolder("kokoro")
        val base = java.io.File(dir, "lexicon-en-us.txt").apply {
            writeText("check || t ʃ ˈ ɛ k\nhello || h ə l ˈ o ʊ\n")
        }
        val custom = java.io.File(dir, "lexicon-custom.txt")

        val oov = KokoroOovLexicon()
        val changed1 = oov.ensureWords("Okasari idhi check cheyu Surya!", listOf(base), custom)
        assertTrue(changed1)
        val written = custom.readText()
        assertTrue(written.contains("okasari || "))
        assertTrue(written.contains("idhi || "))
        assertTrue(written.contains("cheyu || "))
        assertTrue(written.contains("surya || "))
        assertFalse(written.contains("check || "))

        val changed2 = oov.ensureWords("Okasari check Surya", listOf(base), custom)
        assertFalse(changed2)
    }
}
