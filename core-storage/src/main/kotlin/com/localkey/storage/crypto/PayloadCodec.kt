package com.localkey.storage.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class EncodedPayload(
    val compressionCodec: String,
    val iv: ByteArray,
    val cipherBlob: ByteArray,
    val contentHash: String,
    val uncompressedSize: Int
)

interface AesGcmCipherProvider {
    fun encrypt(plainBytes: ByteArray): Pair<ByteArray, ByteArray>
    fun decrypt(iv: ByteArray, cipherBytes: ByteArray): ByteArray
    fun deleteKey() {}
}

/**
 * Hardware-backed Android Keystore AES-256-GCM cipher provider.
 */
class AndroidKeystoreCipherProvider(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : AesGcmCipherProvider {

    override fun encrypt(plainBytes: ByteArray): Pair<ByteArray, ByteArray> {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val encrypted = cipher.doFinal(plainBytes)
        return cipher.iv to encrypted
    }

    override fun decrypt(iv: ByteArray, cipherBytes: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(cipherBytes)
    }

    override fun deleteKey() {
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(keyAlias)) {
                keyStore.deleteEntry(keyAlias)
            }
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "localkey_history_aes256_gcm"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_BITS = 128
    }
}

/**
 * Compresses plaintext BEFORE encrypting with AES-256-GCM.
 * Encrypted data has maximum entropy, so compression must always precede encryption.
 */
class PayloadCodec(
    private val cipherProvider: AesGcmCipherProvider
) {
    fun encode(plainText: String): EncodedPayload {
        val utf8Bytes = plainText.toByteArray(StandardCharsets.UTF_8)
        val compressed = gzipCompress(utf8Bytes)
        val (iv, cipherBlob) = cipherProvider.encrypt(compressed)
        return EncodedPayload(
            compressionCodec = CODEC_GZIP,
            iv = iv,
            cipherBlob = cipherBlob,
            contentHash = sha256Hex(utf8Bytes),
            uncompressedSize = utf8Bytes.size
        )
    }

    fun decode(compressionCodec: String, iv: ByteArray, cipherBlob: ByteArray): String {
        val compressed = cipherProvider.decrypt(iv, cipherBlob)
        val utf8Bytes = when (compressionCodec) {
            CODEC_GZIP -> gzipDecompress(compressed)
            else -> throw IllegalArgumentException("Unsupported codec: $compressionCodec")
        }
        return String(utf8Bytes, StandardCharsets.UTF_8)
    }

    private fun gzipCompress(input: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(input) }
        return out.toByteArray()
    }

    private fun gzipDecompress(input: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(input)).use { gzip ->
            gzip.copyTo(out)
        }
        return out.toByteArray()
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val CODEC_GZIP = "gzip"
    }
}
