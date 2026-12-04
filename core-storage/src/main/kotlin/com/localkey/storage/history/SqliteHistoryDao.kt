package com.localkey.storage.history

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class SqliteHistoryDao(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION),
    HistoryDao {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.rawQuery("PRAGMA auto_vacuum = INCREMENTAL", null).close()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_HISTORY (
                id TEXT PRIMARY KEY NOT NULL,
                entry_type TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                expires_at INTEGER NOT NULL,
                is_pinned INTEGER NOT NULL DEFAULT 0,
                content_hash TEXT NOT NULL,
                compression_codec TEXT NOT NULL,
                iv BLOB NOT NULL,
                payload_blob BLOB NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_history_type_created ON $TABLE_HISTORY(entry_type, created_at DESC)")
        db.execSQL("CREATE INDEX idx_history_expires ON $TABLE_HISTORY(expires_at)")
        db.execSQL("CREATE INDEX idx_history_hash ON $TABLE_HISTORY(entry_type, content_hash)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Initial v1 schema
    }

    override fun upsert(record: HistoryRecord) {
        val values = ContentValues().apply {
            put("id", record.id)
            put("entry_type", record.entryType.name)
            put("created_at", record.createdAtMs)
            put("expires_at", record.expiresAtMs)
            put("is_pinned", if (record.isPinned) 1 else 0)
            put("content_hash", record.contentHash)
            put("compression_codec", record.compressionCodec)
            put("iv", record.iv)
            put("payload_blob", record.payloadBlob)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_HISTORY,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    override fun findByHash(entryType: HistoryEntryType, contentHash: String): HistoryRecord? {
        val cursor = readableDatabase.query(
            TABLE_HISTORY,
            null,
            "entry_type = ? AND content_hash = ?",
            arrayOf(entryType.name, contentHash),
            null,
            null,
            "created_at DESC",
            "1"
        )
        return cursor.use { if (it.moveToFirst()) readRecord(it) else null }
    }

    override fun queryByType(entryType: HistoryEntryType, limit: Int): List<HistoryRecord> {
        val cursor = readableDatabase.query(
            TABLE_HISTORY,
            null,
            "entry_type = ?",
            arrayOf(entryType.name),
            null,
            null,
            "is_pinned DESC, created_at DESC",
            limit.toString()
        )
        val result = mutableListOf<HistoryRecord>()
        cursor.use {
            while (it.moveToNext()) {
                result.add(readRecord(it))
            }
        }
        return result
    }

    override fun countByType(entryType: HistoryEntryType): Int {
        val cursor = readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM $TABLE_HISTORY WHERE entry_type = ?",
            arrayOf(entryType.name)
        )
        return cursor.use { if (it.moveToFirst()) it.getInt(0) else 0 }
    }

    override fun setPinned(id: String, pinned: Boolean) {
        val values = ContentValues().apply {
            put("is_pinned", if (pinned) 1 else 0)
        }
        writableDatabase.update(TABLE_HISTORY, values, "id = ?", arrayOf(id))
    }

    override fun findById(id: String): HistoryRecord? {
        val cursor = readableDatabase.query(
            TABLE_HISTORY,
            null,
            "id = ?",
            arrayOf(id),
            null,
            null,
            null,
            "1"
        )
        return cursor.use { if (it.moveToFirst()) readRecord(it) else null }
    }

    override fun deleteById(id: String): Int =
        writableDatabase.delete(TABLE_HISTORY, "id = ?", arrayOf(id))

    override fun deleteByType(entryType: HistoryEntryType): Int =
        writableDatabase.delete(TABLE_HISTORY, "entry_type = ?", arrayOf(entryType.name))

    override fun deleteExpired(nowMs: Long): Int =
        writableDatabase.delete(
            TABLE_HISTORY,
            "expires_at < ? AND is_pinned = 0",
            arrayOf(nowMs.toString())
        )

    override fun trimUnpinnedExceedingCap(entryType: HistoryEntryType, maxRows: Int): Int {
        val count = countByType(entryType)
        val excess = count - maxRows
        if (excess <= 0) return 0
        writableDatabase.execSQL(
            """
            DELETE FROM $TABLE_HISTORY
            WHERE id IN (
                SELECT id FROM $TABLE_HISTORY
                WHERE entry_type = ? AND is_pinned = 0
                ORDER BY created_at ASC
                LIMIT ?
            )
            """.trimIndent(),
            arrayOf(entryType.name, excess.toString())
        )
        return (count - countByType(entryType)).coerceAtLeast(0)
    }

    override fun deleteAll(): Int = writableDatabase.delete(TABLE_HISTORY, null, null)

    override fun vacuumIfNeeded(deletedCount: Int) {
        if (deletedCount >= VACUUM_THRESHOLD) {
            runCatching { writableDatabase.execSQL("VACUUM") }
        } else if (deletedCount > 0) {
            runCatching { writableDatabase.rawQuery("PRAGMA incremental_vacuum(32)", null).close() }
        }
    }

    private fun readRecord(cursor: Cursor): HistoryRecord = HistoryRecord(
        id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
        entryType = HistoryEntryType.valueOf(cursor.getString(cursor.getColumnIndexOrThrow("entry_type"))),
        createdAtMs = cursor.getLong(cursor.getColumnIndexOrThrow("created_at")),
        expiresAtMs = cursor.getLong(cursor.getColumnIndexOrThrow("expires_at")),
        isPinned = cursor.getInt(cursor.getColumnIndexOrThrow("is_pinned")) != 0,
        contentHash = cursor.getString(cursor.getColumnIndexOrThrow("content_hash")),
        compressionCodec = cursor.getString(cursor.getColumnIndexOrThrow("compression_codec")),
        iv = cursor.getBlob(cursor.getColumnIndexOrThrow("iv")),
        payloadBlob = cursor.getBlob(cursor.getColumnIndexOrThrow("payload_blob"))
    )

    companion object {
        private const val DB_NAME = "localkey_history.db"
        private const val DB_VERSION = 1
        private const val TABLE_HISTORY = "local_history"
        private const val VACUUM_THRESHOLD = 25
    }
}
