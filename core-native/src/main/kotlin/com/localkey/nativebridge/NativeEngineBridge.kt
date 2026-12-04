package com.localkey.nativebridge

/**
 * Safe JNI entry point for native engines (llama.cpp, sherpa-onnx, Oboe, SymSpell+KenLM).
 * Falls back gracefully when NDK/CMake is not yet compiled in Phase 0 environments.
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
            "Phase 0 stub (install Android NDK + CMake in SDK Manager to compile liblocalkey_native.so)"
        }
    }

    private external fun nativeRuntimeInfo(): String
}
