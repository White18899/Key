package com.localkey.storage.history

interface HistoryDao {
    fun upsert(record: HistoryRecord)
    fun findByHash(entryType: HistoryEntryType, contentHash: String): HistoryRecord?
    fun queryByType(entryType: HistoryEntryType, limit: Int): List<HistoryRecord>
    fun countByType(entryType: HistoryEntryType): Int
    fun setPinned(id: String, pinned: Boolean)
    fun findById(id: String): HistoryRecord?
    fun deleteById(id: String): Int
    fun deleteByType(entryType: HistoryEntryType): Int
    fun deleteExpired(nowMs: Long): Int
    fun trimUnpinnedExceedingCap(entryType: HistoryEntryType, maxRows: Int): Int
    fun deleteAll(): Int
    fun vacuumIfNeeded(deletedCount: Int)
}
