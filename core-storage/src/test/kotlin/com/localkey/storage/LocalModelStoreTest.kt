package com.localkey.storage

import com.localkey.storage.models.LocalModelStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream

class LocalModelStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun importsManifestAndDeletesModelPack() {
        val root = tempFolder.newFolder("models")
        val store = LocalModelStore(root)

        assertFalse(store.isPackInstalled("qwen3-0.6b", ".gguf"))

        val fakeGguf = "GGUF-test-weights-payload".toByteArray()
        val manifest = store.importSingleModelFile(
            packId = "qwen3-0.6b",
            category = "llm",
            displayName = "Qwen 3 0.6B (Fast)",
            fileName = "qwen3-0.6b-q4_k_m.gguf",
            inputStream = ByteArrayInputStream(fakeGguf)
        )

        assertTrue(store.isPackInstalled("qwen3-0.6b", ".gguf"))
        assertEquals(fakeGguf.size.toLong(), manifest.files.first().sizeBytes)
        assertEquals(64, manifest.sha256.length)
        assertTrue(store.verifyPackSha256("qwen3-0.6b"))
        assertEquals(1, store.listInstalledPacks().size)
        assertTrue(store.totalInstalledBytes() >= fakeGguf.size.toLong())

        // Tamper detection
        java.io.File(store.packDir("qwen3-0.6b"), "qwen3-0.6b-q4_k_m.gguf").appendText("tamper")
        assertFalse(store.verifyPackSha256("qwen3-0.6b"))

        val reloaded = store.readManifest("qwen3-0.6b")
        assertNotNull(reloaded)
        assertEquals(manifest.sha256, reloaded?.sha256)

        assertTrue(store.deletePack("qwen3-0.6b"))
        assertFalse(store.isPackInstalled("qwen3-0.6b", ".gguf"))
    }

    @Test
    fun importsZipPackAndBlocksZipSlipTraversal() {
        val root = tempFolder.newFolder("models_zip")
        val store = LocalModelStore(root)

        val validZipBytes = java.io.ByteArrayOutputStream().apply {
            java.util.zip.ZipOutputStream(this).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("zipformer/encoder.onnx"))
                zos.write("ONNX-ENC".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(java.util.zip.ZipEntry("zipformer/tokens.txt"))
                zos.write("a\nb\n".toByteArray())
                zos.closeEntry()
            }
        }.toByteArray()

        val manifest = store.importZipPack(
            packId = "zipformer-en",
            category = "stt",
            displayName = "Zipformer Streaming (EN)",
            inputStream = ByteArrayInputStream(validZipBytes)
        )
        assertEquals(2, manifest.files.size)
        assertTrue(store.isPackInstalled("zipformer-en", ".onnx"))

        val maliciousZipBytes = java.io.ByteArrayOutputStream().apply {
            java.util.zip.ZipOutputStream(this).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("../escaped.onnx"))
                zos.write("bad".toByteArray())
                zos.closeEntry()
            }
        }.toByteArray()

        var blocked = false
        try {
            store.importZipPack(
                packId = "bad-pack",
                category = "stt",
                displayName = "Bad",
                inputStream = ByteArrayInputStream(maliciousZipBytes)
            )
        } catch (_: SecurityException) {
            blocked = true
        }
        assertTrue(blocked)
    }
}
