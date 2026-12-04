package com.localkey.ai

import com.localkey.nativebridge.NativeEngineBridge
import com.localkey.storage.models.LocalModelStore
import java.util.concurrent.Executors
import java.util.concurrent.Future

data class TextInferenceOutput(
    val text: String,
    val usedNativeModel: Boolean,
    val profileUsed: LlmProfile,
    val statusNote: String
)

/**
 * Serializes llama.cpp Qwen 3 inference on a dedicated single worker thread
 * and reports honestly when no GGUF model or NDK runtime is present yet.
 */
class TextAiEngine(
    private val modelStore: LocalModelStore,
    private val lifecycleManager: ModelLifecycleManager
) {
    private val executor = Executors.newSingleThreadExecutor()
    private var currentTask: Future<*>? = null
    private var loadedModelPath: String? = null

    fun isModelInstalled(profile: LlmProfile): Boolean =
        modelStore.isPackInstalled(profile.id, ".gguf")

    fun runTaskAsync(
        profile: LlmProfile,
        prompt: String,
        maxTokens: Int,
        temperature: Float,
        onToken: (String) -> Unit = {},
        onComplete: (TextInferenceOutput) -> Unit,
        onError: (String) -> Unit
    ) {
        NativeEngineBridge.cancelLlmGeneration()
        currentTask?.cancel(false)
        currentTask = executor.submit {
            runCatching {
                val slot = ModelLifecycleManager.slotForProfile(profile)
                lifecycleManager.acquireSlot(slot)

                val ggufFile = modelStore.primaryFileFor(profile.id, ".gguf")
                if (ggufFile == null || !ggufFile.exists()) {
                    onComplete(
                        TextInferenceOutput(
                            text = "",
                            usedNativeModel = false,
                            profileUsed = profile,
                            statusNote = "No .gguf imported for ${profile.displayName} (import via LocalKey app)"
                        )
                    )
                    return@submit
                }

                if (!NativeEngineBridge.isNativeLoaded) {
                    onComplete(
                        TextInferenceOutput(
                            text = "",
                            usedNativeModel = false,
                            profileUsed = profile,
                            statusNote = "GGUF ready (${ggufFile.name}); compile native llama.cpp (NDK+CMake) to run inference"
                        )
                    )
                    return@submit
                }

                if (loadedModelPath != ggufFile.absolutePath || !NativeEngineBridge.isLlmLoaded()) {
                    val loaded = NativeEngineBridge.loadLlmModel(
                        modelPath = ggufFile.absolutePath,
                        nCtx = 512,
                        nThreads = 4
                    )
                    if (!loaded) {
                        onError("Failed to load ${ggufFile.name} in llama.cpp")
                        return@submit
                    }
                    loadedModelPath = ggufFile.absolutePath
                }

                val raw = NativeEngineBridge.generateLlm(
                    prompt = prompt,
                    maxTokens = maxTokens,
                    temperature = temperature,
                    stopSequences = Qwen3PromptBuilder.STOP_SEQUENCES,
                    listener = { piece -> onToken(piece) }
                ).orEmpty()

                lifecycleManager.touchSlot(slot)
                val cleaned = Qwen3PromptBuilder.stripThinkTags(raw)
                onComplete(
                    TextInferenceOutput(
                        text = cleaned,
                        usedNativeModel = true,
                        profileUsed = profile,
                        statusNote = "Generated locally with ${profile.displayName}"
                    )
                )
            }.onFailure { err ->
                onError(err.message ?: "Text AI execution error")
            }
        }
    }

    fun cancelActive() {
        NativeEngineBridge.cancelLlmGeneration()
        currentTask?.cancel(false)
    }

    fun unloadNative() {
        NativeEngineBridge.cancelLlmGeneration()
        NativeEngineBridge.unloadLlmModel()
        loadedModelPath = null
    }

    fun shutdown() {
        cancelActive()
        unloadNative()
        executor.shutdownNow()
    }
}
