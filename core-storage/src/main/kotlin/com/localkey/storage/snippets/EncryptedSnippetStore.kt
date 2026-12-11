package com.localkey.storage.snippets

import com.localkey.storage.crypto.AesGcmCipherProvider
import com.localkey.storage.crypto.PayloadCodec
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

data class TextSnippet(
    val trigger: String,
    val expansion: String
)

/**
 * Persists user-defined slash text shortcuts (e.g. /mail, /upi, /addr) in a
 * compressed + AES-GCM encrypted local binary file.
 */
class EncryptedSnippetStore(
    private val targetFile: File,
    cipherProvider: AesGcmCipherProvider
) {
    private val codec = PayloadCodec(cipherProvider)

    @Synchronized
    fun list(): List<TextSnippet> {
        if (!targetFile.exists()) {
            return DEFAULT_STARTERS
        }
        return runCatching {
            val bytes = targetFile.readBytes()
            DataInputStream(ByteArrayInputStream(bytes)).use { dis ->
                val compressionCodec = dis.readUTF()
                val iv = ByteArray(dis.readInt()).also { dis.readFully(it) }
                val blob = ByteArray(dis.readInt()).also { dis.readFully(it) }
                val plain = codec.decode(compressionCodec, iv, blob)
                plain.lineSequence()
                    .filter { it.isNotBlank() }
                    .mapNotNull { line ->
                        val tab = line.indexOf('\t')
                        if (tab <= 0) return@mapNotNull null
                        val trig = normalizeTrigger(line.substring(0, tab)) ?: return@mapNotNull null
                        val exp = unescapeField(line.substring(tab + 1))
                        if (exp.isBlank()) null else TextSnippet(trig, exp)
                    }
                    .toList()
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun upsert(rawTrigger: String, rawExpansion: String): Boolean {
        val trigger = normalizeTrigger(rawTrigger) ?: return false
        val expansion = rawExpansion.trim()
        if (expansion.isEmpty()) return false
        val current = list().toMutableList()
        val idx = current.indexOfFirst { it.trigger == trigger }
        val updated = TextSnippet(trigger, expansion)
        if (idx >= 0) {
            current[idx] = updated
        } else {
            current.add(0, updated)
        }
        saveList(current)
        return true
    }

    @Synchronized
    fun delete(triggerRaw: String): Boolean {
        val trigger = normalizeTrigger(triggerRaw) ?: return false
        val current = list().toMutableList()
        val removed = current.removeAll { it.trigger == trigger }
        if (removed || !targetFile.exists()) {
            saveList(current)
        }
        return removed
    }

    private fun saveList(items: List<TextSnippet>) {
        val payload = items.joinToString("\n") { "${it.trigger}\t${escapeField(it.expansion)}" }
        val encoded = codec.encode(payload)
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

    private fun escapeField(raw: String): String =
        raw.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")

    private fun unescapeField(encoded: String): String {
        val sb = StringBuilder(encoded.length)
        var i = 0
        while (i < encoded.length) {
            val ch = encoded[i]
            if (ch == '\\' && i + 1 < encoded.length) {
                when (encoded[i + 1]) {
                    'n' -> {
                        sb.append('\n')
                        i += 2
                        continue
                    }
                    't' -> {
                        sb.append('\t')
                        i += 2
                        continue
                    }
                    '\\' -> {
                        sb.append('\\')
                        i += 2
                        continue
                    }
                }
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    companion object {
        private val DEFAULT_STARTERS = listOf(
            TextSnippet("/omw", "On my way! Be there soon."),
            TextSnippet("/shrug", "¯\\_(ツ)_/¯")
        )

        fun normalizeTrigger(raw: String): String? {
            val cleaned = raw.trim().lowercase().replace(Regex("\\s+"), "")
            val withSlash = if (cleaned.startsWith("/")) cleaned else "/$cleaned"
            if (withSlash.length < 2 || withSlash.length > 24) return null
            return withSlash
        }

        fun matchPrefix(snippets: List<TextSnippet>, rawQuery: String, limit: Int = 3): List<TextSnippet> {
            val q = rawQuery.trim().lowercase()
            if (!q.startsWith("/")) return emptyList()
            return snippets
                .filter { it.trigger.startsWith(q) }
                .sortedWith(compareBy<TextSnippet> { if (it.trigger == q) 0 else 1 }.thenBy { it.trigger.length })
                .take(limit)
        }
    }
}
