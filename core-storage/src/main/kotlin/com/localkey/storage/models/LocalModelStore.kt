package com.localkey.storage.models

import android.content.Context
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

data class ModelFileEntry(
    val relativePath: String,
    val sizeBytes: Long
)

data class ModelPackManifest(
    val id: String,
    val category: String,
    val displayName: String,
    val version: String,
    val license: String,
    val sha256: String,
    val minRamMb: Int,
    val estimatedRamMb: Int,
    val files: List<ModelFileEntry>
) {
    fun toJsonString(): String = buildString {
        append("{\n")
        append("  \"id\": \"").append(escapeJson(id)).append("\",\n")
        append("  \"category\": \"").append(escapeJson(category)).append("\",\n")
        append("  \"displayName\": \"").append(escapeJson(displayName)).append("\",\n")
        append("  \"version\": \"").append(escapeJson(version)).append("\",\n")
        append("  \"license\": \"").append(escapeJson(license)).append("\",\n")
        append("  \"sha256\": \"").append(escapeJson(sha256)).append("\",\n")
        append("  \"minRamMb\": ").append(minRamMb).append(",\n")
        append("  \"estimatedRamMb\": ").append(estimatedRamMb).append(",\n")
        append("  \"files\": [\n")
        files.forEachIndexed { index, f ->
            append("    {\"path\": \"").append(escapeJson(f.relativePath))
                .append("\", \"sizeBytes\": ").append(f.sizeBytes).append("}")
            if (index < files.lastIndex) append(",")
            append("\n")
        }
        append("  ]\n")
        append("}")
    }

    companion object {
        private fun escapeJson(value: String): String =
            value.replace("\\", "\\\\").replace("\"", "\\\"")

        fun fromJsonString(raw: String): ModelPackManifest {
            fun strField(name: String, default: String = ""): String {
                val match = Regex("\"$name\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(raw)
                return match?.groupValues?.get(1)
                    ?.replace("\\\"", "\"")
                    ?.replace("\\\\", "\\")
                    ?: default
            }

            fun intField(name: String, default: Int): Int {
                val match = Regex("\"$name\"\\s*:\\s*(\\d+)").find(raw)
                return match?.groupValues?.get(1)?.toIntOrNull() ?: default
            }

            val fileMatches = Regex(
                "\\{\\s*\"path\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"\\s*,\\s*\"sizeBytes\"\\s*:\\s*(\\d+)\\s*\\}"
            ).findAll(raw)
            val files = fileMatches.map { m ->
                ModelFileEntry(
                    relativePath = m.groupValues[1].replace("\\\"", "\"").replace("\\\\", "\\"),
                    sizeBytes = m.groupValues[2].toLongOrNull() ?: 0L
                )
            }.toList()

            return ModelPackManifest(
                id = strField("id"),
                category = strField("category"),
                displayName = strField("displayName"),
                version = strField("version", "1.0.0"),
                license = strField("license", "Apache-2.0"),
                sha256 = strField("sha256", ""),
                minRamMb = intField("minRamMb", 4096),
                estimatedRamMb = intField("estimatedRamMb", 512),
                files = files
            )
        }
    }
}

/**
 * Manages locally imported `.gguf` and `.onnx` model packs under filesDir/models/.
 */
class LocalModelStore(
    private val modelsRootDir: File
) {
    fun packDir(packId: String): File = File(modelsRootDir, packId)

    fun primaryFileFor(packId: String, extension: String): File? {
        val dir = packDir(packId)
        if (!dir.exists()) return null
        return dir.walkTopDown().firstOrNull {
            it.isFile && it.name.endsWith(extension, ignoreCase = true)
        }
    }

    fun findFileMatching(packId: String, predicate: (File) -> Boolean): File? {
        val dir = packDir(packId)
        if (!dir.exists()) return null
        return dir.walkTopDown().firstOrNull { it.isFile && predicate(it) }
    }

    fun isPackInstalled(packId: String, expectedExtension: String): Boolean =
        primaryFileFor(packId, expectedExtension)?.let { it.length() > 0L } == true

    /**
     * Extracts a multi-file ONNX/TTS/STT `.zip` archive into filesDir/models/<packId>/
     * with Zip Slip path-traversal protection.
     */
    fun importZipPack(
        packId: String,
        category: String,
        displayName: String,
        inputStream: InputStream
    ): ModelPackManifest {
        val dir = packDir(packId).apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }
        val canonicalRoot = dir.canonicalPath + File.separator
        val extracted = mutableListOf<ModelFileEntry>()
        val overallDigest = MessageDigest.getInstance("SHA-256")

        java.util.zip.ZipInputStream(inputStream).use { zis ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                val dest = File(dir, entry.name)
                if (!dest.canonicalPath.startsWith(canonicalRoot)) {
                    throw SecurityException("Blocked unsafe zip entry path: ${entry.name}")
                }
                dest.parentFile?.mkdirs()
                dest.outputStream().use { out ->
                    while (true) {
                        val read = zis.read(buf)
                        if (read <= 0) break
                        overallDigest.update(buf, 0, read)
                        out.write(buf, 0, read)
                    }
                }
                val relPath = dest.relativeTo(dir).path.replace('\\', '/')
                extracted.add(ModelFileEntry(relPath, dest.length()))
                zis.closeEntry()
            }
        }

        val sha256 = overallDigest.digest().joinToString("") { "%02x".format(it) }
        val manifest = ModelPackManifest(
            id = packId,
            category = category,
            displayName = displayName,
            version = "1.0.0",
            license = "Apache-2.0",
            sha256 = sha256,
            minRamMb = if (packId.contains("whisper") || packId.contains("parakeet") || packId.contains("1.7b")) 6144 else 4096,
            estimatedRamMb = when {
                packId.contains("whisper") || packId.contains("parakeet") -> 550
                packId.contains("zipformer") -> 150
                packId.contains("kokoro") -> 250
                else -> 100
            },
            files = extracted
        )
        File(dir, MANIFEST_FILE).writeText(manifest.toJsonString())
        return manifest
    }

    fun importSingleModelFile(
        packId: String,
        category: String,
        displayName: String,
        fileName: String,
        inputStream: InputStream
    ): ModelPackManifest {
        val dir = packDir(packId).apply {
            if (exists() && category == "stt") {
                deleteRecursively()
            }
            mkdirs()
        }
        val rawName = File(fileName).name
        val isGzip = rawName.endsWith(".gz", ignoreCase = true)
        val safeName = if (isGzip) {
            rawName.dropLast(3).ifBlank { "$packId.tzf" }
        } else {
            rawName
        }
        val destFile = File(dir, safeName)

        val digest = MessageDigest.getInstance("SHA-256")
        val sourceStream = if (isGzip) java.util.zip.GZIPInputStream(inputStream) else inputStream
        sourceStream.use { stream ->
            destFile.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                    out.write(buf, 0, read)
                }
            }
        }

        val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
        val manifest = ModelPackManifest(
            id = packId,
            category = category,
            displayName = displayName,
            version = "1.0.0",
            license = "Apache-2.0",
            sha256 = sha256,
            minRamMb = if (packId.contains("1.7b")) 6144 else 4096,
            estimatedRamMb = when {
                packId.contains("1.7b") -> 1450
                packId.contains("tinyasr") -> 120
                packId.contains("silero") -> 32
                else -> 750
            },
            files = listOf(ModelFileEntry(safeName, destFile.length()))
        )
        File(dir, MANIFEST_FILE).writeText(manifest.toJsonString())
        return manifest
    }

    fun readManifest(packId: String): ModelPackManifest? {
        val file = File(packDir(packId), MANIFEST_FILE)
        if (!file.exists()) return null
        return runCatching { ModelPackManifest.fromJsonString(file.readText()) }.getOrNull()
    }

    fun listInstalledPacks(): List<ModelPackManifest> {
        if (!modelsRootDir.exists()) return emptyList()
        return modelsRootDir.listFiles()
            ?.filter { it.isDirectory }
            ?.mapNotNull { readManifest(it.name) }
            ?.sortedBy { it.id }
            ?: emptyList()
    }

    fun totalInstalledBytes(): Long {
        if (!modelsRootDir.exists()) return 0L
        return modelsRootDir.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }

    fun verifyPackSha256(packId: String): Boolean {
        val manifest = readManifest(packId) ?: return false
        if (manifest.sha256.isBlank() || manifest.files.isEmpty()) return false
        val dir = packDir(packId)
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        for (entry in manifest.files) {
            val file = File(dir, entry.relativePath)
            if (!file.exists() || !file.isFile || file.length() != entry.sizeBytes) {
                return false
            }
            file.inputStream().use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                }
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        return actual.equals(manifest.sha256, ignoreCase = true)
    }

    fun deletePack(packId: String): Boolean {
        val dir = packDir(packId)
        return if (dir.exists()) dir.deleteRecursively() else false
    }

    companion object {
        private const val MANIFEST_FILE = "model_manifest.json"

        fun forContext(context: Context): LocalModelStore =
            LocalModelStore(File(context.applicationContext.filesDir, "models"))
    }
}
