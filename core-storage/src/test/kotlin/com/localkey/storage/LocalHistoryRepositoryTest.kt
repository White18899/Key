package com.localkey.storage

import com.localkey.storage.cache.TtsCacheCleaner
import com.localkey.storage.clipboard.SensitiveClipboardFilter
import com.localkey.storage.crypto.AesGcmCipherProvider
import com.localkey.storage.history.HistoryDao
import com.localkey.storage.history.HistoryEntryType
import com.localkey.storage.history.HistoryRecord
import com.localkey.storage.history.InMemoryHistorySettings
import com.localkey.storage.history.LocalHistoryRepository
import com.localkey.storage.ngram.EncryptedNgramPersistence
import com.localkey.storage.ngram.NgramSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

class LocalHistoryRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class InMemoryHistoryDao : HistoryDao {
        private val rows = LinkedHashMap<String, HistoryRecord>()

        override fun upsert(record: HistoryRecord) {
            rows[record.id] = record
        }

        override fun findByHash(entryType: HistoryEntryType, contentHash: String): HistoryRecord? =
            rows.values.firstOrNull { it.entryType == entryType && it.contentHash == contentHash }

        override fun queryByType(entryType: HistoryEntryType, limit: Int): List<HistoryRecord> =
            rows.values
                .filter { it.entryType == entryType }
                .sortedWith(compareByDescending<HistoryRecord> { it.isPinned }.thenByDescending { it.createdAtMs })
                .take(limit)

        override fun countByType(entryType: HistoryEntryType): Int =
            rows.values.count { it.entryType == entryType }

        override fun setPinned(id: String, pinned: Boolean) {
            rows[id]?.let { rows[id] = it.copy(isPinned = pinned) }
        }

        override fun findById(id: String): HistoryRecord? = rows[id]

        override fun deleteById(id: String): Int = if (rows.remove(id) != null) 1 else 0

        override fun deleteByType(entryType: HistoryEntryType): Int {
            val keys = rows.values.filter { it.entryType == entryType }.map { it.id }
            keys.forEach { rows.remove(it) }
            return keys.size
        }

        override fun deleteExpired(nowMs: Long): Int {
            val keys = rows.values.filter { !it.isPinned && it.expiresAtMs < nowMs }.map { it.id }
            keys.forEach { rows.remove(it) }
            return keys.size
        }

        override fun trimUnpinnedExceedingCap(entryType: HistoryEntryType, maxRows: Int): Int {
            val all = rows.values.filter { it.entryType == entryType }
            val excess = all.size - maxRows
            if (excess <= 0) return 0
            val toDelete = all.filter { !it.isPinned }.sortedBy { it.createdAtMs }.take(excess)
            toDelete.forEach { rows.remove(it.id) }
            return toDelete.size
        }

        override fun deleteAll(): Int {
            val count = rows.size
            rows.clear()
            return count
        }

        override fun vacuumIfNeeded(deletedCount: Int) {}
    }

    private fun testCipherProvider(): AesGcmCipherProvider {
        val secretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        return object : AesGcmCipherProvider {
            override fun encrypt(plainBytes: ByteArray): Pair<ByteArray, ByteArray> {
                val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
                return iv to cipher.doFinal(plainBytes)
            }

            override fun decrypt(iv: ByteArray, cipherBytes: ByteArray): ByteArray {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
                return cipher.doFinal(cipherBytes)
            }
        }
    }

    @Test
    fun repository_deduplicatesAndRespectsSensitiveAndOptInRules() {
        var now = 10_000_000L
        val settings = InMemoryHistorySettings()
        val repo = LocalHistoryRepository(
            dao = InMemoryHistoryDao(),
            cipherProvider = testCipherProvider(),
            settings = settings,
            nowProvider = { now }
        )

        // Sensitive context never saved
        assertFalse(repo.save(HistoryEntryType.CLIPBOARD, "my-secret-password", isSensitiveContext = true))
        // TYPED is opt-in (disabled by default)
        assertFalse(repo.save(HistoryEntryType.TYPED, "draft message"))

        // Save clipboard item twice -> deduplicated to 1 row with updated timestamp
        assertTrue(repo.save(HistoryEntryType.CLIPBOARD, "Hello LocalKey"))
        now += 5000L
        assertTrue(repo.save(HistoryEntryType.CLIPBOARD, "Hello LocalKey"))
        assertEquals(1, repo.count(HistoryEntryType.CLIPBOARD))
        assertEquals("Hello LocalKey", repo.list(HistoryEntryType.CLIPBOARD).first().text)

        // Enable TYPED -> now persists
        settings.setTypeEnabled(HistoryEntryType.TYPED, true)
        assertTrue(repo.save(HistoryEntryType.TYPED, "recovered draft"))
        assertEquals(1, repo.count(HistoryEntryType.TYPED))
    }

    @Test
    fun repository_pinnedItemsSurviveTtlExpirationAndPanicWipeClearsAll() {
        var now = 10_000_000L
        val ttsDir = tempFolder.newFolder("tts")
        File(ttsDir, "sample.pcm").writeBytes(ByteArray(256))

        val settings = InMemoryHistorySettings()
        val repo = LocalHistoryRepository(
            dao = InMemoryHistoryDao(),
            cipherProvider = testCipherProvider(),
            settings = settings,
            ttsCacheCleaner = TtsCacheCleaner(ttsDir),
            nowProvider = { now }
        )

        repo.save(HistoryEntryType.CLIPBOARD, "pinned snippet", isPinned = true)
        repo.save(HistoryEntryType.CLIPBOARD, "ephemeral snippet", isPinned = false)

        now += HistoryEntryType.CLIPBOARD.defaultTtlMs + 10_000L
        val pruned = repo.pruneExpired()
        assertEquals(1, pruned)
        val remaining = repo.list(HistoryEntryType.CLIPBOARD)
        assertEquals(1, remaining.size)
        assertEquals("pinned snippet", remaining.first().text)

        repo.panicWipeAll()
        assertEquals(0, repo.count(HistoryEntryType.CLIPBOARD))
        assertEquals(0, ttsDir.listFiles()?.size ?: 0)
    }

    @Test
    fun encryptedNgramPersistence_roundtripsCompactTables() {
        val file = File(tempFolder.newFolder("ngrams"), "ngram_stats.bin")
        val persistence = EncryptedNgramPersistence(file, testCipherProvider())
        val original = NgramSnapshot(
            unigrams = mapOf("localkey" to 12, "offline" to 7),
            bigrams = mapOf("localkey\toffline" to 4)
        )

        persistence.save(original)
        val loaded = persistence.load()
        assertEquals(original.unigrams, loaded.unigrams)
        assertEquals(original.bigrams, loaded.bigrams)
    }

    @Test
    fun sensitiveClipboardFilter_rejectsSensitiveAndOversizedText() {
        assertNull(SensitiveClipboardFilter.filterPlainText("otp-1234", isSensitiveFlag = true))
        assertNull(SensitiveClipboardFilter.filterPlainText("   ", isSensitiveFlag = false))
        assertNull(
            SensitiveClipboardFilter.filterPlainText(
                "x".repeat(SensitiveClipboardFilter.MAX_CLIP_CHARS + 1),
                isSensitiveFlag = false
            )
        )
        assertEquals("safe text", SensitiveClipboardFilter.filterPlainText("  safe text  ", isSensitiveFlag = false))
    }
}
