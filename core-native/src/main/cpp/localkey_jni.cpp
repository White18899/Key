#include <jni.h>
#include <string>
#include <vector>
#include "llama_bridge.hpp"
#include "symspell_engine.hpp"

namespace {
localkey::LlamaBridge gLlamaBridge;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeRuntimeInfo(
    JNIEnv* env,
    jobject /* this */
) {
    localkey::NativeSpellEngine spell;
    (void)spell;
#ifdef LOCALKEY_HAS_LLAMA_CPP
    std::string info = "localkey_native (C++17 / arm64-v8a + llama.cpp linked)";
#else
    std::string info = "localkey_native (C++17 / arm64-v8a bridge ready; add third_party/llama.cpp to link)";
#endif
    return env->NewStringUTF(info.c_str());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeLoadLlm(
    JNIEnv* env,
    jobject /* this */,
    jstring modelPath,
    jint nCtx,
    jint nThreads
) {
    const char* rawPath = env->GetStringUTFChars(modelPath, nullptr);
    std::string path(rawPath ? rawPath : "");
    env->ReleaseStringUTFChars(modelPath, rawPath);
    return gLlamaBridge.loadModel(path, nCtx, nThreads) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeUnloadLlm(
    JNIEnv* /* env */,
    jobject /* this */
) {
    gLlamaBridge.unloadModel();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeIsLlmLoaded(
    JNIEnv* /* env */,
    jobject /* this */
) {
    return gLlamaBridge.isLoaded() ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeCancelLlm(
    JNIEnv* /* env */,
    jobject /* this */
) {
    gLlamaBridge.cancelGeneration();
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeGenerateLlm(
    JNIEnv* env,
    jobject /* this */,
    jstring prompt,
    jint maxTokens,
    jfloat temperature,
    jobjectArray stopSequences,
    jobject tokenListener
) {
    const char* rawPrompt = env->GetStringUTFChars(prompt, nullptr);
    std::string promptStr(rawPrompt ? rawPrompt : "");
    env->ReleaseStringUTFChars(prompt, rawPrompt);

    std::vector<std::string> stops;
    if (stopSequences) {
        jsize count = env->GetArrayLength(stopSequences);
        for (jsize i = 0; i < count; ++i) {
            auto jStop = static_cast<jstring>(env->GetObjectArrayElement(stopSequences, i));
            if (jStop) {
                const char* s = env->GetStringUTFChars(jStop, nullptr);
                if (s) stops.emplace_back(s);
                env->ReleaseStringUTFChars(jStop, s);
                env->DeleteLocalRef(jStop);
            }
        }
    }

    jmethodID onTokenMethod = nullptr;
    if (tokenListener) {
        jclass cls = env->GetObjectClass(tokenListener);
        onTokenMethod = env->GetMethodID(cls, "onToken", "(Ljava/lang/String;)V");
        env->DeleteLocalRef(cls);
    }

    std::string output = gLlamaBridge.generate(
        promptStr,
        maxTokens,
        temperature,
        stops,
        [&](const std::string& piece) {
            if (tokenListener && onTokenMethod) {
                jstring jPiece = env->NewStringUTF(piece.c_str());
                env->CallVoidMethod(tokenListener, onTokenMethod, jPiece);
                env->DeleteLocalRef(jPiece);
            }
        }
    );
    return env->NewStringUTF(output.c_str());
}
