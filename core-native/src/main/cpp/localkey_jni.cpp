#include <jni.h>
#include <string>
#include "symspell_engine.hpp"

extern "C" JNIEXPORT jstring JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeRuntimeInfo(
    JNIEnv* env,
    jobject /* this */
) {
    localkey::NativeSpellEngine spell;
    std::string info = "localkey_native (C++17 / arm64-v8a ready for SymSpell+KenLM, llama.cpp, sherpa-onnx)";
    (void)spell;
    return env->NewStringUTF(info.c_str());
}
