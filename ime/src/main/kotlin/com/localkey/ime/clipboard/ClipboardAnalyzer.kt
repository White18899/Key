package com.localkey.ime.clipboard

import com.localkey.storage.history.DecodedHistoryItem

data class CleanUrlResult(
    val originalUrl: String,
    val cleanUrl: String,
    val removedTrackerCount: Int
)

data class ClipboardInsights(
    val relativeTime: String,
    val otpCode: String?,
    val cleanUrl: CleanUrlResult?
)

/**
 * Pure offline analyzer for clipboard entries:
 *  - Clean human-readable relative timestamps
 *  - Smart OTP code extraction
 *  - Tracking parameter stripping for copied URLs
 *  - Multi-token case-insensitive clipboard filtering
 */
object ClipboardAnalyzer {

    private val PURE_OTP_REGEX = Regex("^\\d{4,8}$")
    private val OTP_CONTEXT_REGEX = Regex(
        "(?i)\\b(otp|code|pin|verification|verify|passcode|pass\\s*code|auth|token|2fa|one[-\\s]?time)\\b"
    )
    private val CANDIDATE_DIGITS_REGEX = Regex("\\b(\\d{4,8})\\b")
    private val URL_REGEX = Regex("https?://[^\\s<>\"'\\]\\)]+")
    private val TRAILING_URL_PUNCTUATION = charArrayOf('.', ',', ';', '!', '?', ':', ')', ']')
    private val WHITESPACE_REGEX = Regex("\\s+")

    private val TRACKING_PARAM_NAMES = setOf(
        "fbclid",
        "gclid",
        "dclid",
        "msclkid",
        "yclid",
        "mc_cid",
        "mc_eid",
        "igshid",
        "si",
        "ref",
        "ref_src",
        "ref_url",
        "spm",
        "scid",
        "vero_id",
        "_hsenc",
        "_hsmi",
        "mkt_tok",
        "oly_enc_id",
        "oly_anon_id",
        "share_source",
        "mibextid"
    )

    fun analyze(
        text: String,
        createdAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): ClipboardInsights = ClipboardInsights(
        relativeTime = formatRelativeTime(createdAtMs, nowMs),
        otpCode = extractOtpCode(text),
        cleanUrl = extractCleanUrl(text)
    )

    fun formatRelativeTime(createdAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val elapsedMs = (nowMs - createdAtMs).coerceAtLeast(0L)
        val minutes = elapsedMs / 60_000L
        if (minutes < 1L) return "Just now"
        if (minutes < 60L) return "${minutes}m ago"
        val hours = minutes / 60L
        if (hours < 24L) return "${hours}h ago"
        val days = hours / 24L
        return "${days}d ago"
    }

    fun extractOtpCode(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        if (PURE_OTP_REGEX.matches(trimmed)) return trimmed
        if (!OTP_CONTEXT_REGEX.containsMatchIn(trimmed)) return null

        // Avoid pulling digits out of URLs or long phone numbers.
        val withoutUrls = URL_REGEX.replace(trimmed, " ")
        val matches = CANDIDATE_DIGITS_REGEX.findAll(withoutUrls).map { it.groupValues[1] }.toList()
        if (matches.isEmpty()) return null
        return matches.firstOrNull { it.length == 6 } ?: matches.first()
    }

    fun extractCleanUrl(text: String): CleanUrlResult? {
        val rawMatch = URL_REGEX.find(text)?.value ?: return null
        val trimmedUrl = rawMatch.trimEnd(*TRAILING_URL_PUNCTUATION)
        val qIdx = trimmedUrl.indexOf('?')
        if (qIdx < 0 || qIdx == trimmedUrl.lastIndex) return null

        val hashIdx = trimmedUrl.indexOf('#', startIndex = qIdx + 1)
        val base = trimmedUrl.substring(0, qIdx)
        val queryPart = if (hashIdx >= 0) {
            trimmedUrl.substring(qIdx + 1, hashIdx)
        } else {
            trimmedUrl.substring(qIdx + 1)
        }
        val fragment = if (hashIdx >= 0) trimmedUrl.substring(hashIdx) else ""

        if (queryPart.isEmpty()) return null
        val params = queryPart.split('&')
        val kept = mutableListOf<String>()
        var removedCount = 0

        for (param in params) {
            if (param.isEmpty()) continue
            val eqIdx = param.indexOf('=')
            val key = (if (eqIdx >= 0) param.substring(0, eqIdx) else param).lowercase()
            if (isTrackingParam(key)) {
                removedCount++
            } else {
                kept += param
            }
        }

        if (removedCount == 0) return null
        val cleaned = buildString {
            append(base)
            if (kept.isNotEmpty()) {
                append('?')
                append(kept.joinToString("&"))
            }
            append(fragment)
        }
        return CleanUrlResult(
            originalUrl = trimmedUrl,
            cleanUrl = cleaned,
            removedTrackerCount = removedCount
        )
    }

    fun filterHistoryItems(items: List<DecodedHistoryItem>, query: String): List<DecodedHistoryItem> {
        val tokens = query.trim().lowercase().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return items
        return items.filter { item ->
            val lower = item.text.lowercase()
            tokens.all { token -> lower.contains(token) }
        }
    }

    private fun isTrackingParam(lowerKey: String): Boolean =
        lowerKey.startsWith("utm_") || lowerKey in TRACKING_PARAM_NAMES
}
