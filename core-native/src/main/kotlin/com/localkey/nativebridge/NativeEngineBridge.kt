package com.localkey.nativebridge

fun interface LlmTokenListener {
    fun onToken(piece: String)
}

/**
 * Safe JNI entry point for native engines (llama.cpp, sherpa-onnx, Oboe, SymSpell+KenLM).
 * Falls back gracefully when NDK/CMake is not yet compiled.
 */
object NativeEngineBridge {
    val isNativeLoaded: Boolean by lazy {
        if (!BuildConfig.NATIVE_BUILD_ENABLED) {
            false
        } else {
            runCatching {
                System.loadLibrary("localkey_native")
                true
            }.getOrDefault(false)
        }
    }

    fun getRuntimeStatus(): String {
        return if (isNativeLoaded) {
            runCatching { nativeRuntimeInfo() }
                .getOrElse { "Native library loaded, JNI query failed: ${it.message}" }
        } else {
            "C++ bridge staged (install Android NDK + CMake + third_party/llama.cpp to compile)"
        }
    }

    fun loadLlmModel(modelPath: String, nCtx: Int = 1024, nThreads: Int = 4): Boolean {
        if (!isNativeLoaded) return false
        return runCatching { nativeLoadLlm(modelPath, nCtx, nThreads) }.getOrDefault(false)
    }

    fun unloadLlmModel() {
        if (!isNativeLoaded) return
        runCatching { nativeUnloadLlm() }
    }

    fun isLlmLoaded(): Boolean {
        if (!isNativeLoaded) return false
        return runCatching { nativeIsLlmLoaded() }.getOrDefault(false)
    }

    fun cancelLlmGeneration() {
        if (!isNativeLoaded) return
        runCatching { nativeCancelLlm() }
    }

    fun generateLlm(
        prompt: String,
        maxTokens: Int = 128,
        temperature: Float = 0.2f,
        stopSequences: Array<String> = arrayOf("<|im_end|>", "<|endoftext|>"),
        listener: LlmTokenListener? = null
    ): String? {
        if (!isNativeLoaded) return null
        return runCatching {
            nativeGenerateLlm(prompt, maxTokens, temperature, stopSequences, listener)
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    private external fun nativeRuntimeInfo(): String
    private external fun nativeLoadLlm(modelPath: String, nCtx: Int, nThreads: Int): Boolean
    private external fun nativeUnloadLlm()
    private external fun nativeIsLlmLoaded(): Boolean
    private external fun nativeCancelLlm()
    private external fun nativeGenerateLlm(
        prompt: String,
        maxTokens: Int,
        temperature: Float,
        stopSequences: Array<String>,
        listener: LlmTokenListener?
    ): String
}
