#include <jni.h>
#include <string>
#include <vector>
#include "llama_bridge.hpp"
#include "sherpa_stt_bridge.hpp"
#include "sherpa_tts_bridge.hpp"
#include "tinyasr_bridge.hpp"
#include "symspell_engine.hpp"

namespace {
localkey::LlamaBridge gLlamaBridge;
localkey::SherpaSttBridge gSttBridge;
localkey::SherpaTtsBridge gTtsBridge;
localkey::TinyAsrBridge gTinyAsrBridge;

std::string jstr(JNIEnv* env, jstring s) {
    if (!s) return "";
    const char* raw = env->GetStringUTFChars(s, nullptr);
    std::string out(raw ? raw : "");
    env->ReleaseStringUTFChars(s, raw);
    return out;
}
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeRuntimeInfo(
    JNIEnv* env,
    jobject /* this */
) {
    localkey::NativeSpellEngine spell;
    (void)spell;
#if defined(LOCALKEY_HAS_LLAMA_CPP) && defined(LOCALKEY_HAS_SHERPA_ONNX)
    std::string info = "localkey_native (C++17 / arm64-v8a + llama.cpp + sherpa-onnx linked)";
#elif defined(LOCALKEY_HAS_LLAMA_CPP)
    std::string info = "localkey_native (C++17 / arm64-v8a + llama.cpp linked; sherpa-onnx staged)";
#elif defined(LOCALKEY_HAS_SHERPA_ONNX)
    std::string info = "localkey_native (C++17 / arm64-v8a + sherpa-onnx linked; llama.cpp staged)";
#else
    std::string info = "localkey_native (C++17 / arm64-v8a bridge ready for llama.cpp + sherpa-onnx)";
#endif
#ifdef LOCALKEY_HAS_TINYASR
    info += " + tinyasr";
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
    return gLlamaBridge.loadModel(jstr(env, modelPath), nCtx, nThreads) ? JNI_TRUE : JNI_FALSE;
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
    std::string promptStr = jstr(env, prompt);

    std::vector<std::string> stops;
    if (stopSequences) {
        jsize count = env->GetArrayLength(stopSequences);
        for (jsize i = 0; i < count; ++i) {
            auto jStop = static_cast<jstring>(env->GetObjectArrayElement(stopSequences, i));
            if (jStop) {
                stops.emplace_back(jstr(env, jStop));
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

extern "C" JNIEXPORT jboolean JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeInitVad(
    JNIEnv* env,
    jobject /* this */,
    jstring vadModelPath
) {
    return gSttBridge.initVad(jstr(env, vadModelPath)) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeProcessVad(
    JNIEnv* env,
    jobject /* this */,
    jfloatArray samples
) {
    if (!samples) return JNI_FALSE;
    jsize len = env->GetArrayLength(samples);
    jfloat* ptr = env->GetFloatArrayElements(samples, nullptr);
    bool detected = gSttBridge.processVad(ptr, len);
    env->ReleaseFloatArrayElements(samples, ptr, JNI_ABORT);
    return detected ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeInitZipformer(
    JNIEnv* env,
    jobject /* this */,
    jstring encoderPath,
    jstring decoderPath,
    jstring joinerPath,
    jstring tokensPath
) {
    return gSttBridge.initZipformer(
        jstr(env, encoderPath),
        jstr(env, decoderPath),
        jstr(env, joinerPath),
        jstr(env, tokensPath)
    ) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeFeedZipformer(
    JNIEnv* env,
    jobject /* this */,
    jfloatArray samples
) {
    if (!samples) return env->NewStringUTF("");
    jsize len = env->GetArrayLength(samples);
    jfloat* ptr = env->GetFloatArrayElements(samples, nullptr);
    std::string text = gSttBridge.feedZipformer(ptr, len);
    env->ReleaseFloatArrayElements(samples, ptr, JNI_ABORT);
    return env->NewStringUTF(text.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeFinishZipformer(
    JNIEnv* env,
    jobject /* this */
) {
    std::string text = gSttBridge.finishZipformer();
    return env->NewStringUTF(text.c_str());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeWarmWhisper(
    JNIEnv* env,
    jobject /* this */,
    jstring encoderPath,
    jstring decoderPath,
    jstring tokensPath,
    jstring language
) {
    return gSttBridge.warmWhisper(
        jstr(env, encoderPath),
        jstr(env, decoderPath),
        jstr(env, tokensPath),
        jstr(env, language)
    ) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeWarmOfflineTransducer(
    JNIEnv* env,
    jobject /* this */,
    jstring encoderPath,
    jstring decoderPath,
    jstring joinerPath,
    jstring tokensPath,
    jstring modelType
) {
    return gSttBridge.warmOfflineTransducer(
        jstr(env, encoderPath),
        jstr(env, decoderPath),
        jstr(env, joinerPath),
        jstr(env, tokensPath),
        jstr(env, modelType)
    ) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeTranscribeWhisper(
    JNIEnv* env,
    jobject /* this */,
    jstring encoderPath,
    jstring decoderPath,
    jstring tokensPath,
    jfloatArray samples,
    jstring language
) {
    if (!samples) return env->NewStringUTF("");
    jsize len = env->GetArrayLength(samples);
    jfloat* ptr = env->GetFloatArrayElements(samples, nullptr);
    std::string text = gSttBridge.transcribeWhisper(
        jstr(env, encoderPath),
        jstr(env, decoderPath),
        jstr(env, tokensPath),
        ptr,
        len,
        jstr(env, language)
    );
    env->ReleaseFloatArrayElements(samples, ptr, JNI_ABORT);
    return env->NewStringUTF(text.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeTranscribeOfflineTransducer(
    JNIEnv* env,
    jobject /* this */,
    jstring encoderPath,
    jstring decoderPath,
    jstring joinerPath,
    jstring tokensPath,
    jstring modelType,
    jfloatArray samples
) {
    if (!samples) return env->NewStringUTF("");
    jsize len = env->GetArrayLength(samples);
    jfloat* ptr = env->GetFloatArrayElements(samples, nullptr);
    std::string text = gSttBridge.transcribeOfflineTransducer(
        jstr(env, encoderPath),
        jstr(env, decoderPath),
        jstr(env, joinerPath),
        jstr(env, tokensPath),
        jstr(env, modelType),
        ptr,
        len
    );
    env->ReleaseFloatArrayElements(samples, ptr, JNI_ABORT);
    return env->NewStringUTF(text.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeUnloadStt(
    JNIEnv* /* env */,
    jobject /* this */
) {
    gSttBridge.unloadAll();
    gTinyAsrBridge.unload();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeStartTinyAsr(
    JNIEnv* env,
    jobject /* this */,
    jstring tzfPath,
    jstring vadPath,
    jstring lang
) {
    return gTinyAsrBridge.startSession(
        jstr(env, tzfPath),
        jstr(env, vadPath),
        jstr(env, lang)
    ) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativePushTinyAsr(
    JNIEnv* env,
    jobject /* this */,
    jfloatArray samples
) {
    if (!samples) return env->NewStringUTF("");
    jsize len = env->GetArrayLength(samples);
    jfloat* ptr = env->GetFloatArrayElements(samples, nullptr);
    std::string json = gTinyAsrBridge.pushAudio(ptr, len);
    env->ReleaseFloatArrayElements(samples, ptr, JNI_ABORT);
    return env->NewStringUTF(json.c_str());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeFinishTinyAsr(
    JNIEnv* env,
    jobject /* this */
) {
    std::string json = gTinyAsrBridge.finishSession();
    return env->NewStringUTF(json.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeUnloadTinyAsr(
    JNIEnv* /* env */,
    jobject /* this */
) {
    gTinyAsrBridge.unload();
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeInitKokoroTts(
    JNIEnv* env,
    jobject /* this */,
    jstring modelPath,
    jstring voicesPath,
    jstring tokensPath,
    jstring dataDir,
    jstring lexiconPaths
) {
    return gTtsBridge.initKokoro(
        jstr(env, modelPath),
        jstr(env, voicesPath),
        jstr(env, tokensPath),
        jstr(env, dataDir),
        jstr(env, lexiconPaths)
    ) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeInitPiperTts(
    JNIEnv* env,
    jobject /* this */,
    jstring modelPath,
    jstring tokensPath,
    jstring dataDir,
    jstring lexiconPath
) {
    return gTtsBridge.initPiperVits(
        jstr(env, modelPath),
        jstr(env, tokensPath),
        jstr(env, dataDir),
        jstr(env, lexiconPath)
    ) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeSynthesizeTts(
    JNIEnv* env,
    jobject /* this */,
    jstring text,
    jint speakerId,
    jfloat speed,
    jintArray outSampleRate
) {
    localkey::SynthesizedAudio audio = gTtsBridge.generate(jstr(env, text), speakerId, speed);
    if (outSampleRate && env->GetArrayLength(outSampleRate) > 0) {
        jint rate = audio.sampleRate;
        env->SetIntArrayRegion(outSampleRate, 0, 1, &rate);
    }
    jfloatArray result = env->NewFloatArray(static_cast<jsize>(audio.samples.size()));
    if (result && !audio.samples.empty()) {
        env->SetFloatArrayRegion(result, 0, static_cast<jsize>(audio.samples.size()), audio.samples.data());
    }
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeUnloadTts(
    JNIEnv* /* env */,
    jobject /* this */
) {
    gTtsBridge.unload();
}
