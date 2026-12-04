package com.localkey.ai

import android.app.Service
import android.content.ComponentCallbacks2
import android.content.Intent
import android.os.IBinder
import com.localkey.nativebridge.NativeEngineBridge
import com.localkey.storage.cache.TtsCacheCleaner
import java.io.File

/**
 * Isolated `:ai` process service hosting LLM, STT/VAD, and TTS lifecycles.
 * Phase 0 provides the AIDL contract, single-heavy-model lifecycle guard, and TTS cache cleaner.
 */
class LocalAiService : Service() {

    private val lifecycleManager = ModelLifecycleManager()
    private lateinit var ttsCacheCleaner: TtsCacheCleaner

    private val binder = object : ILocalAiService.Stub() {
        override fun setLlmProfile(profileId: String) {
            lifecycleManager.setLlmProfile(LlmProfile.fromId(profileId))
        }

        override fun getActiveLlmProfile(): String = lifecycleManager.activeLlmProfile.id

        override fun getStatusSummary(): String {
            val active = lifecycleManager.activeLlmProfile.displayName
            val nativeStatus = NativeEngineBridge.getRuntimeStatus()
            return "Profile: $active | $nativeStatus"
        }

        override fun fixGrammar(text: String, callback: ITextAiCallback) {
            val slot = if (lifecycleManager.activeLlmProfile == LlmProfile.QUALITY_1_7B) {
                ManagedModelSlot.QWEN3_1_7B
            } else {
                ManagedModelSlot.QWEN3_0_6B
            }
            lifecycleManager.acquireSlot(slot)
            // Phase 3 connects this to llama.cpp JNI with Qwen 3 /no_think prompt.
            callback.onCompleted(text.trim())
        }

        override fun suggestReplies(
            incomingMessage: String,
            currentDraft: String,
            callback: ITextAiCallback
        ) {
            val slot = if (lifecycleManager.activeLlmProfile == LlmProfile.QUALITY_1_7B) {
                ManagedModelSlot.QWEN3_1_7B
            } else {
                ManagedModelSlot.QWEN3_0_6B
            }
            lifecycleManager.acquireSlot(slot)
            callback.onCompleted("Got it, thanks!\nSounds good.\nI'll check shortly.")
        }

        override fun rewriteTone(text: String, tone: String, callback: ITextAiCallback) {
            val slot = if (lifecycleManager.activeLlmProfile == LlmProfile.QUALITY_1_7B) {
                ManagedModelSlot.QWEN3_1_7B
            } else {
                ManagedModelSlot.QWEN3_0_6B
            }
            lifecycleManager.acquireSlot(slot)
            callback.onCompleted(text.trim())
        }

        override fun startListening(sttMode: String, callback: ISttCallback) {
            val slot = if (sttMode == "whisper_small") {
                ManagedModelSlot.WHISPER_SMALL
            } else {
                ManagedModelSlot.ZIPFORMER_STREAMING
            }
            lifecycleManager.acquireSlot(slot)
            callback.onSpeechStateChanged(true)
            callback.onPartialText("Voice engine ready ($sttMode) — Phase 4 connects Oboe + sherpa-onnx")
        }

        override fun stopListening() {
            // Phase 4 stops Oboe capture and flushes final transcript.
        }

        override fun speakText(text: String, voiceId: String, callback: ITtsCallback) {
            val slot = if (voiceId.startsWith("hi_")) {
                ManagedModelSlot.PIPER_HI_IN
            } else {
                ManagedModelSlot.KOKORO_82M_EN
            }
            lifecycleManager.acquireSlot(slot)
            callback.onPlaybackStarted()
            ttsCacheCleaner.enforceLimits()
            callback.onPlaybackFinished()
        }

        override fun stopSpeaking() {
            ttsCacheCleaner.enforceLimits()
        }

        override fun unloadAllModels() {
            lifecycleManager.unloadAll()
            ttsCacheCleaner.enforceLimits()
        }
    }

    override fun onCreate() {
        super.onCreate()
        ttsCacheCleaner = TtsCacheCleaner(File(cacheDir, "tts"))
        ttsCacheCleaner.enforceLimits()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        ) {
            lifecycleManager.unloadAll()
            ttsCacheCleaner.clearAll()
        }
    }

    override fun onDestroy() {
        lifecycleManager.unloadAll()
        ttsCacheCleaner.clearAll()
        super.onDestroy()
    }
}
