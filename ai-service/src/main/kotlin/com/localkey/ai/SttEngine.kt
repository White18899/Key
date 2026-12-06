package com.localkey.ai

import android.util.Log
import com.localkey.nativebridge.NativeEngineBridge
import com.localkey.storage.models.LocalModelStore
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class SttMode(val id: String, val displayName: String) {
    ZIPFORMER_STREAMING("zipformer", "Zipformer Live"),
    WHISPER_SMALL("whisper_small", "Whisper Small");

    companion object {
        fun fromId(id: String): SttMode = entries.firstOrNull { it.id == id } ?: ZIPFORMER_STREAMING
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
    private val recorder = AudioRecorder16k()
    private val listening = AtomicBoolean(false)
    private val activeSessionId = AtomicLong(0L)
    private val vadTracker = VadSilenceTracker()

    var activeMode: SttMode = SttMode.ZIPFORMER_STREAMING

    fun isPackInstalled(packId: String): Boolean =
        modelStore.isPackInstalled(packId, ".onnx")

    fun startListening(mode: SttMode, listener: SttListener, onFinished: () -> Unit = {}) {
        val sessionId = activeSessionId.incrementAndGet()
        if (listening.getAndSet(true)) {
            stopListening()
        }
        activeMode = mode

        executor.execute {
            if (activeSessionId.get() != sessionId) {
                onFinished()
                return@execute
            }
            val slot = if (mode == SttMode.WHISPER_SMALL) {
                ManagedModelSlot.WHISPER_SMALL
            } else {
                ManagedModelSlot.ZIPFORMER_STREAMING
            }
            lifecycleManager.acquireSlot(slot)
            vadTracker.reset()

            val vadFile = modelStore.primaryFileFor(PACK_SILERO_VAD, ".onnx")
            val vadReady = vadFile != null && NativeEngineBridge.isNativeLoaded &&
                NativeEngineBridge.initVad(vadFile.absolutePath)

            val sttPackReady = initializeRecognizerForMode(mode)
            Log.i("LocalKeyStt", "startListening mode=$mode native=${NativeEngineBridge.isNativeLoaded} vadReady=$vadReady sttPackReady=$sttPackReady")
            if (!sttPackReady) {
                listening.set(false)
                val missingPack = if (mode == SttMode.WHISPER_SMALL) PACK_WHISPER_SMALL else PACK_ZIPFORMER_EN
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
            val whisperFrames = if (mode == SttMode.WHISPER_SMALL) ArrayList<FloatArray>(400) else null
            val whisperSpeechFlags = if (mode == SttMode.WHISPER_SMALL) ArrayList<Boolean>(400) else null
            var lastSpeakingState = false
            var lastPartial = ""
            var frameCount = 0
            var speechFrameCount = 0
            var peakRms = 0f

            listening.set(true)
            recorder.captureLoop(
                onFrame = { rawFrame ->
                    if (!listening.get() || activeSessionId.get() != sessionId) return@captureLoop false

                    val frame = SttAudioProcessor.removeDcOffset(rawFrame)
                    val rms = VadSilenceTracker.computeRms(frame)
                    if (rms > peakRms) peakRms = rms
                    frameCount++
                    listener.onAudioLevel(rms)

                    val sileroResult = if (vadReady) NativeEngineBridge.processVad(frame) else null
                    val decision = vadTracker.update(frame, sileroResult)
                    val nowSpeaking = vadTracker.isCurrentlySpeaking
                    if (nowSpeaking) speechFrameCount++
                    if (nowSpeaking != lastSpeakingState) {
                        lastSpeakingState = nowSpeaking
                        listener.onSpeechStateChanged(nowSpeaking)
                    }

                    if (mode == SttMode.ZIPFORMER_STREAMING) {
                        val partial = NativeEngineBridge.feedZipformer(frame).trim()
                        if (partial.isNotEmpty() && partial != lastPartial) {
                            lastPartial = partial
                            listener.onPartialText(partial)
                        }
                    } else if (whisperFrames != null && whisperSpeechFlags != null &&
                        (whisperFrames.size * AudioRecorder16k.FRAME_SAMPLES) < MAX_WHISPER_SAMPLES
                    ) {
                        whisperFrames.add(frame)
                        whisperSpeechFlags.add(nowSpeaking || sileroResult == true || rms >= 0.01f)
                    }

                    decision != VadDecision.STOP_SILENCE_AFTER_SPEECH &&
                        decision != VadDecision.STOP_INITIAL_TIMEOUT
                },
                onError = { msg ->
                    Log.e("LocalKeyStt", "captureLoop error: $msg")
                    listening.set(false)
                    if (activeSessionId.get() == sessionId) {
                        listener.onError(LocalAiService.ERR_EXECUTION, msg)
                    }
                }
            )

            listening.set(false)
            if (activeSessionId.get() != sessionId) {
                onFinished()
                return@execute
            }
            listener.onSpeechStateChanged(false)
            Log.w(
                "LocalKeyStt",
                "capture ended mode=$mode frames=$frameCount speechFrames=$speechFrameCount peakRms=$peakRms"
            )

            val finalText = if (mode == SttMode.ZIPFORMER_STREAMING) {
                NativeEngineBridge.finishZipformer().trim()
            } else {
                val whisperFiles = findWhisperFiles()
                val speechWindow = SttAudioProcessor.extractSpeechWindow(
                    frames = whisperFrames.orEmpty(),
                    speechFlags = whisperSpeechFlags.orEmpty()
                )
                val normalizedAudio = SttAudioProcessor.normalizeGain(speechWindow)
                if (whisperFiles != null && normalizedAudio.isNotEmpty()) {
                    val raw = NativeEngineBridge.transcribeWhisper(
                        whisperFiles.first.absolutePath,
                        whisperFiles.second.absolutePath,
                        whisperFiles.third.absolutePath,
                        normalizedAudio,
                        "en"
                    ).trim()
                    val cleaned = SttAudioProcessor.cleanTranscript(raw)
                    Log.w(
                        "LocalKeyStt",
                        "whisper samples=${normalizedAudio.size} raw='$raw' cleaned='$cleaned'"
                    )
                    cleaned
                } else {
                    Log.w("LocalKeyStt", "whisper skipped: speechSamples=${normalizedAudio.size}")
                    ""
                }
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
        listening.set(false)
        recorder.stop()
    }

    fun unloadNative() {
        stopListening()
        NativeEngineBridge.unloadSttModels()
    }

    fun shutdown() {
        unloadNative()
        executor.shutdownNow()
    }

    private fun initializeRecognizerForMode(mode: SttMode): Boolean {
        if (!NativeEngineBridge.isNativeLoaded) return false
        return if (mode == SttMode.ZIPFORMER_STREAMING) {
            val enc = modelStore.findFileMatching(PACK_ZIPFORMER_EN) {
                it.name.contains("encoder", true) && it.name.endsWith(".onnx", true)
            }
            val dec = modelStore.findFileMatching(PACK_ZIPFORMER_EN) {
                it.name.contains("decoder", true) && it.name.endsWith(".onnx", true)
            }
            val joiner = modelStore.findFileMatching(PACK_ZIPFORMER_EN) {
                it.name.contains("joiner", true) && it.name.endsWith(".onnx", true)
            }
            val tok = modelStore.findFileMatching(PACK_ZIPFORMER_EN) {
                it.name.contains("tokens", true) && it.name.endsWith(".txt", true)
            }
            if (enc != null && dec != null && joiner != null && tok != null) {
                NativeEngineBridge.initZipformer(enc.absolutePath, dec.absolutePath, joiner.absolutePath, tok.absolutePath)
            } else {
                false
            }
        } else {
            findWhisperFiles() != null
        }
    }

    private fun findWhisperFiles(): Triple<java.io.File, java.io.File, java.io.File>? {
        val enc = modelStore.findFileMatching(PACK_WHISPER_SMALL) {
            it.name.contains("encoder", true) && it.name.endsWith(".int8.onnx", true)
        } ?: modelStore.findFileMatching(PACK_WHISPER_SMALL) {
            it.name.contains("encoder", true) && it.name.endsWith(".onnx", true)
        }
        val dec = modelStore.findFileMatching(PACK_WHISPER_SMALL) {
            it.name.contains("decoder", true) && it.name.endsWith(".int8.onnx", true)
        } ?: modelStore.findFileMatching(PACK_WHISPER_SMALL) {
            it.name.contains("decoder", true) && it.name.endsWith(".onnx", true)
        }
        val tok = modelStore.findFileMatching(PACK_WHISPER_SMALL) {
            it.name.contains("tokens", true) && it.name.endsWith(".txt", true)
        }
        return if (enc != null && dec != null && tok != null) Triple(enc, dec, tok) else null
    }

    companion object {
        const val PACK_SILERO_VAD = "silero-vad"
        const val PACK_ZIPFORMER_EN = "zipformer-en"
        const val PACK_WHISPER_SMALL = "whisper-small"
        private const val MAX_WHISPER_SAMPLES = 16_000 * 60 // 60s max utterance
    }
}
