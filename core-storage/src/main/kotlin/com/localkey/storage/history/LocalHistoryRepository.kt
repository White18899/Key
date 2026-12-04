package com.localkey.storage.history

import android.content.Context
import com.localkey.storage.cache.TtsCacheCleaner
import com.localkey.storage.crypto.AesGcmCipherProvider
import com.localkey.storage.crypto.AndroidKeystoreCipherProvider
import com.localkey.storage.crypto.PayloadCodec
import java.io.File
import java.util.UUID

/**
 * High-level privacy-aware repository for compressed + encrypted local history.
 * Handles deduplication, per-type opt-in toggles, row caps, TTL pruning, and panic wipe.
 */
class LocalHistoryRepository(
    private val dao: HistoryDao,
    private val cipherProvider: AesGcmCipherProvider,
    val settings: HistorySettings,
    private val ttsCacheCleaner: TtsCacheCleaner? = null,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val codec = PayloadCodec(cipherProvider)

    @Synchronized
    fun save(
        entryType: HistoryEntryType,
        plainText: String,
        isSensitiveContext: Boolean = false,
        isPinned: Boolean = false
    ): Boolean {
        if (isSensitiveContext || !settings.isTypeEnabled(entryType)) return false
        val trimmed = plainText.trim()
        if (trimmed.isEmpty()) return false

        val now = nowProvider()
        val expiresAt = now + settings.getTtlMs(entryType)
        val encoded = codec.encode(trimmed)

        val existing = dao.findByHash(entryType, encoded.contentHash)
        val record = HistoryRecord(
            id = existing?.id ?: UUID.randomUUID().toString(),
            entryType = entryType,
            createdAtMs = now,
            expiresAtMs = expiresAt,
            isPinned = existing?.isPinned ?: isPinned,
            contentHash = encoded.contentHash,
            compressionCodec = encoded.compressionCodec,
            iv = encoded.iv,
            payloadBlob = encoded.cipherBlob
        )
        dao.upsert(record)
        val trimmedCount = dao.trimUnpinnedExceedingCap(entryType, entryType.maxRows)
        dao.vacuumIfNeeded(trimmedCount)
        return true
    }

    @Synchronized
    fun list(entryType: HistoryEntryType, limit: Int = 50): List<DecodedHistoryItem> {
        val now = nowProvider()
        val records = dao.queryByType(entryType, limit)
        return records.mapNotNull { rec ->
            if (!rec.isPinned && rec.expiresAtMs < now) {
                return@mapNotNull null
            }
            val text = runCatching {
                codec.decode(rec.compressionCodec, rec.iv, rec.payloadBlob)
            }.getOrNull() ?: return@mapNotNull null

            DecodedHistoryItem(
                id = rec.id,
                entryType = rec.entryType,
                text = text,
                createdAtMs = rec.createdAtMs,
                expiresAtMs = rec.expiresAtMs,
                isPinned = rec.isPinned,
                compressedBytes = rec.payloadBlob.size
            )
        }
    }

    @Synchronized
    fun search(query: String, entryType: HistoryEntryType, limit: Int = 30): List<DecodedHistoryItem> {
        val q = query.trim()
        val all = list(entryType, entryType.maxRows)
        if (q.isEmpty()) return all.take(limit)
        return all.filter { it.text.contains(q, ignoreCase = true) }.take(limit)
    }

    @Synchronized
    fun togglePin(id: String): Boolean {
        val existing = dao.findById(id) ?: return false
        val next = !existing.isPinned
        dao.setPinned(id, next)
        return next
    }

    @Synchronized
    fun delete(id: String): Boolean {
        val deleted = dao.deleteById(id)
        dao.vacuumIfNeeded(deleted)
        return deleted > 0
    }

    @Synchronized
    fun clearType(entryType: HistoryEntryType): Int {
        val deleted = dao.deleteByType(entryType)
        dao.vacuumIfNeeded(deleted)
        return deleted
    }

    @Synchronized
    fun count(entryType: HistoryEntryType): Int = dao.countByType(entryType)

    @Synchronized
    fun pruneExpired(): Int {
        val deleted = dao.deleteExpired(nowProvider())
        dao.vacuumIfNeeded(deleted)
        return deleted
    }

    @Synchronized
    fun panicWipeAll(): Int {
        val deleted = dao.deleteAll()
        dao.vacuumIfNeeded(Int.MAX_VALUE)
        ttsCacheCleaner?.clearAll()
        cipherProvider.deleteKey()
        return deleted
    }

    companion object {
        @Volatile
        private var instance: LocalHistoryRepository? = null

        fun getInstance(context: Context): LocalHistoryRepository {
            return instance ?: synchronized(this) {
                instance ?: LocalHistoryRepository(
                    dao = SqliteHistoryDao(context),
                    cipherProvider = AndroidKeystoreCipherProvider(),
                    settings = SharedPrefsHistorySettings(context),
                    ttsCacheCleaner = TtsCacheCleaner(File(context.cacheDir, "tts"))
                ).also { instance = it }
            }
        }
    }
}
