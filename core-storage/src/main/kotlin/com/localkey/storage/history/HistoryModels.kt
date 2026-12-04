package com.localkey.storage.history

/**
 * Categories of locally stored keyboard history.
 * Sensitive fields (passwords, OTPs, incognito) are never persisted.
 */
enum class HistoryEntryType {
    CLIPBOARD,
    VTT,
    AI_EDIT,
    TYPED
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
