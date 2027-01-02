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
            "C++ bridge staged (install Android NDK + CMake + llama.cpp/sherpa-onnx to compile)"
        }
    }

    // --- LLM (llama.cpp) ---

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

    // --- STT & VAD (sherpa-onnx) ---

    fun initVad(vadModelPath: String): Boolean {
        if (!isNativeLoaded) return false
        return runCatching { nativeInitVad(vadModelPath) }.getOrDefault(false)
    }

    fun processVad(samples: FloatArray): Boolean {
        if (!isNativeLoaded) return false
        return runCatching { nativeProcessVad(samples) }.getOrDefault(false)
    }

    fun initZipformer(
        encoderPath: String,
        decoderPath: String,
        joinerPath: String,
        tokensPath: String
    ): Boolean {
        if (!isNativeLoaded) return false
        return runCatching {
            nativeInitZipformer(encoderPath, decoderPath, joinerPath, tokensPath)
        }.getOrDefault(false)
    }

    fun feedZipformer(samples: FloatArray): String {
        if (!isNativeLoaded) return ""
        return runCatching { nativeFeedZipformer(samples) }.getOrDefault("")
    }

    fun finishZipformer(): String {
        if (!isNativeLoaded) return ""
        return runCatching { nativeFinishZipformer() }.getOrDefault("")
    }

    fun warmWhisper(
        encoderPath: String,
        decoderPath: String,
        tokensPath: String,
        language: String = "en"
    ): Boolean {
        if (!isNativeLoaded) return false
        return runCatching {
            nativeWarmWhisper(encoderPath, decoderPath, tokensPath, language)
        }.getOrDefault(false)
    }

    fun warmOfflineTransducer(
        encoderPath: String,
        decoderPath: String,
        joinerPath: String,
        tokensPath: String,
        modelType: String = "nemo_transducer"
    ): Boolean {
        if (!isNativeLoaded) return false
        return runCatching {
            nativeWarmOfflineTransducer(encoderPath, decoderPath, joinerPath, tokensPath, modelType)
        }.getOrDefault(false)
    }

    fun transcribeWhisper(
        encoderPath: String,
        decoderPath: String,
        tokensPath: String,
        samples: FloatArray,
        language: String = "en"
    ): String {
        if (!isNativeLoaded) return ""
        return runCatching {
            nativeTranscribeWhisper(encoderPath, decoderPath, tokensPath, samples, language)
        }.getOrDefault("")
    }

    fun transcribeOfflineTransducer(
        encoderPath: String,
        decoderPath: String,
        joinerPath: String,
        tokensPath: String,
        modelType: String = "nemo_transducer",
        samples: FloatArray
    ): String {
        if (!isNativeLoaded) return ""
        return runCatching {
            nativeTranscribeOfflineTransducer(encoderPath, decoderPath, joinerPath, tokensPath, modelType, samples)
        }.getOrDefault("")
    }

    fun unloadSttModels() {
        if (!isNativeLoaded) return
        runCatching { nativeUnloadStt() }
    }

    // --- STT (Telegram TinyASR) ---

    fun startTinyAsrSession(tzfPath: String, vadPath: String, lang: String): Boolean {
        if (!isNativeLoaded) return false
        return runCatching { nativeStartTinyAsr(tzfPath, vadPath, lang) }.getOrDefault(false)
    }

    fun pushTinyAsrAudio(samples: FloatArray): String {
        if (!isNativeLoaded) return ""
        return runCatching { nativePushTinyAsr(samples) }.getOrDefault("")
    }

    fun finishTinyAsrSession(): String {
        if (!isNativeLoaded) return ""
        return runCatching { nativeFinishTinyAsr() }.getOrDefault("")
    }

    fun unloadTinyAsr() {
        if (!isNativeLoaded) return
        runCatching { nativeUnloadTinyAsr() }
    }

    // --- TTS (sherpa-onnx Kokoro + Piper VITS) ---

    data class TtsSynthesisResult(val samples: FloatArray, val sampleRate: Int)

    fun initKokoroTts(
        modelPath: String,
        voicesPath: String,
        tokensPath: String,
        dataDir: String,
        lexiconPaths: String
    ): Boolean {
        if (!isNativeLoaded) return false
        return runCatching {
            nativeInitKokoroTts(modelPath, voicesPath, tokensPath, dataDir, lexiconPaths)
        }.getOrDefault(false)
    }

    fun initPiperTts(
        modelPath: String,
        tokensPath: String,
        dataDir: String,
        lexiconPath: String = ""
    ): Boolean {
        if (!isNativeLoaded) return false
        return runCatching {
            nativeInitPiperTts(modelPath, tokensPath, dataDir, lexiconPath)
        }.getOrDefault(false)
    }

    fun synthesizeTts(text: String, speakerId: Int, speed: Float = 1.0f): TtsSynthesisResult? {
        if (!isNativeLoaded) return null
        val rateOut = IntArray(1) { 24000 }
        val samples = runCatching {
            nativeSynthesizeTts(text, speakerId, speed, rateOut)
        }.getOrNull() ?: return null
        if (samples.isEmpty()) return null
        return TtsSynthesisResult(samples, rateOut[0])
    }

    fun unloadTtsModels() {
        if (!isNativeLoaded) return
        runCatching { nativeUnloadTts() }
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

    private external fun nativeInitVad(vadModelPath: String): Boolean
    private external fun nativeProcessVad(samples: FloatArray): Boolean
    private external fun nativeInitZipformer(
        encoderPath: String,
        decoderPath: String,
        joinerPath: String,
        tokensPath: String
    ): Boolean
    private external fun nativeFeedZipformer(samples: FloatArray): String
    private external fun nativeFinishZipformer(): String
    private external fun nativeWarmWhisper(
        encoderPath: String,
        decoderPath: String,
        tokensPath: String,
        language: String
    ): Boolean
    private external fun nativeWarmOfflineTransducer(
        encoderPath: String,
        decoderPath: String,
        joinerPath: String,
        tokensPath: String,
        modelType: String
    ): Boolean
    private external fun nativeTranscribeWhisper(
        encoderPath: String,
        decoderPath: String,
        tokensPath: String,
        samples: FloatArray,
        language: String
    ): String
    private external fun nativeTranscribeOfflineTransducer(
        encoderPath: String,
        decoderPath: String,
        joinerPath: String,
        tokensPath: String,
        modelType: String,
        samples: FloatArray
    ): String
    private external fun nativeUnloadStt()
    private external fun nativeStartTinyAsr(tzfPath: String, vadPath: String, lang: String): Boolean
    private external fun nativePushTinyAsr(samples: FloatArray): String
    private external fun nativeFinishTinyAsr(): String
    private external fun nativeUnloadTinyAsr()

    private external fun nativeInitKokoroTts(
        modelPath: String,
        voicesPath: String,
        tokensPath: String,
        dataDir: String,
        lexiconPaths: String
    ): Boolean
    private external fun nativeInitPiperTts(
        modelPath: String,
        tokensPath: String,
        dataDir: String,
        lexiconPath: String
    ): Boolean
    private external fun nativeSynthesizeTts(
        text: String,
        speakerId: Int,
        speed: Float,
        outSampleRate: IntArray
    ): FloatArray
    private external fun nativeUnloadTts()
}
