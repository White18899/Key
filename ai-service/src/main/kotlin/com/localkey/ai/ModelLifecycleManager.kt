package com.localkey.ai

enum class LlmProfile(val id: String, val displayName: String, val isHeavy: Boolean) {
    FAST_0_6B("qwen3-0.6b", "Qwen 3 0.6B (Fast)", isHeavy = false),
    QUALITY_1_7B("qwen3-1.7b", "Qwen 3 1.7B (Quality)", isHeavy = true);

    companion object {
        fun fromId(id: String): LlmProfile = entries.firstOrNull { it.id == id } ?: FAST_0_6B
    }
}

enum class ManagedModelSlot(val isHeavy: Boolean, val idleTimeoutMs: Long) {
    QWEN3_0_6B(isHeavy = false, idleTimeoutMs = 60_000L),
    QWEN3_1_7B(isHeavy = true, idleTimeoutMs = 60_000L),
    WHISPER_SMALL(isHeavy = true, idleTimeoutMs = 30_000L),
    PARAKEET_TDT(isHeavy = true, idleTimeoutMs = 60_000L),
    ZIPFORMER_STREAMING(isHeavy = false, idleTimeoutMs = 30_000L),
    KOKORO_82M_EN(isHeavy = false, idleTimeoutMs = 45_000L),
    PIPER_HI_IN(isHeavy = false, idleTimeoutMs = 45_000L)
}

/**
 * Enforces the single-heavy-model lock, idle auto-unload timeouts, and thermal fallback on 8 GB RAM devices:
 * loading a heavy model (e.g. Qwen 3 1.7B or Whisper small) automatically unloads
 * any other active heavy model first.
 */
class ModelLifecycleManager(
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val onUnloadCallback: (ManagedModelSlot) -> Unit = {}
) {
    private val loadedSlots = linkedMapOf<ManagedModelSlot, Long>()
    var activeLlmProfile: LlmProfile = LlmProfile.FAST_0_6B
        private set

    var autoAdaptiveEnabled: Boolean = true

    @Synchronized
    fun setLlmProfile(profile: LlmProfile) {
        if (activeLlmProfile != profile) {
            val previousSlot = slotForProfile(activeLlmProfile)
            unloadSlot(previousSlot)
            activeLlmProfile = profile
        }
    }

    @Synchronized
    fun effectiveLlmProfile(isThermallyThrottled: Boolean): LlmProfile {
        if (autoAdaptiveEnabled && isThermallyThrottled && activeLlmProfile == LlmProfile.QUALITY_1_7B) {
            return LlmProfile.FAST_0_6B
        }
        return activeLlmProfile
    }

    @Synchronized
    fun acquireSlot(slot: ManagedModelSlot): Set<ManagedModelSlot> {
        val unloaded = mutableSetOf<ManagedModelSlot>()
        if (slot.isHeavy) {
            val conflictingHeavy = loadedSlots.keys.filter { it.isHeavy && it != slot }
            conflictingHeavy.forEach { target ->
                unloadSlot(target)
                unloaded.add(target)
            }
        }
        if (slot == ManagedModelSlot.QWEN3_0_6B && loadedSlots.containsKey(ManagedModelSlot.QWEN3_1_7B)) {
            unloadSlot(ManagedModelSlot.QWEN3_1_7B)
            unloaded.add(ManagedModelSlot.QWEN3_1_7B)
        } else if (slot == ManagedModelSlot.QWEN3_1_7B && loadedSlots.containsKey(ManagedModelSlot.QWEN3_0_6B)) {
            unloadSlot(ManagedModelSlot.QWEN3_0_6B)
            unloaded.add(ManagedModelSlot.QWEN3_0_6B)
        }
        loadedSlots[slot] = nowProvider()
        return unloaded
    }

    @Synchronized
    fun touchSlot(slot: ManagedModelSlot) {
        if (loadedSlots.containsKey(slot)) {
            loadedSlots[slot] = nowProvider()
        }
    }

    @Synchronized
    fun evictExpiredIdleSlots(): Set<ManagedModelSlot> {
        val now = nowProvider()
        val expired = loadedSlots.entries
            .filter { (slot, lastUsedMs) -> (now - lastUsedMs) >= slot.idleTimeoutMs }
            .map { it.key }
        expired.forEach(::unloadSlot)
        return expired.toSet()
    }

    @Synchronized
    fun nextIdleCheckDelayMs(): Long? {
        if (loadedSlots.isEmpty()) return null
        val now = nowProvider()
        return loadedSlots.entries.minOf { (slot, lastUsedMs) ->
            (slot.idleTimeoutMs - (now - lastUsedMs)).coerceAtLeast(250L)
        }
    }

    @Synchronized
    fun unloadSlot(slot: ManagedModelSlot) {
        if (loadedSlots.remove(slot) != null) {
            onUnloadCallback(slot)
        }
    }

    @Synchronized
    fun unloadAll() {
        val snapshot = loadedSlots.keys.toList()
        loadedSlots.clear()
        snapshot.forEach(onUnloadCallback)
    }

    @Synchronized
    fun loadedModels(): Set<ManagedModelSlot> = loadedSlots.keys.toSet()

    companion object {
        fun slotForProfile(profile: LlmProfile): ManagedModelSlot =
            if (profile == LlmProfile.QUALITY_1_7B) ManagedModelSlot.QWEN3_1_7B else ManagedModelSlot.QWEN3_0_6B
    }
}
