package com.localkey.storage

import com.localkey.storage.cache.TtsCacheCleaner
import com.localkey.storage.crypto.AesGcmCipherProvider
import com.localkey.storage.crypto.PayloadCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

class StorageFoundationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun payloadCodec_compressesAndEncryptsRoundtrip() {
        val secretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val jvmCipher = object : AesGcmCipherProvider {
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

        val codec = PayloadCodec(jvmCipher)
        val repetitiveMessage = "LocalKey offline AI keyboard draft message. ".repeat(20)
        val encoded = codec.encode(repetitiveMessage)

        assertTrue(
            "Expected compressed+encrypted blob to be much smaller than raw UTF-8",
            encoded.cipherBlob.size < encoded.uncompressedSize / 2
        )
        val decoded = codec.decode(encoded.compressionCodec, encoded.iv, encoded.cipherBlob)
        assertEquals(repetitiveMessage, decoded)
    }

    @Test
    fun ttsCacheCleaner_enforcesTtlAndMaxSize() {
        val dir = tempFolder.newFolder("tts")
        val now = 10_000_000L

        val expired = File(dir, "expired.pcm").apply {
            writeBytes(ByteArray(1024))
            setLastModified(now - 20L * 60L * 1000L)
        }
        val oldActive = File(dir, "old_active.pcm").apply {
            writeBytes(ByteArray(1024))
            setLastModified(now - 5L * 60L * 1000L)
        }
        val newest = File(dir, "newest.pcm").apply {
            writeBytes(ByteArray(1024))
            setLastModified(now - 1_000L)
        }

        val cleaner = TtsCacheCleaner(
            ttsCacheDir = dir,
            maxBytes = 1500L,
            ttlMs = 15L * 60L * 1000L,
            nowProvider = { now }
        )
        val removed = cleaner.enforceLimits()

        assertEquals(2, removed)
        assertTrue(!expired.exists())
        assertTrue(!oldActive.exists())
        assertTrue(newest.exists())
        assertEquals(1024L, cleaner.currentSizeBytes())
    }
}
