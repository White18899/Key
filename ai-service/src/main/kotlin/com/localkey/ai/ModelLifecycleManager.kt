package com.localkey.ai

enum class LlmProfile(val id: String, val displayName: String, val isHeavy: Boolean) {
    FAST_0_6B("qwen3-0.6b", "Qwen 3 0.6B (Fast)", isHeavy = false),
    QUALITY_1_7B("qwen3-1.7b", "Qwen 3 1.7B (Quality)", isHeavy = true);

    companion object {
        fun fromId(id: String): LlmProfile = entries.firstOrNull { it.id == id } ?: FAST_0_6B
    }
}

enum class ManagedModelSlot(val isHeavy: Boolean) {
    QWEN3_0_6B(isHeavy = false),
    QWEN3_1_7B(isHeavy = true),
    WHISPER_SMALL(isHeavy = true),
    ZIPFORMER_STREAMING(isHeavy = false),
    KOKORO_82M_EN(isHeavy = false),
    PIPER_HI_IN(isHeavy = false)
}

/**
 * Enforces the single-heavy-model lock on 8 GB RAM devices:
 * loading a heavy model (e.g. Qwen 3 1.7B or Whisper small) automatically unloads
 * any other active heavy model first.
 */
class ModelLifecycleManager(
    private val onUnloadCallback: (ManagedModelSlot) -> Unit = {}
) {
    private val loadedSlots = linkedSetOf<ManagedModelSlot>()
    var activeLlmProfile: LlmProfile = LlmProfile.FAST_0_6B
        private set

    @Synchronized
    fun setLlmProfile(profile: LlmProfile) {
        if (activeLlmProfile != profile) {
            val previousSlot = if (activeLlmProfile == LlmProfile.QUALITY_1_7B) {
                ManagedModelSlot.QWEN3_1_7B
            } else {
                ManagedModelSlot.QWEN3_0_6B
            }
            unloadSlot(previousSlot)
            activeLlmProfile = profile
        }
    }

    @Synchronized
    fun acquireSlot(slot: ManagedModelSlot): Set<ManagedModelSlot> {
        val unloaded = mutableSetOf<ManagedModelSlot>()
        if (slot.isHeavy) {
            val conflictingHeavy = loadedSlots.filter { it.isHeavy && it != slot }
            conflictingHeavy.forEach { target ->
                unloadSlot(target)
                unloaded.add(target)
            }
        }
        // Only keep one LLM variant loaded at a time.
        if (slot == ManagedModelSlot.QWEN3_0_6B && loadedSlots.contains(ManagedModelSlot.QWEN3_1_7B)) {
            unloadSlot(ManagedModelSlot.QWEN3_1_7B)
            unloaded.add(ManagedModelSlot.QWEN3_1_7B)
        } else if (slot == ManagedModelSlot.QWEN3_1_7B && loadedSlots.contains(ManagedModelSlot.QWEN3_0_6B)) {
            unloadSlot(ManagedModelSlot.QWEN3_0_6B)
            unloaded.add(ManagedModelSlot.QWEN3_0_6B)
        }
        loadedSlots.add(slot)
        return unloaded
    }

    @Synchronized
    fun unloadSlot(slot: ManagedModelSlot) {
        if (loadedSlots.remove(slot)) {
            onUnloadCallback(slot)
        }
    }

    @Synchronized
    fun unloadAll() {
        val snapshot = loadedSlots.toList()
        loadedSlots.clear()
        snapshot.forEach(onUnloadCallback)
    }

    @Synchronized
    fun loadedModels(): Set<ManagedModelSlot> = loadedSlots.toSet()
}
