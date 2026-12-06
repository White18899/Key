package com.localkey.ime.layout

import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiCatalogTest {

    @Test
    fun catalogHasComprehensiveEmojisAndKeywordSearchWorks() {
        assertTrue("Expected >= 600 emojis, got ${EmojiCatalog.totalCount()}", EmojiCatalog.totalCount() >= 600)
        assertTrue("Expected allSection to match totalCount", EmojiCatalog.allSection.items.size == EmojiCatalog.totalCount())

        val fireResults = EmojiCatalog.search("fire")
        assertTrue(fireResults.contains("🔥"))

        val laughResults = EmojiCatalog.search("laugh")
        assertTrue(laughResults.contains("😂"))

        val indiaResults = EmojiCatalog.search("india")
        assertTrue(indiaResults.contains("🇮🇳"))

        val ramKbResults = EmojiCatalog.search("keyboard")
        assertTrue(ramKbResults.contains("⌨️"))
    }
}
