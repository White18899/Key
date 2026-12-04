# Keep JNI bridge & token callback
-keep class com.localkey.nativebridge.NativeEngineBridge { *; }
-keep interface com.localkey.nativebridge.LlmTokenListener { *; }

# Keep AIDL interfaces & stubs
-keep interface com.localkey.ai.ILocalAiService { *; }
-keep interface com.localkey.ai.ITextAiCallback { *; }
-keep interface com.localkey.ai.ISttCallback { *; }
-keep interface com.localkey.ai.ITtsCallback { *; }
-keep class com.localkey.ai.LocalAiService
-keep class com.localkey.ime.LocalKeyImeService
