package com.localkey.ai

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.localkey.nativebridge.NativeEngineBridge
import com.localkey.storage.cache.TtsCacheCleaner
import com.localkey.storage.models.LocalModelStore
import com.localkey.storage.tts.TtsPreferences
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

interface TtsEventsListener {
    fun onProgress(phase: String, currentSegment: Int, totalSegments: Int, segmentText: String) {}
    fun onPlaybackStarted()
    fun onPlaybackFinished()
    fun onError(code: Int, message: String)
}

/**
 * Unified Option A TTS Router:
 *  - English US/UK -> Kokoro-82M (sherpa-onnx)
 *  - Hindi         -> Piper VITS (sherpa-onnx)
 *  - Japanese      -> Imported VITS pack (sherpa-onnx) or OS offline TextToSpeech fallback
 */
class TtsEngine(
    private val context: Context,
    private val modelStore: LocalModelStore,
    private val lifecycleManager: ModelLifecycleManager,
    private val cacheCleaner: TtsCacheCleaner,
    private val preferences: TtsPreferences
) {
    private val executor = Executors.newSingleThreadExecutor()
    private val playbackExecutor = Executors.newSingleThreadExecutor()
    private val streamer = AudioTrackStreamer(File(context.cacheDir, "tts"), cacheCleaner)
    private val osTtsReady = AtomicBoolean(false)
    private var osTts: TextToSpeech? = null
    private var initializedBackendKey: String? = null
    private val kokoroOovLexicon = KokoroOovLexicon()
    private val activeSessionId = AtomicLong(0L)

    private sealed interface TtsQueueItem {
        data class Audio(
            val index: Int,
            val text: String,
            val samples: FloatArray,
            val sampleRate: Int
        ) : TtsQueueItem
        data object End : TtsQueueItem
    }

    fun isPackInstalled(packId: String): Boolean =
        modelStore.isPackInstalled(packId, ".onnx")

    fun speak(
        rawText: String,
        voiceId: String,
        listener: TtsEventsListener,
        speed: Float = 1.0f
    ) {
        val normalized = TtsTextNormalizer.normalizeTtsText(rawText)
        if (normalized.isEmpty()) {
            listener.onError(LocalAiService.ERR_EXECUTION, "No text to speak")
            return
        }

        val clampedSpeed = speed.coerceIn(0.75f, 1.5f)
        val sessionId = activeSessionId.incrementAndGet()
        streamer.stop()
        runCatching { osTts?.stop() }

        val segments = TtsTextSegmenter.splitIntoSegments(normalized)
        listener.onProgress("preparing", 0, segments.size.coerceAtLeast(1), segments.firstOrNull().orEmpty())

        val profile = TtsVoiceCatalog.resolve(voiceId)
        executor.execute {
            if (activeSessionId.get() != sessionId) return@execute
            val slot = if (profile.backend == TtsBackend.PIPER_HI) {
                ManagedModelSlot.PIPER_HI_IN
            } else {
                ManagedModelSlot.KOKORO_82M_EN
            }
            lifecycleManager.acquireSlot(slot)

            when (profile.backend) {
                TtsBackend.KOKORO_EN -> speakViaKokoro(normalized, segments, profile, clampedSpeed, sessionId, listener)
                TtsBackend.PIPER_HI -> speakViaPiper(normalized, segments, profile, clampedSpeed, sessionId, listener)
                TtsBackend.VITS_JA_OR_OS_FALLBACK -> speakJapanese(segments, profile, clampedSpeed, sessionId, listener)
            }
            lifecycleManager.touchSlot(slot)
        }
    }

    fun stop() {
        activeSessionId.incrementAndGet()
        streamer.stop()
        runCatching { osTts?.stop() }
        cacheCleaner.enforceLimits()
    }

    fun unloadNative() {
        stop()
        initializedBackendKey = null
        NativeEngineBridge.unloadTtsModels()
    }

    fun shutdown() {
        unloadNative()
        runCatching { osTts?.shutdown() }
        osTts = null
        executor.shutdownNow()
        playbackExecutor.shutdownNow()
    }

    private fun speakViaKokoro(
        fullText: String,
        segments: List<String>,
        profile: TtsVoiceProfile,
        speed: Float,
        sessionId: Long,
        listener: TtsEventsListener
    ) {
        if (!NativeEngineBridge.isNativeLoaded) {
            listener.onError(
                LocalAiService.ERR_MODEL_UNAVAILABLE,
                "TTS normalized (\"${fullText.take(40)}\"); compile sherpa-onnx native bridge for Kokoro"
            )
            return
        }

        val model = modelStore.findFileMatching(TtsVoiceCatalog.PACK_KOKORO_EN) {
            it.name.endsWith(".onnx", true)
        }
        val voices = modelStore.findFileMatching(TtsVoiceCatalog.PACK_KOKORO_EN) {
            it.name.equals("voices.bin", true)
        }
        val tokens = modelStore.findFileMatching(TtsVoiceCatalog.PACK_KOKORO_EN) {
            it.name.equals("tokens.txt", true)
        }
        val espeakDir = File(modelStore.packDir(TtsVoiceCatalog.PACK_KOKORO_EN), "espeak-ng-data")
        val baseLexiconFiles = listOf(
            "lexicon-en-us.txt",
            "lexicon-us-en.txt",
            "lexicon-en-gb.txt",
            "lexicon-gb-en.txt",
            "lexicon.txt"
        )
            .mapNotNull { name -> modelStore.findFileMatching(TtsVoiceCatalog.PACK_KOKORO_EN) { it.name.equals(name, true) } }
            .distinctBy { it.absolutePath }

        if (model == null || voices == null || tokens == null) {
            listener.onError(LocalAiService.ERR_MODEL_UNAVAILABLE, "Kokoro-82M pack not imported")
            return
        }
        if (baseLexiconFiles.isEmpty()) {
            listener.onError(LocalAiService.ERR_MODEL_UNAVAILABLE, "Kokoro lexicon-en-us.txt missing in kokoro-en")
            return
        }

        val customLexiconFile = File(modelStore.packDir(TtsVoiceCatalog.PACK_KOKORO_EN), "lexicon-custom.txt")
        val addedNewOovWords = kokoroOovLexicon.ensureWords(fullText, baseLexiconFiles, customLexiconFile)
        val allLexiconFiles = if (customLexiconFile.exists() && customLexiconFile.length() > 0L) {
            baseLexiconFiles + customLexiconFile
        } else {
            baseLexiconFiles
        }
        val lexicons = allLexiconFiles.joinToString(",") { it.absolutePath }

        val key = "kokoro:${model.absolutePath}"
        if (initializedBackendKey != key || addedNewOovWords) {
            if (addedNewOovWords && initializedBackendKey == key) {
                NativeEngineBridge.unloadTtsModels()
            }
            val ok = NativeEngineBridge.initKokoroTts(
                modelPath = model.absolutePath,
                voicesPath = voices.absolutePath,
                tokensPath = tokens.absolutePath,
                dataDir = if (espeakDir.exists()) espeakDir.absolutePath else "",
                lexiconPaths = lexicons
            )
            if (!ok) {
                initializedBackendKey = null
                listener.onError(LocalAiService.ERR_EXECUTION, "Failed to initialize Kokoro-82M")
                return
            }
            initializedBackendKey = key
        }

        synthesizeAndStreamSegmented(
            segments = segments,
            speakerId = resolveSpeakerId(profile),
            speed = speed,
            sessionId = sessionId,
            fallbackLocale = null,
            listener = listener
        )
    }

    private fun speakViaPiper(
        fullText: String,
        segments: List<String>,
        profile: TtsVoiceProfile,
        speed: Float,
        sessionId: Long,
        listener: TtsEventsListener
    ) {
        if (!NativeEngineBridge.isNativeLoaded) {
            listener.onError(
                LocalAiService.ERR_MODEL_UNAVAILABLE,
                "Hindi TTS normalized; compile sherpa-onnx native bridge for Piper"
            )
            return
        }

        val model = modelStore.findFileMatching(TtsVoiceCatalog.PACK_PIPER_HI) {
            it.name.endsWith(".onnx", true)
        }
        val tokens = modelStore.findFileMatching(TtsVoiceCatalog.PACK_PIPER_HI) {
            it.name.equals("tokens.txt", true)
        }
        val espeakDir = File(modelStore.packDir(TtsVoiceCatalog.PACK_PIPER_HI), "espeak-ng-data")
        if (model == null || tokens == null) {
            listener.onError(LocalAiService.ERR_MODEL_UNAVAILABLE, "Hindi Piper pack not imported")
            return
        }

        val key = "piper:${model.absolutePath}"
        if (initializedBackendKey != key) {
            val ok = NativeEngineBridge.initPiperTts(
                modelPath = model.absolutePath,
                tokensPath = tokens.absolutePath,
                dataDir = if (espeakDir.exists()) espeakDir.absolutePath else ""
            )
            if (!ok) {
                listener.onError(LocalAiService.ERR_EXECUTION, "Failed to initialize Piper Hindi")
                return
            }
            initializedBackendKey = key
        }

        synthesizeAndStreamSegmented(
            segments = segments,
            speakerId = profile.defaultSpeakerId,
            speed = speed,
            sessionId = sessionId,
            fallbackLocale = Locale.forLanguageTag(profile.languageTag),
            listener = listener
        )
    }

    private fun speakJapanese(
        segments: List<String>,
        profile: TtsVoiceProfile,
        speed: Float,
        sessionId: Long,
        listener: TtsEventsListener
    ) {
        val fullText = segments.joinToString(" ")
        if (profile.id == "ja_vits" && NativeEngineBridge.isNativeLoaded && isPackInstalled(TtsVoiceCatalog.PACK_VITS_JA)) {
            val model = modelStore.findFileMatching(TtsVoiceCatalog.PACK_VITS_JA) { it.name.endsWith(".onnx", true) }
            val tokens = modelStore.findFileMatching(TtsVoiceCatalog.PACK_VITS_JA) { it.name.equals("tokens.txt", true) }
            val lexicon = modelStore.findFileMatching(TtsVoiceCatalog.PACK_VITS_JA) { it.name.contains("lexicon", true) }
            if (model != null && tokens != null) {
                val ok = NativeEngineBridge.initPiperTts(
                    modelPath = model.absolutePath,
                    tokensPath = tokens.absolutePath,
                    dataDir = "",
                    lexiconPath = lexicon?.absolutePath.orEmpty()
                )
                if (ok) {
                    initializedBackendKey = "vits-ja:${model.absolutePath}"
                    synthesizeAndStreamSegmented(
                        segments = segments,
                        speakerId = 0,
                        speed = speed,
                        sessionId = sessionId,
                        fallbackLocale = Locale.JAPANESE,
                        listener = listener
                    )
                    return
                }
            }
        }
        speakViaOfflineAndroidTts(fullText, Locale.JAPANESE, speed, listener)
    }

    private fun synthesizeAndStreamSegmented(
        segments: List<String>,
        speakerId: Int,
        speed: Float,
        sessionId: Long,
        fallbackLocale: Locale?,
        listener: TtsEventsListener
    ) {
        if (segments.isEmpty() || activeSessionId.get() != sessionId) return
        val total = segments.size
        val queue = LinkedBlockingQueue<TtsQueueItem>(3)

        playbackExecutor.execute {
            streamer.beginSession()
            var started = false
            try {
                while (activeSessionId.get() == sessionId) {
                    val item = queue.poll(80, TimeUnit.MILLISECONDS) ?: continue
                    if (item is TtsQueueItem.End) break
                    if (item is TtsQueueItem.Audio) {
                        if (!started) {
                            started = true
                            listener.onPlaybackStarted()
                        }
                        listener.onProgress("speaking", item.index, total, item.text)
                        val completed = streamer.writeChunk(
                            samples = item.samples,
                            sampleRate = item.sampleRate,
                            saveReplayCache = preferences.isReplayCacheEnabled(),
                            shouldContinue = { activeSessionId.get() == sessionId }
                        )
                        if (!completed) break
                    }
                }
            } finally {
                streamer.endSession()
                if (started && activeSessionId.get() == sessionId) {
                    listener.onPlaybackFinished()
                }
            }
        }

        listener.onProgress("generating", 1, total, segments.first())
        for ((idx0, segment) in segments.withIndex()) {
            if (activeSessionId.get() != sessionId) break
            val result = NativeEngineBridge.synthesizeTts(segment, speakerId, speed)
            if (result == null) {
                if (idx0 == 0 && fallbackLocale != null) {
                    offerWithCancel(queue, TtsQueueItem.End, sessionId)
                    speakViaOfflineAndroidTts(segments.joinToString(" "), fallbackLocale, speed, listener)
                    return
                }
                if (idx0 == 0) {
                    offerWithCancel(queue, TtsQueueItem.End, sessionId)
                    listener.onError(LocalAiService.ERR_EXECUTION, "TTS synthesis returned empty audio")
                    return
                }
                continue
            }
            offerWithCancel(
                queue,
                TtsQueueItem.Audio(
                    index = idx0 + 1,
                    text = segment,
                    samples = result.samples,
                    sampleRate = result.sampleRate
                ),
                sessionId
            )
        }
        offerWithCancel(queue, TtsQueueItem.End, sessionId)
    }

    private fun offerWithCancel(
        queue: LinkedBlockingQueue<TtsQueueItem>,
        item: TtsQueueItem,
        sessionId: Long
    ) {
        while (activeSessionId.get() == sessionId) {
            if (queue.offer(item, 80, TimeUnit.MILLISECONDS)) return
        }
    }

    private fun speakViaOfflineAndroidTts(
        text: String,
        locale: Locale,
        speed: Float = 1.0f,
        listener: TtsEventsListener
    ) {
        listener.onProgress("generating", 1, 1, text.take(64))
        ensureOsTts { ready ->
            if (!ready) {
                listener.onError(LocalAiService.ERR_MODEL_UNAVAILABLE, "Offline OS TTS unavailable for ${locale.language}")
                return@ensureOsTts
            }
            val engine = osTts ?: return@ensureOsTts
            engine.language = locale
            engine.setSpeechRate(speed)
            val utteranceId = UUID.randomUUID().toString()
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {
                    if (id == utteranceId) {
                        listener.onProgress("speaking", 1, 1, text.take(64))
                        listener.onPlaybackStarted()
                    }
                }
                override fun onDone(id: String?) {
                    if (id == utteranceId) listener.onPlaybackFinished()
                }
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == utteranceId) listener.onError(LocalAiService.ERR_EXECUTION, "OS TTS playback error")
                }
            })
            val params = Bundle().apply {
                // Ensure offline-only synthesis when supported
                putString(TextToSpeech.Engine.KEY_FEATURE_NETWORK_SYNTHESIS, "false")
            }
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        }
    }

    private fun ensureOsTts(onReady: (Boolean) -> Unit) {
        if (osTtsReady.get() && osTts != null) {
            onReady(true)
            return
        }
        osTts = TextToSpeech(context.applicationContext) { status ->
            val ok = status == TextToSpeech.SUCCESS
            osTtsReady.set(ok)
            onReady(ok)
        }
    }

    private fun resolveSpeakerId(profile: TtsVoiceProfile): Int {
        val mapFile = modelStore.findFileMatching(TtsVoiceCatalog.PACK_KOKORO_EN) {
            it.name.equals("voices.txt", true)
        } ?: return profile.defaultSpeakerId
        val idx = runCatching {
            mapFile.readLines().indexOfFirst { it.trim().equals(profile.id, ignoreCase = true) }
        }.getOrDefault(-1)
        return if (idx >= 0) idx else profile.defaultSpeakerId
    }
}
