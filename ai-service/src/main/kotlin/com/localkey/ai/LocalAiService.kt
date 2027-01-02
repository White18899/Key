package com.localkey.ai

import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import com.localkey.nativebridge.NativeEngineBridge
import com.localkey.storage.cache.TtsCacheCleaner
import com.localkey.storage.models.LocalModelStore
import com.localkey.storage.tts.TtsPreferences
import java.io.File

/**
 * Isolated `:ai` process service hosting LLM, STT/VAD, and TTS lifecycles.
 */
class LocalAiService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var lifecycleManager: ModelLifecycleManager
    private lateinit var modelStore: LocalModelStore
    private lateinit var textAiEngine: TextAiEngine
    private lateinit var sttEngine: SttEngine
    private lateinit var ttsEngine: TtsEngine
    private lateinit var ttsPreferences: TtsPreferences
    private lateinit var ttsCacheCleaner: TtsCacheCleaner

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                ttsEngine.stop()
                ttsCacheCleaner.clearAll()
                lifecycleManager.unloadSlot(ManagedModelSlot.KOKORO_82M_EN)
                lifecycleManager.unloadSlot(ManagedModelSlot.PIPER_HI_IN)
            }
        }
    }

    private val idleCheckRunnable = object : Runnable {
        override fun run() {
            lifecycleManager.evictExpiredIdleSlots()
            scheduleNextIdleCheck()
        }
    }

    private val binder = object : ILocalAiService.Stub() {
        override fun setLlmProfile(profileId: String) {
            lifecycleManager.setLlmProfile(LlmProfile.fromId(profileId))
            scheduleNextIdleCheck()
        }

        override fun getActiveLlmProfile(): String = lifecycleManager.activeLlmProfile.id

        override fun setAutoAdaptiveEnabled(enabled: Boolean) {
            lifecycleManager.autoAdaptiveEnabled = enabled
        }

        override fun isAutoAdaptiveEnabled(): Boolean = lifecycleManager.autoAdaptiveEnabled

        override fun isLlmModelInstalled(profileId: String): Boolean =
            textAiEngine.isModelInstalled(LlmProfile.fromId(profileId))

        override fun getLoadedModelsSummary(): String {
            val loaded = lifecycleManager.loadedModels()
            return if (loaded.isEmpty()) "None" else loaded.joinToString(", ") { it.name }
        }

        override fun getStatusSummary(): String {
            val active = lifecycleManager.activeLlmProfile.displayName
            val installed = if (textAiEngine.isModelInstalled(lifecycleManager.activeLlmProfile)) {
                "GGUF installed"
            } else {
                "GGUF missing"
            }
            val nativeStatus = NativeEngineBridge.getRuntimeStatus()
            return "Profile: $active ($installed) | $nativeStatus"
        }

        override fun fixGrammar(text: String, callback: ITextAiCallback) {
            val profile = lifecycleManager.effectiveLlmProfile(isThermallyThrottled())
            val style = Qwen3PromptBuilder.styleForProfile(profile)
            val prompt = Qwen3PromptBuilder.buildGrammarPrompt(text, style)
            val maxTokens = (text.trim().length + 24).coerceIn(48, 112)
            textAiEngine.runTaskAsync(
                profile = profile,
                prompt = prompt,
                maxTokens = maxTokens,
                temperature = 0.05f,
                onToken = { piece -> runCatching { callback.onTokenChunk(piece) } },
                onComplete = { result ->
                    scheduleNextIdleCheck()
                    if (result.usedNativeModel && result.text.isNotEmpty()) {
                        runCatching { callback.onCompleted(result.text) }
                    } else {
                        runCatching { callback.onError(ERR_MODEL_UNAVAILABLE, result.statusNote) }
                    }
                },
                onError = { msg -> runCatching { callback.onError(ERR_EXECUTION, msg) } }
            )
        }

        override fun suggestReplies(
            incomingMessage: String,
            currentDraft: String,
            callback: ITextAiCallback
        ) {
            val profile = lifecycleManager.effectiveLlmProfile(isThermallyThrottled())
            val style = Qwen3PromptBuilder.styleForProfile(profile)
            val prompt = Qwen3PromptBuilder.buildReplyPrompt(incomingMessage, currentDraft, style = style)
            val temp = if (profile == LlmProfile.FAST_1_2B) 0.35f else 0.5f
            textAiEngine.runTaskAsync(
                profile = profile,
                prompt = prompt,
                maxTokens = 48,
                temperature = temp,
                onToken = { piece -> runCatching { callback.onTokenChunk(piece) } },
                onComplete = { result ->
                    scheduleNextIdleCheck()
                    if (result.usedNativeModel) {
                        val chips = Qwen3PromptBuilder.parseReplyChips(result.text)
                        runCatching { callback.onCompleted(chips.joinToString("\n")) }
                    } else {
                        runCatching { callback.onError(ERR_MODEL_UNAVAILABLE, result.statusNote) }
                    }
                },
                onError = { msg -> runCatching { callback.onError(ERR_EXECUTION, msg) } }
            )
        }

        override fun rewriteTone(text: String, tone: String, callback: ITextAiCallback) {
            val profile = lifecycleManager.effectiveLlmProfile(isThermallyThrottled())
            val style = Qwen3PromptBuilder.styleForProfile(profile)
            val parsedTone = Qwen3PromptBuilder.RewriteTone.fromLabel(tone)
            val prompt = Qwen3PromptBuilder.buildRewritePrompt(text, parsedTone, style)
            val maxTokens = (text.trim().length + 32).coerceIn(48, 112)
            val temp = if (profile == LlmProfile.FAST_1_2B) 0.2f else 0.3f
            textAiEngine.runTaskAsync(
                profile = profile,
                prompt = prompt,
                maxTokens = maxTokens,
                temperature = temp,
                onToken = { piece -> runCatching { callback.onTokenChunk(piece) } },
                onComplete = { result ->
                    scheduleNextIdleCheck()
                    if (result.usedNativeModel && result.text.isNotEmpty()) {
                        runCatching { callback.onCompleted(result.text) }
                    } else {
                        runCatching { callback.onError(ERR_MODEL_UNAVAILABLE, result.statusNote) }
                    }
                },
                onError = { msg -> runCatching { callback.onError(ERR_EXECUTION, msg) } }
            )
        }

        override fun simplifyText(text: String, callback: ITextAiCallback) {
            val profile = lifecycleManager.effectiveLlmProfile(isThermallyThrottled())
            val style = Qwen3PromptBuilder.styleForProfile(profile)
            val prompt = Qwen3PromptBuilder.buildSimplifyPrompt(text, style)
            val maxTokens = (text.trim().length + 48).coerceIn(64, 160)
            textAiEngine.runTaskAsync(
                profile = profile,
                prompt = prompt,
                maxTokens = maxTokens,
                temperature = if (profile == LlmProfile.FAST_1_2B) 0.15f else 0.2f,
                onToken = { piece -> runCatching { callback.onTokenChunk(piece) } },
                onComplete = { result ->
                    scheduleNextIdleCheck()
                    if (result.usedNativeModel && result.text.isNotEmpty()) {
                        runCatching { callback.onCompleted(result.text) }
                    } else {
                        runCatching { callback.onError(ERR_MODEL_UNAVAILABLE, result.statusNote) }
                    }
                },
                onError = { msg -> runCatching { callback.onError(ERR_EXECUTION, msg) } }
            )
        }

        override fun cancelTextGeneration() {
            textAiEngine.cancelActive()
        }

        override fun answerAssistantQuery(query: String, subMode: String, callback: ITextAiCallback) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) {
                runCatching { callback.onError(ERR_EXECUTION, "Enter a question, code prompt, or expression.") }
                return
            }
            val assistantMode = Qwen3PromptBuilder.AssistantMode.fromId(subMode)
            if (assistantMode == Qwen3PromptBuilder.AssistantMode.MATH) {
                val mathHit = MathEvaluator.evaluate(trimmed)
                if (mathHit != null) {
                    val answer = "${mathHit.normalizedExpression} = ${mathHit.formattedValue}"
                    runCatching { callback.onCompleted(answer) }
                    return
                }
            }
            val profile = lifecycleManager.effectiveLlmProfile(isThermallyThrottled())
            val style = Qwen3PromptBuilder.styleForProfile(profile)
            val prompt = Qwen3PromptBuilder.buildAssistantPrompt(trimmed, assistantMode, style)
            val maxTokens = when (assistantMode) {
                Qwen3PromptBuilder.AssistantMode.CODE -> 176
                Qwen3PromptBuilder.AssistantMode.MATH -> 160
                Qwen3PromptBuilder.AssistantMode.ASK -> 160
            }
            val temperature = when (assistantMode) {
                Qwen3PromptBuilder.AssistantMode.MATH -> 0.1f
                Qwen3PromptBuilder.AssistantMode.CODE -> 0.15f
                Qwen3PromptBuilder.AssistantMode.ASK -> 0.25f
            }
            textAiEngine.runTaskAsync(
                profile = profile,
                prompt = prompt,
                maxTokens = maxTokens,
                temperature = temperature,
                onToken = { piece -> runCatching { callback.onTokenChunk(piece) } },
                onComplete = { result ->
                    scheduleNextIdleCheck()
                    if (result.usedNativeModel && result.text.isNotEmpty()) {
                        runCatching { callback.onCompleted(result.text) }
                    } else {
                        runCatching { callback.onError(ERR_MODEL_UNAVAILABLE, result.statusNote) }
                    }
                },
                onError = { msg -> runCatching { callback.onError(ERR_EXECUTION, msg) } }
            )
        }

        override fun startListening(sttMode: String, callback: ISttCallback) {
            sttEngine.startListening(
                mode = SttMode.fromId(sttMode),
                listener = object : SttListener {
                    override fun onAudioLevel(rms: Float) {
                        runCatching { callback.onAudioLevel(rms) }
                    }
                    override fun onSpeechStateChanged(speaking: Boolean) {
                        runCatching { callback.onSpeechStateChanged(speaking) }
                    }
                    override fun onPartialText(text: String) {
                        runCatching { callback.onPartialText(text) }
                    }
                    override fun onFinalText(text: String) {
                        runCatching { callback.onFinalText(text) }
                    }
                    override fun onError(code: Int, message: String) {
                        runCatching { callback.onError(code, message) }
                    }
                },
                onFinished = { mainHandler.post { scheduleNextIdleCheck() } }
            )
        }

        override fun stopListening() {
            sttEngine.stopListening()
            scheduleNextIdleCheck()
        }

        override fun isSttPackInstalled(packId: String): Boolean =
            sttEngine.isPackInstalled(packId)

        override fun speakText(text: String, voiceId: String, callback: ITtsCallback) {
            speakTextAtSpeed(text, voiceId, ttsPreferences.getSpeechSpeed(), callback)
        }

        override fun speakTextAtSpeed(text: String, voiceId: String, speed: Float, callback: ITtsCallback) {
            val resolvedVoice = voiceId.ifBlank { ttsPreferences.getSelectedVoiceId() }
            ttsEngine.speak(
                rawText = text,
                voiceId = resolvedVoice,
                speed = speed,
                listener = object : TtsEventsListener {
                    override fun onProgress(phase: String, currentSegment: Int, totalSegments: Int, segmentText: String) {
                        runCatching { callback.onProgress(phase, currentSegment, totalSegments, segmentText) }
                    }
                    override fun onPlaybackStarted() {
                        runCatching { callback.onPlaybackStarted() }
                    }
                    override fun onPlaybackFinished() {
                        mainHandler.post { scheduleNextIdleCheck() }
                        runCatching { callback.onPlaybackFinished() }
                    }
                    override fun onError(code: Int, message: String) {
                        mainHandler.post { scheduleNextIdleCheck() }
                        runCatching { callback.onError(code, message) }
                    }
                }
            )
        }

        override fun stopSpeaking() {
            ttsEngine.stop()
            scheduleNextIdleCheck()
        }

        override fun isTtsPackInstalled(packId: String): Boolean =
            ttsEngine.isPackInstalled(packId)

        override fun unloadAllModels() {
            lifecycleManager.unloadAll()
            ttsCacheCleaner.enforceLimits()
            mainHandler.removeCallbacks(idleCheckRunnable)
        }
    }

    override fun onCreate() {
        super.onCreate()
        modelStore = LocalModelStore.forContext(this)
        lifecycleManager = ModelLifecycleManager { slot ->
            when (slot) {
                ManagedModelSlot.LFM2_5_1_2B, ManagedModelSlot.QWEN3_1_7B -> textAiEngine.unloadNative()
                ManagedModelSlot.ZIPFORMER_STREAMING, ManagedModelSlot.WHISPER_SMALL, ManagedModelSlot.PARAKEET_TDT, ManagedModelSlot.TINY_ASR ->
                    sttEngine.unloadNative()
                ManagedModelSlot.KOKORO_82M_EN, ManagedModelSlot.PIPER_HI_IN -> ttsEngine.unloadNative()
            }
        }
        ttsPreferences = TtsPreferences(this)
        ttsCacheCleaner = TtsCacheCleaner(File(cacheDir, "tts"))
        ttsCacheCleaner.enforceLimits()
        textAiEngine = TextAiEngine(modelStore, lifecycleManager)
        sttEngine = SttEngine(modelStore, lifecycleManager)
        ttsEngine = TtsEngine(this, modelStore, lifecycleManager, ttsCacheCleaner, ttsPreferences)

        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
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
        runCatching { unregisterReceiver(screenOffReceiver) }
        mainHandler.removeCallbacks(idleCheckRunnable)
        textAiEngine.shutdown()
        sttEngine.shutdown()
        ttsEngine.shutdown()
        lifecycleManager.unloadAll()
        ttsCacheCleaner.clearAll()
        super.onDestroy()
    }

    private fun scheduleNextIdleCheck() {
        mainHandler.removeCallbacks(idleCheckRunnable)
        val delayMs = lifecycleManager.nextIdleCheckDelayMs() ?: return
        mainHandler.postDelayed(idleCheckRunnable, delayMs)
    }

    private fun isThermallyThrottled(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isPowerSaveMode || pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
    }

    companion object {
        const val ERR_MODEL_UNAVAILABLE = 1001
        const val ERR_EXECUTION = 1002
    }
}
