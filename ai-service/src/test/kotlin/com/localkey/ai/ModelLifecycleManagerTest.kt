package com.localkey.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelLifecycleManagerTest {

    @Test
    fun singleHeavyModelLock_unloadsQwen17BWhenWhisperLoads() {
        val unloaded = mutableListOf<ManagedModelSlot>()
        val manager = ModelLifecycleManager { unloaded.add(it) }

        manager.setLlmProfile(LlmProfile.QUALITY_1_7B)
        manager.acquireSlot(ManagedModelSlot.QWEN3_1_7B)
        assertTrue(manager.loadedModels().contains(ManagedModelSlot.QWEN3_1_7B))

        val evicted = manager.acquireSlot(ManagedModelSlot.WHISPER_SMALL)
        assertEquals(setOf(ManagedModelSlot.QWEN3_1_7B), evicted)
        assertFalse(manager.loadedModels().contains(ManagedModelSlot.QWEN3_1_7B))
        assertTrue(manager.loadedModels().contains(ManagedModelSlot.WHISPER_SMALL))
        assertEquals(listOf(ManagedModelSlot.QWEN3_1_7B), unloaded)
    }

    @Test
    fun switchingLlmProfile_evictsPreviousLlmVariant() {
        val manager = ModelLifecycleManager()
        manager.acquireSlot(ManagedModelSlot.QWEN3_0_6B)
        assertEquals(setOf(ManagedModelSlot.QWEN3_0_6B), manager.loadedModels())

        manager.setLlmProfile(LlmProfile.QUALITY_1_7B)
        assertTrue(manager.loadedModels().isEmpty())
    }
}
