package com.localkey.storage

import com.localkey.storage.crypto.AesGcmCipherProvider
import com.localkey.storage.snippets.EncryptedSnippetStore
import com.localkey.storage.snippets.TextSnippet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

class EncryptedSnippetStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun jvmCipher(): AesGcmCipherProvider {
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
    fun roundTripsUpsertMatchPrefixAndDeleteWithEncryption() {
        val file = File(tempFolder.root, "snippets.bin")
        val store = EncryptedSnippetStore(file, jvmCipher())

        // Starter snippets exist before first write
        assertTrue(store.list().any { it.trigger == "/omw" })

        assertTrue(store.upsert("mail", "sam@example.com"))
        assertTrue(store.upsert("/upi", "sam@okbank"))
        assertFalse(store.upsert("/", "invalid empty trigger"))

        // Verify stored file does not contain plaintext snippet values
        val rawDiskText = file.readBytes().toString(Charsets.UTF_8)
        assertFalse(rawDiskText.contains("sam@example.com"))

        val listed = store.list()
        assertTrue(listed.contains(TextSnippet("/mail", "sam@example.com")))
        assertTrue(listed.contains(TextSnippet("/upi", "sam@okbank")))

        val matches = EncryptedSnippetStore.matchPrefix(listed, "/ma")
        assertEquals(listOf(TextSnippet("/mail", "sam@example.com")), matches)

        assertTrue(store.delete("/mail"))
        assertFalse(store.list().any { it.trigger == "/mail" })
    }
}
