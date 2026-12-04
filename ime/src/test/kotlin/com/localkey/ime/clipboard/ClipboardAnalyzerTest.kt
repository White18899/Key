package com.localkey.ime.clipboard

import com.localkey.storage.history.DecodedHistoryItem
import com.localkey.storage.history.HistoryEntryType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClipboardAnalyzerTest {

    @Test
    fun formatsCleanRelativeTimestamps() {
        val now = 1_700_000_000_000L
        assertEquals("Just now", ClipboardAnalyzer.formatRelativeTime(now - 25_000L, now))
        assertEquals("5m ago", ClipboardAnalyzer.formatRelativeTime(now - 5 * 60_000L, now))
        assertEquals("3h ago", ClipboardAnalyzer.formatRelativeTime(now - 3 * 3_600_000L, now))
        assertEquals("2d ago", ClipboardAnalyzer.formatRelativeTime(now - 2 * 86_400_000L, now))
    }

    @Test
    fun extractsOtpCodesWithoutFalsePositives() {
        assertEquals("482910", ClipboardAnalyzer.extractOtpCode("482910"))
        assertEquals(
            "739104",
            ClipboardAnalyzer.extractOtpCode("Your verification code is 739104. Valid for 10 mins.")
        )
        assertNull(ClipboardAnalyzer.extractOtpCode("Meet me in room 1234 in 2026"))
        assertNull(ClipboardAnalyzer.extractOtpCode("Call 9876543210 later"))
    }

    @Test
    fun stripsTrackingQueryParamsWhileKeepingContentParams() {
        val cleaned = ClipboardAnalyzer.extractCleanUrl(
            "Check this out https://youtu.be/abc123?si=track99&t=42&utm_source=share!"
        )
        assertEquals("https://youtu.be/abc123?t=42", cleaned?.cleanUrl)
        assertEquals(2, cleaned?.removedTrackerCount)

        val fullyStripped = ClipboardAnalyzer.extractCleanUrl(
            "https://example.com/post?utm_medium=social&fbclid=xyz123#comments"
        )
        assertEquals("https://example.com/post#comments", fullyStripped?.cleanUrl)
        assertEquals(2, fullyStripped?.removedTrackerCount)

        assertNull(ClipboardAnalyzer.extractCleanUrl("https://www.google.com/search?q=localkey"))
    }

    @Test
    fun filtersHistoryItemsAcrossMultipleSearchTokens() {
        val items = listOf(
            DecodedHistoryItem("1", HistoryEntryType.CLIPBOARD, "Your OTP is 482910", 100L, 200L, false, 16),
            DecodedHistoryItem("2", HistoryEntryType.CLIPBOARD, "https://github.com/White18899/Key", 100L, 200L, true, 24),
            DecodedHistoryItem("3", HistoryEntryType.CLIPBOARD, "Meeting at 5pm tomorrow", 100L, 200L, false, 20)
        )
        assertEquals(listOf("2"), ClipboardAnalyzer.filterHistoryItems(items, "github key").map { it.id })
        assertEquals(listOf("1"), ClipboardAnalyzer.filterHistoryItems(items, "otp").map { it.id })
        assertEquals(listOf("1", "2", "3"), ClipboardAnalyzer.filterHistoryItems(items, "   ").map { it.id })
    }
}
