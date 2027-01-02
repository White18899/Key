package com.localkey.ai

import android.util.Log
import com.localkey.nativebridge.NativeEngineBridge
import com.localkey.storage.models.LocalModelStore
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class SttMode(val id: String, val displayName: String) {
    TINY_ASR("tinyasr", "TinyASR Live"),
    TINY_ASR_HI("tinyasr_hi", "TinyASR Hindi"),
    PARAKEET_TDT("parakeet_tdt", "Parakeet TDT"),
    WHISPER_SMALL("whisper_small", "Whisper Small"),
    ZIPFORMER_STREAMING("zipformer", "Zipformer Live");

    val isStreaming: Boolean
        get() = this == ZIPFORMER_STREAMING || this == TINY_ASR || this == TINY_ASR_HI

    val isTinyAsr: Boolean
        get() = this == TINY_ASR || this == TINY_ASR_HI

    companion object {
        fun fromId(id: String): SttMode = entries.firstOrNull { it.id == id } ?: TINY_ASR
    }
}

interface SttListener {
    fun onAudioLevel(rms: Float)
    fun onSpeechStateChanged(speaking: Boolean)
    fun onPartialText(text: String)
    fun onFinalText(text: String)
    fun onError(code: Int, message: String)
}

/**
 * Coordinates 16 kHz mic capture, Silero VAD auto-stop, and Zipformer / Whisper recognition.
 * Enforces the single-heavy-model lock when running Whisper small on 8 GB devices.
 */
