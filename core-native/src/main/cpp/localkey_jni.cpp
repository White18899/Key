#include <jni.h>
#include <string>

extern "C" JNIEXPORT jstring JNICALL
Java_com_localkey_nativebridge_NativeEngineBridge_nativeRuntimeInfo(
    JNIEnv* env,
    jobject /* this */
) {
    std::string info = "localkey_native (C++17 / arm64-v8a stub ready for llama.cpp + sherpa-onnx + symspell-kenlm)";
    return env->NewStringUTF(info.c_str());
}
