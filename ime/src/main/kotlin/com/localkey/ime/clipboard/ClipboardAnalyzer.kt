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

    /**
     * Strips copied WhatsApp/Telegram timestamp & sender prefixes such as
     * `[12/11, 9:50 PM] Rahul: hey` or `12/11/26, 21:50 - Rahul: hey`.
     */
    fun sanitizeCopiedChatMessage(raw: String): String {
        val cleanedLines = raw.lineSequence()
            .map { line ->
                line.trim()
                    .replace(WHATSAPP_BRACKET_PREFIX_REGEX, "")
                    .replace(WHATSAPP_DASH_PREFIX_REGEX, "")
                    .replace(SHORT_TIME_PREFIX_REGEX, "")
                    .trim()
            }
            .filter { it.isNotEmpty() }
            .toList()
        return cleanedLines.joinToString("\n").take(420).trim()
    }

    fun isReplyEligibleMessage(raw: String): Boolean {
        val cleaned = sanitizeCopiedChatMessage(raw)
        if (cleaned.length !in 6..360) return false
        if (cleaned.count { it.isLetter() } < 2) return false
        if (extractOtpCode(cleaned) == cleaned) return false
        val withoutUrls = URL_REGEX.replace(cleaned, "").trim()
        if (withoutUrls.length < 4 && cleaned.contains("://")) return false
        return true
    }

    /**
     * Combines consecutive conversational clipboard copies made within [windowMs]
     * (e.g. multi-bubble bursts copied quickly) into one chronological prompt string.
     */
    fun mergeRecentChatBurst(
        newestFirstItems: List<DecodedHistoryItem>,
        nowMs: Long = System.currentTimeMillis(),
        windowMs: Long = 60_000L
    ): String? {
        if (newestFirstItems.isEmpty()) return null
        val anchorTime = newestFirstItems.first().createdAtMs
        if ((nowMs - anchorTime) > windowMs * 5L && !isReplyEligibleMessage(newestFirstItems.first().text)) {
            return null
        }

        val burst = ArrayList<String>(3)
        var prevTime = anchorTime
        for (item in newestFirstItems) {
            if ((prevTime - item.createdAtMs) > windowMs && burst.isNotEmpty()) break
            if (!isReplyEligibleMessage(item.text)) continue
            val clean = sanitizeCopiedChatMessage(item.text)
            if (clean.isNotEmpty() && !burst.contains(clean)) {
                burst.add(clean)
                prevTime = item.createdAtMs
                if (burst.size >= 3 || (anchorTime - item.createdAtMs) > windowMs) break
            }
        }
        return if (burst.isEmpty()) null else burst.asReversed().joinToString("\n")
    }

    private val WHATSAPP_BRACKET_PREFIX_REGEX =
        Regex("^\\[[^\\]]{4,32}]\\s+[^:\\n]{1,32}:\\s*")
    private val WHATSAPP_DASH_PREFIX_REGEX =
        Regex("^\\d{1,4}[/-]\\d{1,2}[/-]\\d{2,4},?\\s+\\d{1,2}:\\d{2}(?:\\s*[APMapm]{2})?\\s*-\\s*[^:\\n]{1,32}:\\s*")
    private val SHORT_TIME_PREFIX_REGEX =
        Regex("^\\[\\d{1,2}:\\d{2}(?:\\s*[APMapm]{2})?]\\s+[^:\\n]{1,32}:\\s*")

    private fun isTrackingParam(lowerKey: String): Boolean =
        lowerKey.startsWith("utm_") || lowerKey in TRACKING_PARAM_NAMES
}
