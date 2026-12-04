package com.localkey.storage.ngram

import com.localkey.storage.crypto.AesGcmCipherProvider
import com.localkey.storage.crypto.PayloadCodec
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

data class NgramSnapshot(
    val unigrams: Map<String, Int>,
    val bigrams: Map<String, Int>
)

/**
 * Persists compact personal unigram/bigram frequency tables in a compressed + AES-GCM encrypted file.
 * Raw typed sentences are never stored.
 */
class EncryptedNgramPersistence(
    private val targetFile: File,
    cipherProvider: AesGcmCipherProvider
) {
    private val codec = PayloadCodec(cipherProvider)

    fun save(snapshot: NgramSnapshot) {
        val lines = buildString {
            snapshot.unigrams.forEach { (k, v) -> append("U\t").append(k).append('\t').append(v).append('\n') }
            snapshot.bigrams.forEach { (k, v) -> append("B\t").append(k).append('\t').append(v).append('\n') }
        }
        val encoded = codec.encode(lines)
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { dos ->
            dos.writeUTF(encoded.compressionCodec)
            dos.writeInt(encoded.iv.size)
            dos.write(encoded.iv)
            dos.writeInt(encoded.cipherBlob.size)
            dos.write(encoded.cipherBlob)
        }
        targetFile.parentFile?.mkdirs()
        targetFile.writeBytes(out.toByteArray())
    }

    fun load(): NgramSnapshot {
        if (!targetFile.exists()) return NgramSnapshot(emptyMap(), emptyMap())
        return runCatching {
            val bytes = targetFile.readBytes()
            DataInputStream(ByteArrayInputStream(bytes)).use { dis ->
                val compressionCodec = dis.readUTF()
                val iv = ByteArray(dis.readInt()).also { dis.readFully(it) }
                val blob = ByteArray(dis.readInt()).also { dis.readFully(it) }
                val plain = codec.decode(compressionCodec, iv, blob)
                val unigrams = mutableMapOf<String, Int>()
                val bigrams = mutableMapOf<String, Int>()
                plain.lineSequence().forEach { line ->
                    if (line.isBlank()) return@forEach
                    val parts = line.split('\t')
                    when (parts.firstOrNull()) {
                        "U" -> if (parts.size == 3) {
                            parts[2].toIntOrNull()?.let { unigrams[parts[1]] = it }
                        }
                        "B" -> if (parts.size == 4) {
                            parts[3].toIntOrNull()?.let { bigrams["${parts[1]}\t${parts[2]}"] = it }
                        }
                    }
                }
                NgramSnapshot(unigrams, bigrams)
            }
        }.getOrDefault(NgramSnapshot(emptyMap(), emptyMap()))
    }

    fun delete() {
        if (targetFile.exists()) {
            targetFile.delete()
        }
    }
}
