package com.localkey.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class TtsVoiceCatalogTest {

    @Test
    fun routesCuratedVoicesToOptionABackends() {
        val usHeart = TtsVoiceCatalog.resolve("af_heart")
        assertEquals(TtsBackend.KOKORO_EN, usHeart.backend)
        assertEquals("en-US", usHeart.languageTag)

        val ukGeorge = TtsVoiceCatalog.resolve("bm_george")
        assertEquals(TtsBackend.KOKORO_EN, ukGeorge.backend)
        assertEquals("en-GB", ukGeorge.languageTag)

        val hindi = TtsVoiceCatalog.resolve("hi_priyamvada")
        assertEquals(TtsBackend.PIPER_HI, hindi.backend)
        assertEquals("hi-IN", hindi.languageTag)

        val ja = TtsVoiceCatalog.resolve("ja_fallback")
        assertEquals(TtsBackend.VITS_JA_OR_OS_FALLBACK, ja.backend)
        assertEquals("ja-JP", ja.languageTag)

        // Unknown voice gracefully falls back to af_heart
        assertEquals("af_heart", TtsVoiceCatalog.resolve("nonexistent_voice").id)
        assertEquals("Heart · US", TtsVoiceCatalog.shortLabel("af_heart"))
        assertEquals("George · UK", TtsVoiceCatalog.shortLabel("bm_george"))
    }
}
