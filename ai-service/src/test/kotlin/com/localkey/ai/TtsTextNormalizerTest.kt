package com.localkey.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class TtsTextNormalizerTest {

    @Test
    fun normalizesContractionsAndSmartApostrophes() {
        assertEquals(
            "I'll check that right away.",
            TtsTextNormalizer.normalizeTtsText("I'll check that right away.")
        )
        assertEquals(
            "I'll do it",
            TtsTextNormalizer.normalizeTtsText("i'll do it")
        )
        assertEquals(
            "I'll handle it",
            TtsTextNormalizer.normalizeTtsText("I’ll handle it")
        )
        assertEquals(
            "I'll check",
            TtsTextNormalizer.normalizeTtsText("i ' ll check")
        )
        assertEquals(
            "don't worry, it's fine, you're set",
            TtsTextNormalizer.normalizeTtsText("don't worry, it’s fine, you ' re set")
        )
    }

    @Test
    fun expandsUnitsAndPronounceableAcronyms() {
        assertEquals(
            "I've got 23.6 gigabytes of ram",
            TtsTextNormalizer.normalizeTtsText("I've got 23.6 GB of RAM")
        )
        assertEquals(
            "1 gigabyte of vee ram and bios on oled over wi fi with a gif",
            TtsTextNormalizer.normalizeTtsText("1 GB of VRAM and BIOS on OLED over WiFi with a GIF")
        )
    }
}
