package com.localkey.ai

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import com.localkey.nativebridge.NativeEngineBridge
import com.localkey.storage.models.LocalModelStore
import kotlin.system.measureNanoTime

data class BenchmarkReport(
    val deviceModel: String,
    val abis: String,
    val totalRamMb: Long,
    val availableRamMb: Long,
    val thermalStatusLabel: String,
    val nativeHeapMb: Long,
    val installedModelsMb: Long,
    val normalizerMicrosPerOp: Double,
    val llmBenchmarkNote: String,
    val ttsBenchmarkNote: String
) {
    fun toFormattedText(): String = buildString {
        appendLine("Device: $deviceModel ($abis)")
        appendLine("RAM: ${availableRamMb} MB free / ${totalRamMb} MB total | Native heap: ${nativeHeapMb} MB")
        appendLine("Thermal: $thermalStatusLabel | Models disk: ${installedModelsMb} MB")
        appendLine("TTS Normalizer: ${"%.1f".format(normalizerMicrosPerOp)} us/op")
        appendLine("LLM (LFM2.5 / Qwen): $llmBenchmarkNote")
        appendLine("TTS (Kokoro/Piper): $ttsBenchmarkNote")
    }.trim()
}

/**
 * Runs deterministic local microbenchmarks and optional native LLM/TTS timing
 * on the target device (reference: iQOO Neo 10R / Snapdragon 8s Gen 3).
 */
class BenchmarkRunner(
    private val context: Context,
    private val modelStore: LocalModelStore
) {
    fun runAll(): BenchmarkReport {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val totalRamMb = memInfo.totalMem / (1024L * 1024L)
        val availRamMb = memInfo.availMem / (1024L * 1024L)
        val nativeHeapMb = Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)
        val installedModelsMb = modelStore.totalInstalledBytes() / (1024L * 1024L)

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val thermalLabel = when (pm?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE) {
            PowerManager.THERMAL_STATUS_NONE -> "Normal"
            PowerManager.THERMAL_STATUS_LIGHT -> "Light"
            PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
            PowerManager.THERMAL_STATUS_SEVERE -> "Severe (Throttling)"
            PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
            else -> "Elevated"
        }

        val normSamples = listOf(
            "I'll check that right away.",
            "i ' ll handle 23.6 GB of RAM and VRAM on OLED over WiFi"
        )
        val iterations = 500
        val normNs = measureNanoTime {
            repeat(iterations) { i ->
                TtsTextNormalizer.normalizeTtsText(normSamples[i % normSamples.size])
            }
        }
        val normalizerUs = (normNs / 1000.0) / iterations.toDouble()

        val llmNote = benchmarkLlmIfAvailable()
        val ttsNote = benchmarkTtsIfAvailable()

        return BenchmarkReport(
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            abis = Build.SUPPORTED_ABIS.joinToString(", "),
            totalRamMb = totalRamMb,
            availableRamMb = availRamMb,
            thermalStatusLabel = thermalLabel,
            nativeHeapMb = nativeHeapMb,
            installedModelsMb = installedModelsMb,
            normalizerMicrosPerOp = normalizerUs,
            llmBenchmarkNote = llmNote,
            ttsBenchmarkNote = ttsNote
        )
    }

    private fun benchmarkLlmIfAvailable(): String {
        val profile = LlmProfile.entries.firstOrNull {
            modelStore.isPackInstalled(it.id, ".gguf")
        } ?: return "No .gguf model imported yet"

        if (!NativeEngineBridge.isNativeLoaded) {
            return "GGUF present (${profile.id}); native llama.cpp not linked yet"
        }

        val file = modelStore.primaryFileFor(profile.id, ".gguf") ?: return "Missing .gguf file"
        val loadMs = measureNanoTime {
            NativeEngineBridge.loadLlmModel(file.absolutePath, nCtx = 1024, nThreads = 4)
        } / 1_000_000L

        if (!NativeEngineBridge.isLlmLoaded()) {
            return "Failed to load ${profile.id}"
        }

        var tokenCount = 0
        var firstTokenMs = -1L
        val startNs = System.nanoTime()
        val style = Qwen3PromptBuilder.styleForProfile(profile)
        val prompt = Qwen3PromptBuilder.buildGrammarPrompt("I goes to school yesterday.", style)
        NativeEngineBridge.generateLlm(
            prompt = prompt,
            maxTokens = 32,
            temperature = 0.2f,
            listener = {
                if (firstTokenMs < 0) {
                    firstTokenMs = (System.nanoTime() - startNs) / 1_000_000L
                }
                tokenCount++
            }
        )
        val totalMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        val tokPerSec = tokenCount * 1000.0 / totalMs.toDouble()
        NativeEngineBridge.unloadLlmModel()
        return "${profile.id}: load=${loadMs}ms, TTFT=${firstTokenMs}ms, ${"%.1f".format(tokPerSec)} tok/s"
    }

    private fun benchmarkTtsIfAvailable(): String {
        if (!NativeEngineBridge.isNativeLoaded) {
            return "Native sherpa-onnx not linked yet"
        }
        val model = modelStore.findFileMatching(TtsVoiceCatalog.PACK_KOKORO_EN) { it.name.endsWith(".onnx", true) }
        val voices = modelStore.findFileMatching(TtsVoiceCatalog.PACK_KOKORO_EN) { it.name.equals("voices.bin", true) }
        val tokens = modelStore.findFileMatching(TtsVoiceCatalog.PACK_KOKORO_EN) { it.name.equals("tokens.txt", true) }
        if (model == null || voices == null || tokens == null) {
            return "Kokoro-82M pack not imported yet"
        }
        val espeakDir = java.io.File(modelStore.packDir(TtsVoiceCatalog.PACK_KOKORO_EN), "espeak-ng-data")
        val ok = NativeEngineBridge.initKokoroTts(
            model.absolutePath,
            voices.absolutePath,
            tokens.absolutePath,
            if (espeakDir.exists()) espeakDir.absolutePath else "",
            ""
        )
        if (!ok) return "Failed to initialize Kokoro-82M"

        val normalized = TtsTextNormalizer.normalizeTtsText("I'll check that 23.6 GB of RAM right away.")
        val startNs = System.nanoTime()
        val audio = NativeEngineBridge.synthesizeTts(normalized, 0, 1.0f)
        val synthMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        NativeEngineBridge.unloadTtsModels()

        if (audio == null) return "Kokoro synthesis returned empty audio"
        val audioDurationMs = (audio.samples.size * 1000.0) / audio.sampleRate.toDouble()
        val rtf = synthMs.toDouble() / audioDurationMs.coerceAtLeast(1.0)
        return "Kokoro-82M: synth=${synthMs}ms, audio=${audioDurationMs.toInt()}ms, RTF=${"%.2f".format(rtf)}"
    }
}
