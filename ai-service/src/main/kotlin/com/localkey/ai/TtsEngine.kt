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
import java.util.concurrent.atomic.AtomicBoolean

interface TtsEventsListener {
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
    private val streamer = AudioTrackStreamer(File(context.cacheDir, "tts"), cacheCleaner)
    private val osTtsReady = AtomicBoolean(false)
    private var osTts: TextToSpeech? = null
    private var initializedBackendKey: String? = null
    private val kokoroOovLexicon = KokoroOovLexicon()

    fun isPackInstalled(packId: String): Boolean =
        modelStore.isPackInstalled(packId, ".onnx")

    fun speak(rawText: String, voiceId: String, listener: TtsEventsListener) {
        val normalized = TtsTextNormalizer.normalizeTtsText(rawText)
        if (normalized.isEmpty()) {
            listener.onError(LocalAiService.ERR_EXECUTION, "No text to speak")
            return
        }

        val profile = TtsVoiceCatalog.resolve(voiceId)
        executor.execute {
            val slot = if (profile.backend == TtsBackend.PIPER_HI) {
                ManagedModelSlot.PIPER_HI_IN
            } else {
                ManagedModelSlot.KOKORO_82M_EN
            }
            lifecycleManager.acquireSlot(slot)

            when (profile.backend) {
                TtsBackend.KOKORO_EN -> speakViaKokoro(normalized, profile, listener)
                TtsBackend.PIPER_HI -> speakViaPiper(normalized, profile, listener)
                TtsBackend.VITS_JA_OR_OS_FALLBACK -> speakJapanese(normalized, profile, listener)
            }
            lifecycleManager.touchSlot(slot)
        }
    }

    fun stop() {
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
    }

    private fun speakViaKokoro(text: String, profile: TtsVoiceProfile, listener: TtsEventsListener) {
        if (!NativeEngineBridge.isNativeLoaded) {
            listener.onError(
                LocalAiService.ERR_MODEL_UNAVAILABLE,
                "TTS normalized (\"${text.take(40)}\"); compile sherpa-onnx native bridge for Kokoro"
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
        val addedNewOovWords = kokoroOovLexicon.ensureWords(text, baseLexiconFiles, customLexiconFile)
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

        synthesizeAndStream(text, resolveSpeakerId(profile), listener)
    }

    private fun speakViaPiper(text: String, profile: TtsVoiceProfile, listener: TtsEventsListener) {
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

        val result = NativeEngineBridge.synthesizeTts(text, profile.defaultSpeakerId, 1.0f)
        if (result == null) {
            speakViaOfflineAndroidTts(text, Locale.forLanguageTag(profile.languageTag), listener)
            return
        }
        listener.onPlaybackStarted()
        streamer.playFloatPcm(
            samples = result.samples,
            sampleRate = result.sampleRate,
            saveReplayCache = preferences.isReplayCacheEnabled()
        )
        listener.onPlaybackFinished()
    }

    private fun speakJapanese(text: String, profile: TtsVoiceProfile, listener: TtsEventsListener) {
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
                    synthesizeAndStream(text, 0, listener)
                    return
                }
            }
        }
        speakViaOfflineAndroidTts(text, Locale.JAPANESE, listener)
    }

    private fun synthesizeAndStream(text: String, speakerId: Int, listener: TtsEventsListener) {
        val result = NativeEngineBridge.synthesizeTts(text, speakerId, 1.0f)
        if (result == null) {
            listener.onError(LocalAiService.ERR_EXECUTION, "TTS synthesis returned empty audio")
            return
        }
        listener.onPlaybackStarted()
        streamer.playFloatPcm(
            samples = result.samples,
            sampleRate = result.sampleRate,
            saveReplayCache = preferences.isReplayCacheEnabled()
        )
        listener.onPlaybackFinished()
    }

    private fun speakViaOfflineAndroidTts(text: String, locale: Locale, listener: TtsEventsListener) {
        ensureOsTts { ready ->
            if (!ready) {
                listener.onError(LocalAiService.ERR_MODEL_UNAVAILABLE, "Offline OS TTS unavailable for ${locale.language}")
                return@ensureOsTts
            }
            val engine = osTts ?: return@ensureOsTts
            engine.language = locale
            val utteranceId = UUID.randomUUID().toString()
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {
                    if (id == utteranceId) listener.onPlaybackStarted()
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
