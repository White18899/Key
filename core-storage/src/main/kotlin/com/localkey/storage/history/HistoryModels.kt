package com.localkey.storage.history

/**
 * Categories of locally stored keyboard history.
 * Sensitive fields (passwords, OTPs, incognito) are never persisted.
 */
enum class HistoryEntryType(
    val defaultEnabled: Boolean,
    val defaultTtlMs: Long,
    val maxRows: Int
) {
    CLIPBOARD(defaultEnabled = true, defaultTtlMs = 24L * 60L * 60L * 1000L, maxRows = 100),
    VTT(defaultEnabled = true, defaultTtlMs = 7L * 24L * 60L * 60L * 1000L, maxRows = 200),
    AI_EDIT(defaultEnabled = true, defaultTtlMs = 7L * 24L * 60L * 60L * 1000L, maxRows = 200),
    TYPED(defaultEnabled = false, defaultTtlMs = 24L * 60L * 60L * 1000L, maxRows = 100)
}

data class HistoryRecord(
    val id: String,
    val entryType: HistoryEntryType,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val isPinned: Boolean,
    val contentHash: String,
    val compressionCodec: String,
    val iv: ByteArray,
    val payloadBlob: ByteArray
)

data class DecodedHistoryItem(
    val id: String,
    val entryType: HistoryEntryType,
    val text: String,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val isPinned: Boolean,
    val compressedBytes: Int
)
