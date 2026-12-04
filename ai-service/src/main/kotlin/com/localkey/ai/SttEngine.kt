package com.localkey.ai

import android.util.Log
import com.localkey.nativebridge.NativeEngineBridge
import com.localkey.storage.models.LocalModelStore
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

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
    private val vadTracker = VadSilenceTracker()

    var activeMode: SttMode = SttMode.ZIPFORMER_STREAMING

    fun isPackInstalled(packId: String): Boolean =
        modelStore.isPackInstalled(packId, ".onnx")

    fun startListening(mode: SttMode, listener: SttListener, onFinished: () -> Unit = {}) {
        if (listening.getAndSet(true)) {
            stopListening()
        }
        activeMode = mode

        executor.execute {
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
                listener.onError(LocalAiService.ERR_MODEL_UNAVAILABLE, note)
                onFinished()
                return@execute
            }

            vadTracker.reset()
            val whisperSamples = if (mode == SttMode.WHISPER_SMALL) ArrayList<Float>(16_000 * 15) else null
            var lastSpeakingState = false
            var lastPartial = ""
            var frameCount = 0
            var peakRms = 0f

            listening.set(true)
            recorder.captureLoop(
                onFrame = { frame ->
                    if (!listening.get()) return@captureLoop false

                    val rms = VadSilenceTracker.computeRms(frame)
                    if (rms > peakRms) peakRms = rms
                    frameCount++
                    if (frameCount % 32 == 0) {
                        Log.d("LocalKeyStt", "frames=$frameCount peakRms=$peakRms partialLen=${lastPartial.length}")
                    }
                    listener.onAudioLevel(rms)

                    val sileroResult = if (vadReady) NativeEngineBridge.processVad(frame) else null
                    val decision = vadTracker.update(frame, sileroResult)
                    val nowSpeaking = vadTracker.isCurrentlySpeaking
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
                    } else if (whisperSamples != null && whisperSamples.size < MAX_WHISPER_SAMPLES) {
                        for (s in frame) {
                            if (whisperSamples.size >= MAX_WHISPER_SAMPLES) break
                            whisperSamples.add(s)
                        }
                    }

                    decision != VadDecision.STOP_SILENCE_AFTER_SPEECH &&
                        decision != VadDecision.STOP_INITIAL_TIMEOUT
                },
                onError = { msg ->
                    Log.e("LocalKeyStt", "captureLoop error: $msg")
                    listening.set(false)
                    listener.onError(LocalAiService.ERR_EXECUTION, msg)
                }
            )

            listening.set(false)
            listener.onSpeechStateChanged(false)
            Log.i("LocalKeyStt", "capture ended frames=$frameCount peakRms=$peakRms")

            val finalText = if (mode == SttMode.ZIPFORMER_STREAMING) {
                NativeEngineBridge.finishZipformer().trim()
            } else {
                val enc = modelStore.findFileMatching(PACK_WHISPER_SMALL) {
                    it.name.contains("encoder", true) && it.name.endsWith(".onnx", true)
                }
                val dec = modelStore.findFileMatching(PACK_WHISPER_SMALL) {
                    it.name.contains("decoder", true) && it.name.endsWith(".onnx", true)
                }
                val tok = modelStore.findFileMatching(PACK_WHISPER_SMALL) {
                    it.name.contains("tokens", true) && it.name.endsWith(".txt", true)
                }
                val audio = whisperSamples?.toFloatArray() ?: FloatArray(0)
                if (enc != null && dec != null && tok != null && audio.isNotEmpty()) {
                    NativeEngineBridge.transcribeWhisper(
                        enc.absolutePath,
                        dec.absolutePath,
                        tok.absolutePath,
                        audio,
                        "en"
                    ).trim()
                } else {
                    ""
                }
            }

            lifecycleManager.touchSlot(slot)
            if (finalText.isNotEmpty()) {
                listener.onFinalText(finalText)
            } else {
                listener.onFinalText(lastPartial)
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
            val enc = modelStore.findFileMatching(PACK_WHISPER_SMALL) {
                it.name.contains("encoder", true) && it.name.endsWith(".onnx", true)
            }
            val dec = modelStore.findFileMatching(PACK_WHISPER_SMALL) {
                it.name.contains("decoder", true) && it.name.endsWith(".onnx", true)
            }
            val tok = modelStore.findFileMatching(PACK_WHISPER_SMALL) {
                it.name.contains("tokens", true) && it.name.endsWith(".txt", true)
            }
            enc != null && dec != null && tok != null
        }
    }

    companion object {
        const val PACK_SILERO_VAD = "silero-vad"
        const val PACK_ZIPFORMER_EN = "zipformer-en"
        const val PACK_WHISPER_SMALL = "whisper-small"
        private const val MAX_WHISPER_SAMPLES = 16_000 * 60 // 60s max utterance
    }
}
