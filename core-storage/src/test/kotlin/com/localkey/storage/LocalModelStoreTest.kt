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

        val reloaded = store.readManifest("qwen3-0.6b")
        assertNotNull(reloaded)
        assertEquals(manifest.sha256, reloaded?.sha256)

        assertTrue(store.deletePack("qwen3-0.6b"))
        assertFalse(store.isPackInstalled("qwen3-0.6b", ".gguf"))
    }
}