class SttEngine(
    private val modelStore: LocalModelStore,
    private val lifecycleManager: ModelLifecycleManager
) {
    private val executor = Executors.newSingleThreadExecutor()
    private val warmupExecutor = Executors.newSingleThreadExecutor()
    private val recorder = AudioRecorder16k()
    private val listening = AtomicBoolean(false)
    private val activeSessionId = AtomicLong(0L)
    private val stopRequestedSessionId = AtomicLong(0L)
    private val acquiringSlotForSession = AtomicLong(0L)
    private val vadTracker = VadSilenceTracker()

    var activeMode: SttMode = SttMode.ZIPFORMER_STREAMING

    fun isPackInstalled(packId: String): Boolean =
        if (packId.startsWith("tinyasr", ignoreCase = true)) {
            modelStore.isPackInstalled(packId, ".tzf")
        } else {
            modelStore.isPackInstalled(packId, ".onnx")
        }

    fun startListening(mode: SttMode, listener: SttListener, onFinished: () -> Unit = {}) {
        val sessionId = activeSessionId.incrementAndGet()
        if (listening.getAndSet(true)) {
            recorder.stop()
        }
        activeMode = mode

        executor.execute {
            if (activeSessionId.get() != sessionId || stopRequestedSessionId.get() == sessionId) {
                if (activeSessionId.get() == sessionId) {
                    listening.set(false)
                }
                onFinished()
                return@execute
            }
            val slot = when (mode) {
                SttMode.PARAKEET_TDT -> ManagedModelSlot.PARAKEET_TDT
                SttMode.WHISPER_SMALL -> ManagedModelSlot.WHISPER_SMALL
                SttMode.ZIPFORMER_STREAMING -> ManagedModelSlot.ZIPFORMER_STREAMING
                SttMode.TINY_ASR, SttMode.TINY_ASR_HI -> ManagedModelSlot.TINY_ASR
            }
            acquiringSlotForSession.set(sessionId)
            try {
                lifecycleManager.acquireSlot(slot)
            } finally {
                acquiringSlotForSession.compareAndSet(sessionId, 0L)
            }
            vadTracker.reset()

            val vadFile = modelStore.primaryFileFor(PACK_SILERO_VAD, ".onnx")
            val vadReady = vadFile != null && NativeEngineBridge.isNativeLoaded &&
                NativeEngineBridge.initVad(vadFile.absolutePath)

            val sttPackReady = initializeRecognizerForMode(mode)
            Log.i("LocalKeyStt", "startListening mode=$mode native=${NativeEngineBridge.isNativeLoaded} vadReady=$vadReady sttPackReady=$sttPackReady")
            if (!sttPackReady) {
                listening.set(false)
                val missingPack = when (mode) {
                    SttMode.TINY_ASR -> PACK_TINYASR_EN
                    SttMode.TINY_ASR_HI -> PACK_TINYASR_HI
                    SttMode.PARAKEET_TDT -> PACK_PARAKEET_TDT
                    SttMode.WHISPER_SMALL -> PACK_WHISPER_SMALL
                    SttMode.ZIPFORMER_STREAMING -> PACK_ZIPFORMER_EN
                }
                val note = if (!NativeEngineBridge.isNativeLoaded) {
                    "Mic active; compile sherpa-onnx native bridge (NDK+CMake) to transcribe"
                } else {
                    "Voice recognizer failed to load $missingPack (re-import pack in LocalKey app)"
                }
                if (activeSessionId.get() == sessionId) {
                    listener.onError(LocalAiService.ERR_MODEL_UNAVAILABLE, note)
                }
                onFinished()
                return@execute
            }

            vadTracker.reset()
            prewarmOfflineRecognizerAsync(mode, sessionId)
            val agc = SttAudioProcessor.StreamingAgc()
            val tinyAsrParser = if (mode.isTinyAsr) TinyAsrEventParser() else null
            val batchFrames = if (!mode.isStreaming) ArrayList<FloatArray>(400) else null
            val batchSpeechFlags = if (!mode.isStreaming) ArrayList<Boolean>(400) else null
            var lastSpeakingState = false
            var lastPartial = ""
            var frameCount = 0
            var speechFrameCount = 0
            var peakRms = 0f

            if (listening.get() && activeSessionId.get() == sessionId && stopRequestedSessionId.get() != sessionId) {
                recorder.captureLoop(
                    onFrame = { rawFrame ->
                        if (!listening.get() || activeSessionId.get() != sessionId || stopRequestedSessionId.get() == sessionId) {
                            return@captureLoop false
                        }

                        val cleanRaw = SttAudioProcessor.removeDcOffset(rawFrame)
                        val rawRms = VadSilenceTracker.computeRms(cleanRaw)
                        val frame = agc.process(cleanRaw)
                        val rms = VadSilenceTracker.computeRms(frame)
                        if (rms > peakRms) peakRms = rms
                        frameCount++
                        listener.onAudioLevel(rawRms)

                        val sileroResult = if (vadReady) NativeEngineBridge.processVad(frame) else null
                        val decision = vadTracker.update(frame, sileroResult)
                        val nowSpeaking = vadTracker.isCurrentlySpeaking
                        if (nowSpeaking) speechFrameCount++
                        if (nowSpeaking != lastSpeakingState) {
                            lastSpeakingState = nowSpeaking
                            listener.onSpeechStateChanged(nowSpeaking)
                        }

                        if (mode.isTinyAsr && tinyAsrParser != null) {
                            val json = NativeEngineBridge.pushTinyAsrAudio(frame)
                            if (json.isNotEmpty() && json != "[]") {
                                tinyAsrParser.applyEventsJson(json)
                                val partial = tinyAsrParser.currentText(includePartials = true).trim()
                                if (partial.isNotEmpty() && partial != lastPartial) {
                                    lastPartial = partial
                                    listener.onPartialText(partial)
                                }
                            }
                        } else if (mode.isStreaming) {
                            val partial = NativeEngineBridge.feedZipformer(frame).trim()
                            if (partial.isNotEmpty() && partial != lastPartial) {
                                lastPartial = partial
                                listener.onPartialText(partial)
                            }
                        } else if (batchFrames != null && batchSpeechFlags != null &&
                            (batchFrames.size * AudioRecorder16k.FRAME_SAMPLES) < MAX_OFFLINE_SAMPLES
                        ) {
                            batchFrames.add(frame)
                            batchSpeechFlags.add(nowSpeaking || sileroResult == true || rms >= 0.012f)
                        }

                        decision != VadDecision.STOP_SILENCE_AFTER_SPEECH &&
                            decision != VadDecision.STOP_INITIAL_TIMEOUT
                    },
                    onError = { msg ->
                        Log.e("LocalKeyStt", "captureLoop error: $msg")
                        if (activeSessionId.get() == sessionId) {
                            listening.set(false)
                            listener.onError(LocalAiService.ERR_EXECUTION, msg)
                        }
                    }
                )
            }

            if (activeSessionId.get() != sessionId) {
                onFinished()
                return@execute
            }
            listening.set(false)
            listener.onSpeechStateChanged(false)
            if (!mode.isStreaming && speechFrameCount > 0) {
                listener.onPartialText(TRANSCRIBING_SIGNAL)
            }
            Log.w(
                "LocalKeyStt",
                "capture ended mode=$mode frames=$frameCount speechFrames=$speechFrameCount peakRms=$peakRms"
            )

            val finalText = when (mode) {
                SttMode.TINY_ASR, SttMode.TINY_ASR_HI -> {
                    val finishJson = NativeEngineBridge.finishTinyAsrSession()
                    if (tinyAsrParser != null) {
                        if (finishJson.isNotEmpty()) {
                            tinyAsrParser.applyEventsJson(finishJson)
                        }
                        tinyAsrParser.currentText(includePartials = false)
                            .ifEmpty { tinyAsrParser.currentText(includePartials = true) }
                            .trim()
                    } else {
                        ""
                    }
                }
                SttMode.ZIPFORMER_STREAMING -> NativeEngineBridge.finishZipformer().trim()
                SttMode.PARAKEET_TDT, SttMode.WHISPER_SMALL -> transcribeBatch(mode, batchFrames, batchSpeechFlags)
            }

            lifecycleManager.touchSlot(slot)
            if (activeSessionId.get() == sessionId) {
                if (finalText.isNotEmpty()) {
                    listener.onFinalText(finalText)
                } else {
                    listener.onFinalText(lastPartial)
                }
            }
            onFinished()
        }
    }

    fun stopListening() {
        stopRequestedSessionId.set(activeSessionId.get())
        listening.set(false)
        recorder.stop()
    }

    fun unloadNative() {
        // When acquireSlot evicts the previous heavy STT model mid-switch, release native RAM without aborting the new session
        if (acquiringSlotForSession.get() != activeSessionId.get()) {
            stopListening()
        }
        NativeEngineBridge.unloadSttModels()
    }

    fun shutdown() {
        unloadNative()
        warmupExecutor.shutdownNow()
        executor.shutdownNow()
    }

    private fun prewarmOfflineRecognizerAsync(mode: SttMode, sessionId: Long) {
        if (mode.isStreaming || !NativeEngineBridge.isNativeLoaded) return
        warmupExecutor.execute {
            if (activeSessionId.get() != sessionId) return@execute
            when (mode) {
                SttMode.PARAKEET_TDT -> {
                    val files = findTransducerFiles(PACK_PARAKEET_TDT) ?: return@execute
                    NativeEngineBridge.warmOfflineTransducer(
                        files.encoder.absolutePath,
                        files.decoder.absolutePath,
                        files.joiner.absolutePath,
                        files.tokens.absolutePath,
                        "nemo_transducer"
                    )
                }
                SttMode.WHISPER_SMALL -> {
                    val files = findWhisperFiles() ?: return@execute
                    NativeEngineBridge.warmWhisper(
                        files.first.absolutePath,
                        files.second.absolutePath,
                        files.third.absolutePath,
                        "en"
                    )
                }
                SttMode.ZIPFORMER_STREAMING, SttMode.TINY_ASR, SttMode.TINY_ASR_HI -> Unit
            }
        }
    }

    private fun transcribeBatch(
        mode: SttMode,
        frames: List<FloatArray>?,
        speechFlags: List<Boolean>?
    ): String {
        val speechWindow = SttAudioProcessor.extractSpeechWindow(
            frames = frames.orEmpty(),
            speechFlags = speechFlags.orEmpty()
        )
        val normalizedAudio = SttAudioProcessor.normalizeGain(speechWindow)
        if (normalizedAudio.isEmpty()) {
            Log.w("LocalKeyStt", "$mode skipped: speechSamples=0")
            return ""
        }
        val raw = when (mode) {
            SttMode.PARAKEET_TDT -> {
                val files = findTransducerFiles(PACK_PARAKEET_TDT) ?: return ""
                NativeEngineBridge.transcribeOfflineTransducer(
                    files.encoder.absolutePath,
                    files.decoder.absolutePath,
                    files.joiner.absolutePath,
                    files.tokens.absolutePath,
                    "nemo_transducer",
                    normalizedAudio
                ).trim()
            }
            SttMode.WHISPER_SMALL -> {
                val files = findWhisperFiles() ?: return ""
                NativeEngineBridge.transcribeWhisper(
                    files.first.absolutePath,
                    files.second.absolutePath,
                    files.third.absolutePath,
                    normalizedAudio,
                    "en"
                ).trim()
            }
            SttMode.ZIPFORMER_STREAMING, SttMode.TINY_ASR, SttMode.TINY_ASR_HI -> ""
        }
        val cleaned = SttAudioProcessor.cleanTranscript(raw)
        Log.w("LocalKeyStt", "$mode samples=${normalizedAudio.size} raw='$raw' cleaned='$cleaned'")
        return cleaned
    }

    private fun initializeRecognizerForMode(mode: SttMode): Boolean {
        if (!NativeEngineBridge.isNativeLoaded) return false
        return when (mode) {
            SttMode.TINY_ASR -> initTinyAsrMode(PACK_TINYASR_EN, "en-US")
            SttMode.TINY_ASR_HI -> initTinyAsrMode(PACK_TINYASR_HI, "hi")
            SttMode.ZIPFORMER_STREAMING -> {
                val files = findTransducerFiles(PACK_ZIPFORMER_EN) ?: return false
                NativeEngineBridge.initZipformer(
                    files.encoder.absolutePath,
                    files.decoder.absolutePath,
                    files.joiner.absolutePath,
                    files.tokens.absolutePath
                )
            }
            SttMode.PARAKEET_TDT -> findTransducerFiles(PACK_PARAKEET_TDT) != null
            SttMode.WHISPER_SMALL -> findWhisperFiles() != null
        }
    }

    private fun initTinyAsrMode(packId: String, lang: String): Boolean {
        val tzfFile = modelStore.primaryFileFor(packId, ".tzf") ?: return false
        val vadFile = modelStore.primaryFileFor(PACK_SILERO_VAD, ".onnx") ?: return false
        return NativeEngineBridge.startTinyAsrSession(
            tzfPath = tzfFile.absolutePath,
            vadPath = vadFile.absolutePath,
            lang = lang
        )
    }

    private data class TransducerFiles(
        val encoder: java.io.File,
        val decoder: java.io.File,
        val joiner: java.io.File,
        val tokens: java.io.File
    )

    private fun findPackFile(packId: String, keyword: String, extension: String): java.io.File? =
        modelStore.findFileMatching(packId) {
            it.name.contains(keyword, true) && it.name.endsWith(".int8$extension", true)
        } ?: modelStore.findFileMatching(packId) {
            it.name.contains(keyword, true) && it.name.endsWith(extension, true)
        }

    private fun findTransducerFiles(packId: String): TransducerFiles? {
        val enc = findPackFile(packId, "encoder", ".onnx")
        val dec = findPackFile(packId, "decoder", ".onnx")
        val joiner = findPackFile(packId, "joiner", ".onnx")
        val tok = findPackFile(packId, "tokens", ".txt")
        return if (enc != null && dec != null && joiner != null && tok != null) {
            TransducerFiles(enc, dec, joiner, tok)
        } else {
            null
        }
    }

    private fun findWhisperFiles(): Triple<java.io.File, java.io.File, java.io.File>? {
        val enc = findPackFile(PACK_WHISPER_SMALL, "encoder", ".onnx")
        val dec = findPackFile(PACK_WHISPER_SMALL, "decoder", ".onnx")
        val tok = findPackFile(PACK_WHISPER_SMALL, "tokens", ".txt")
        return if (enc != null && dec != null && tok != null) Triple(enc, dec, tok) else null
    }

    companion object {
        const val TRANSCRIBING_SIGNAL = "__LOCALKEY_TRANSCRIBING__"
        const val PACK_SILERO_VAD = "silero-vad"
        const val PACK_TINYASR_EN = "tinyasr-en"
        const val PACK_TINYASR_HI = "tinyasr-hi"
        const val PACK_ZIPFORMER_EN = "zipformer-en"
        const val PACK_PARAKEET_TDT = "parakeet-tdt"
        const val PACK_WHISPER_SMALL = "whisper-small"
        private const val MAX_OFFLINE_SAMPLES = 16_000 * 60 // 60s max utterance
    }
}
