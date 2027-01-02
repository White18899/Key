package com.localkey.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.TypedValue
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.localkey.ai.BenchmarkRunner
import com.localkey.ai.LlmProfile
import com.localkey.ai.TtsVoiceCatalog
import com.localkey.nativebridge.NativeEngineBridge
import com.localkey.storage.cache.TtsCacheCleaner
import com.localkey.storage.crypto.AndroidKeystoreCipherProvider
import com.localkey.storage.history.HistoryEntryType
import com.localkey.storage.history.LocalHistoryRepository
import com.localkey.storage.ime.GlassBackdropMode
import com.localkey.storage.ime.ImePreferences
import com.localkey.storage.ime.KeyboardHeightPreset
import com.localkey.storage.ime.KeyboardTheme
import com.localkey.storage.ime.OneHandedMode
import com.localkey.storage.models.LocalModelStore
import com.localkey.storage.ngram.EncryptedNgramPersistence
import com.localkey.storage.ngram.NgramSnapshot
import com.localkey.storage.snippets.EncryptedSnippetStore
import com.localkey.storage.snippets.TextSnippet
import com.localkey.storage.tts.TtsPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

private object TeHardware {
    val Chassis = Color(0xFF090A0C)
    val Panel = Color(0xFF111216)
    val Elevated = Color(0xFF191B22)
    val Recessed = Color(0xFF060709)
    val Seam = Color(0xFF242730)
    val SeamBright = Color(0xFF333744)
    val GridDot = Color(0xFF191B21)

    // Teenage Engineering / Nothing signature accents
    val SignalOrange = Color(0xFFFF4D1C)
    val BoneWhite = Color(0xFFF3F3EE)
    val InkBlack = Color(0xFF0A0B0D)
    val PhosphorGreen = Color(0xFF2EE572)
    val CoolSilver = Color(0xFFA2A8B6)
    val TextPrimary = Color(0xFFF4F5F7)
    val TextMuted = Color(0xFF7D8392)
    val DangerBg = Color(0xFF231110)
    val DangerRed = Color(0xFFFF5242)
}

private enum class MainTab(val label: String) {
    HOME("HOME"),
    MODELS("MODELS"),
    DICTIONARY("WORDS"),
    SETTINGS("SYSTEM")
}

private data class PackSpec(
    val id: String,
    val label: String,
    val spec: String,
    val expectedExt: String,
    val isZip: Boolean
)

private data class PackStatus(
    val installed: Boolean,
    val sizeMb: Long
)

private data class ModelsUiSnapshot(
    val statuses: Map<String, PackStatus> = emptyMap(),
    val installedCount: Int = 0,
    val totalMb: Long = 0L,
    val llmMb: Long = 0L,
    val sttMb: Long = 0L,
    val ttsMb: Long = 0L,
    val nativeStatus: String = "PROBING RUNTIME...",
    val cacheBytes: Long = 0L
)

private data class HistoryTypeStatus(
    val type: HistoryEntryType,
    val enabled: Boolean,
    val count: Int
)

private data class HistoryUiSnapshot(
    val items: List<HistoryTypeStatus> = emptyList(),
    val ngramEnabled: Boolean = true
)

private val STT_PACK_SPECS = listOf(
    PackSpec("tinyasr-en", "TinyASR English", "TZF · STREAMING", ".tzf", false),
    PackSpec("tinyasr-hi", "TinyASR Hindi / Marathi", "TZF · INDIC", ".tzf", false),
    PackSpec("silero-vad", "Silero VAD", "ONNX · ENDPOINT", ".onnx", false),
    PackSpec("parakeet-tdt", "Parakeet TDT 0.6B", "ONNX · EN HIGH", ".onnx", true),
    PackSpec("whisper-small", "Whisper Small", "ONNX · MULTI", ".onnx", true)
)

private val TTS_PACK_SPECS = listOf(
    PackSpec("kokoro-en", "Kokoro-82M English", "ONNX · 24KHZ", ".onnx", true),
    PackSpec("piper-hi", "Piper Hindi", "ONNX · COMPACT", ".onnx", true),
    PackSpec("vits-ja", "Japanese VITS", "ONNX · TIMBRE", ".onnx", true)
)

private val TeDarkScheme = darkColorScheme(
    primary = TeHardware.SignalOrange,
    onPrimary = TeHardware.BoneWhite,
    primaryContainer = TeHardware.Elevated,
    onPrimaryContainer = TeHardware.TextPrimary,
    background = TeHardware.Chassis,
    onBackground = TeHardware.TextPrimary,
    surface = TeHardware.Panel,
    onSurface = TeHardware.TextPrimary,
    surfaceVariant = TeHardware.Elevated,
    onSurfaceVariant = TeHardware.CoolSilver,
    outline = TeHardware.Seam,
    error = TeHardware.DangerRed,
    onError = Color.White
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#090A0C")),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#090A0C"))
        )
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = TeDarkScheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = TeHardware.Chassis) {
                    TeStudioApp()
                }
            }
        }
    }
}

@Composable
private fun TeStudioApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val imePrefs = remember { ImePreferences(context) }
    val ttsPrefs = remember { TtsPreferences(context) }
    val ttsCleaner = remember { TtsCacheCleaner(File(context.cacheDir, "tts")) }
    val modelStore = remember { LocalModelStore.forContext(context) }
    val historyRepo = remember { LocalHistoryRepository.getInstance(context) }
    val cipherProvider = remember { AndroidKeystoreCipherProvider() }
    val snippetStore = remember { EncryptedSnippetStore(File(context.filesDir, "snippets.bin"), cipherProvider) }
    val ngramStore = remember { EncryptedNgramPersistence(File(context.filesDir, "ngram_stats.bin"), cipherProvider) }

    var activeTab by rememberSaveable { mutableStateOf(MainTab.HOME) }

    var selectedTheme by remember { mutableStateOf(imePrefs.getTheme()) }
    var selectedGlassMode by remember { mutableStateOf(imePrefs.getGlassBackdropMode()) }
    var glassOpacity by remember { mutableFloatStateOf(imePrefs.getGlassBackdropOpacity()) }
    var glassBlurEnabled by remember { mutableStateOf(imePrefs.isGlassBlurEnabled()) }
    var customPhotoExists by remember { mutableStateOf(File(context.filesDir, "liquid_glass_backdrop.jpg").exists()) }
    var glassPhotoStatus by remember { mutableStateOf("") }
    var numberRowEnabled by remember { mutableStateOf(imePrefs.isNumberRowEnabled()) }
    var heightPreset by remember { mutableStateOf(imePrefs.getHeightPreset()) }
    var oneHandedMode by remember { mutableStateOf(imePrefs.getOneHandedMode()) }
    var smartFormattingEnabled by remember { mutableStateOf(imePrefs.isSmartFormattingEnabled()) }

    var selectedProfile by remember { mutableStateOf(LlmProfile.FAST_1_2B) }
    var selectedVoice by remember { mutableStateOf(ttsPrefs.getSelectedVoiceId()) }
    var replayCacheEnabled by remember { mutableStateOf(ttsPrefs.isReplayCacheEnabled()) }

    var modelTick by remember { mutableIntStateOf(0) }
    var snippetTick by remember { mutableIntStateOf(0) }
    var dictTick by remember { mutableIntStateOf(0) }
    var historyTick by remember { mutableIntStateOf(0) }

    var modelsUi by remember { mutableStateOf(ModelsUiSnapshot()) }
    var savedSnippets by remember { mutableStateOf<List<TextSnippet>>(emptyList()) }
    var ngramSnapshot by remember { mutableStateOf(NgramSnapshot(emptyMap(), emptyMap())) }
    var touchOffsets by remember { mutableStateOf<Map<String, Pair<Float, Float>>>(emptyMap()) }
    var historyUi by remember { mutableStateOf(HistoryUiSnapshot()) }

    var importStatus by remember { mutableStateOf("") }
    var shaStatus by remember { mutableStateOf("") }
    var benchmarkReport by remember { mutableStateOf("") }
    var isBenchmarking by remember { mutableStateOf(false) }

    var pendingImportProfile by remember { mutableStateOf<LlmProfile?>(null) }
    var pendingSttPack by remember { mutableStateOf<PackSpec?>(null) }
    var pendingTtsPack by remember { mutableStateOf<PackSpec?>(null) }

    LaunchedEffect(modelTick) {
        modelsUi = withContext(Dispatchers.IO) {
            val map = LinkedHashMap<String, PackStatus>()
            var llmSum = 0L
            var sttSum = 0L
            var ttsSum = 0L

            LlmProfile.entries.forEach { profile ->
                val ok = modelStore.isPackInstalled(profile.id, ".gguf")
                val mb = modelStore.readManifest(profile.id)?.files?.firstOrNull()?.sizeBytes?.div(1024L * 1024L) ?: 0L
                map[profile.id] = PackStatus(ok, mb)
                if (ok) llmSum += mb
            }
            STT_PACK_SPECS.forEach { spec ->
                val ok = modelStore.isPackInstalled(spec.id, spec.expectedExt)
                val mb = modelStore.readManifest(spec.id)?.files?.sumOf { it.sizeBytes }?.div(1024L * 1024L) ?: 0L
                map[spec.id] = PackStatus(ok, mb)
                if (ok) sttSum += mb
            }
            TTS_PACK_SPECS.forEach { spec ->
                val ok = modelStore.isPackInstalled(spec.id, spec.expectedExt)
                val mb = modelStore.readManifest(spec.id)?.files?.sumOf { it.sizeBytes }?.div(1024L * 1024L) ?: 0L
                map[spec.id] = PackStatus(ok, mb)
                if (ok) ttsSum += mb
            }
            ModelsUiSnapshot(
                statuses = map,
                installedCount = modelStore.listInstalledPacks().size,
                totalMb = modelStore.totalInstalledBytes() / (1024L * 1024L),
                llmMb = llmSum,
                sttMb = sttSum,
                ttsMb = ttsSum,
                nativeStatus = NativeEngineBridge.getRuntimeStatus(),
                cacheBytes = ttsCleaner.currentSizeBytes()
            )
        }
    }

    LaunchedEffect(snippetTick) {
        savedSnippets = withContext(Dispatchers.IO) { snippetStore.list() }
    }

    LaunchedEffect(dictTick) {
        val loaded = withContext(Dispatchers.IO) {
            ngramStore.load() to imePrefs.getTouchCalibration()
        }
        ngramSnapshot = loaded.first
        touchOffsets = loaded.second
    }

    LaunchedEffect(historyTick) {
        historyUi = withContext(Dispatchers.IO) {
            HistoryUiSnapshot(
                items = HistoryEntryType.entries.map { t ->
                    HistoryTypeStatus(
                        type = t,
                        enabled = historyRepo.settings.isTypeEnabled(t),
                        count = historyRepo.count(t)
                    )
                },
                ngramEnabled = historyRepo.settings.isNgramLearningEnabled()
            )
        }
    }

    val glassPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        glassPhotoStatus = "SAVING..."
        scope.launch {
            val saved = withContext(Dispatchers.IO) { saveScaledGlassPhoto(context, uri) }
            if (saved) {
                customPhotoExists = true
                selectedGlassMode = GlassBackdropMode.CUSTOM_PHOTO
                imePrefs.setGlassBackdropMode(GlassBackdropMode.CUSTOM_PHOTO)
                imePrefs.bumpGlassBackdropRevision()
                glassPhotoStatus = "LOCKED"
            } else {
                glassPhotoStatus = "ERROR"
            }
        }
    }

    val ggufPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val target = pendingImportProfile ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        importStatus = "Importing ${target.displayName}..."
        scope.launch {
            importStatus = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = resolveFileName(context, uri) ?: "${target.id}.gguf"
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val manifest = modelStore.importSingleModelFile(
                            packId = target.id,
                            category = "llm",
                            displayName = target.displayName,
                            fileName = fileName,
                            inputStream = stream
                        )
                        val mb = manifest.files.first().sizeBytes / (1024 * 1024)
                        "Imported ${manifest.displayName} ($mb MB)"
                    } ?: "Failed to open file"
                }.getOrElse { "Import failed: ${it.message}" }
            }
            modelTick++
        }
    }

    val sttPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val spec = pendingSttPack ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        importStatus = "Importing ${spec.label}..."
        scope.launch {
            importStatus = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = resolveFileName(context, uri) ?: "${spec.id}${spec.expectedExt}"
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val manifest = if (spec.isZip || fileName.endsWith(".zip", ignoreCase = true)) {
                            modelStore.importZipPack(spec.id, "stt", spec.label, stream)
                        } else {
                            modelStore.importSingleModelFile(spec.id, "stt", spec.label, fileName, stream)
                        }
                        "Imported ${manifest.displayName}"
                    } ?: "Failed to open file"
                }.getOrElse { "Import failed: ${it.message}" }
            }
            modelTick++
        }
    }

    val ttsPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val spec = pendingTtsPack ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        importStatus = "Importing ${spec.label}..."
        scope.launch {
            importStatus = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val manifest = modelStore.importZipPack(spec.id, "tts", spec.label, stream)
                        "Imported ${manifest.displayName}"
                    } ?: "Failed to open archive"
                }.getOrElse { "Import failed: ${it.message}" }
            }
            modelTick++
        }
    }

    val tactileController = rememberTeTactileController()
    var themeSandboxVisible by rememberSaveable { mutableStateOf(false) }
    var themePopRequestTick by remember { mutableIntStateOf(0) }
    var previewEditText by remember { mutableStateOf<EditText?>(null) }
    var imeWasVisibleSincePop by remember { mutableStateOf(false) }

    val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(imeBottomPx, themeSandboxVisible) {
        if (imeBottomPx > 120) {
            imeWasVisibleSincePop = true
        } else if (imeBottomPx == 0 && imeWasVisibleSincePop && themeSandboxVisible) {
            themeSandboxVisible = false
            imeWasVisibleSincePop = false
        }
    }

    LaunchedEffect(themePopRequestTick, previewEditText) {
        if (themePopRequestTick > 0 && themeSandboxVisible) {
            val target = previewEditText ?: return@LaunchedEffect
            delay(50L)
            target.requestFocus()
            val imm = context.getSystemService(InputMethodManager::class.java)
            imm?.showSoftInput(target, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    // Matte Carbon Chassis + subtle Nothing dot-matrix background
    CompositionLocalProvider(LocalTeFeedback provides tactileController) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(TeHardware.Chassis)
            .drawBehind {
                val spacing = 22.dp.toPx()
                val r = 0.8.dp.toPx()
                var x = spacing * 0.5f
                while (x < size.width) {
                    var y = spacing * 0.5f
                    while (y < size.height) {
                        drawCircle(color = TeHardware.GridDot, radius = r, center = Offset(x, y))
                        y += spacing
                    }
                    x += spacing
                }
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TeHeaderBar(
                activeTab = activeTab,
                installedCount = modelsUi.installedCount,
                totalMb = modelsUi.totalMb
            )

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (activeTab) {
                    MainTab.HOME -> HomeTabContent(
                        modelsUi = modelsUi,
                        selectedTheme = selectedTheme,
                        selectedGlassMode = selectedGlassMode,
                        glassOpacity = glassOpacity,
                        glassBlurEnabled = glassBlurEnabled,
                        customPhotoExists = customPhotoExists,
                        glassPhotoStatus = glassPhotoStatus,
                        numberRowEnabled = numberRowEnabled,
                        heightPreset = heightPreset,
                        oneHandedMode = oneHandedMode,
                        smartFormattingEnabled = smartFormattingEnabled,
                        onEnableSettings = {
                            context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                        },
                        onSwitchKeyboard = {
                            val imm = context.getSystemService(InputMethodManager::class.java)
                            imm?.showInputMethodPicker()
                        },
                        onSelectTheme = { theme ->
                            selectedTheme = theme
                            imePrefs.setTheme(theme)
                            imeWasVisibleSincePop = false
                            themeSandboxVisible = true
                            themePopRequestTick++
                        },
                        onSelectGlassMode = { mode ->
                            selectedGlassMode = mode
                            imePrefs.setGlassBackdropMode(mode)
                        },
                        onChooseGlassPhoto = {
                            glassPhotoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onOpacityChange = { next ->
                            glassOpacity = next
                            imePrefs.setGlassBackdropOpacity(next)
                        },
                        onBlurToggle = { enabled ->
                            glassBlurEnabled = enabled
                            imePrefs.setGlassBlurEnabled(enabled)
                        },
                        onNumberRowToggle = { enabled ->
                            numberRowEnabled = enabled
                            imePrefs.setNumberRowEnabled(enabled)
                        },
                        onHeightPresetSelect = { preset ->
                            heightPreset = preset
                            imePrefs.setHeightPreset(preset)
                        },
                        onOneHandedSelect = { mode ->
                            oneHandedMode = mode
                            imePrefs.setOneHandedMode(mode)
                        },
                        onSmartFormattingToggle = { enabled ->
                            smartFormattingEnabled = enabled
                            imePrefs.setSmartFormattingEnabled(enabled)
                        }
                    )

                    MainTab.MODELS -> ModelsTabContent(
                        modelsUi = modelsUi,
                        selectedProfile = selectedProfile,
                        selectedVoice = selectedVoice,
                        replayCacheEnabled = replayCacheEnabled,
                        importStatus = importStatus,
                        onSelectProfile = { selectedProfile = it },
                        onImportLlm = { profile ->
                            pendingImportProfile = profile
                            ggufPickerLauncher.launch(arrayOf("*/*"))
                        },
                        onImportStt = { spec ->
                            pendingSttPack = spec
                            sttPickerLauncher.launch(arrayOf("*/*"))
                        },
                        onImportTts = { spec ->
                            pendingTtsPack = spec
                            ttsPickerLauncher.launch(arrayOf("*/*"))
                        },
                        onDeletePack = { packId ->
                            scope.launch {
                                withContext(Dispatchers.IO) { modelStore.deletePack(packId) }
                                modelTick++
                            }
                        },
                        onSelectVoice = { voiceId ->
                            selectedVoice = voiceId
                            ttsPrefs.setSelectedVoiceId(voiceId)
                        },
                        onReplayCacheToggle = { checked ->
                            replayCacheEnabled = checked
                            ttsPrefs.setReplayCacheEnabled(checked)
                            if (!checked) {
                                scope.launch {
                                    withContext(Dispatchers.IO) { ttsCleaner.clearAll() }
                                    modelTick++
                                }
                            }
                        }
                    )

                    MainTab.DICTIONARY -> DictionaryTabContent(
                        snippets = savedSnippets,
                        ngramSnapshot = ngramSnapshot,
                        touchOffsets = touchOffsets,
                        onSaveSnippet = { trig, exp, onDone ->
                            scope.launch {
                                val saved = withContext(Dispatchers.IO) { snippetStore.upsert(trig, exp) }
                                if (saved) {
                                    snippetTick++
                                    onDone()
                                }
                            }
                        },
                        onDeleteSnippet = { trigger ->
                            scope.launch {
                                withContext(Dispatchers.IO) { snippetStore.delete(trigger) }
                                snippetTick++
                            }
                        },
                        onAddWord = { word, onDone ->
                            scope.launch {
                                val added = withContext(Dispatchers.IO) {
                                    val clean = word.trim().lowercase().filter { it.isLetter() || it == '\'' }
                                    if (clean.length < 2) return@withContext false
                                    val snap = ngramStore.load()
                                    val updated = snap.unigrams.toMutableMap()
                                    updated[clean] = maxOf(updated[clean] ?: 0, 10)
                                    ngramStore.save(NgramSnapshot(updated, snap.bigrams))
                                    imePrefs.bumpNgramRevision()
                                    true
                                }
                                if (added) {
                                    dictTick++
                                    onDone()
                                }
                            }
                        },
                        onRemoveWord = { word ->
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    val snap = ngramStore.load()
                                    val updatedUni = snap.unigrams.toMutableMap().apply { remove(word) }
                                    val updatedBi = snap.bigrams.filterKeys { k ->
                                        !k.startsWith("$word\t") && !k.endsWith("\t$word")
                                    }
                                    ngramStore.save(NgramSnapshot(updatedUni, updatedBi))
                                    imePrefs.bumpNgramRevision()
                                }
                                dictTick++
                            }
                        },
                        onClearDictionary = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    ngramStore.delete()
                                    imePrefs.bumpNgramRevision()
                                }
                                dictTick++
                            }
                        },
                        onResetCalibration = {
                            imePrefs.saveTouchCalibration(emptyMap())
                            dictTick++
                        }
                    )

                    MainTab.SETTINGS -> SettingsTabContent(
                        historyUi = historyUi,
                        modelsUi = modelsUi,
                        shaStatus = shaStatus,
                        benchmarkReport = benchmarkReport,
                        isBenchmarking = isBenchmarking,
                        onToggleHistoryType = { type, enabled ->
                            scope.launch {
                                withContext(Dispatchers.IO) { historyRepo.settings.setTypeEnabled(type, enabled) }
                                historyTick++
                            }
                        },
                        onToggleNgramLearning = { enabled ->
                            scope.launch {
                                withContext(Dispatchers.IO) { historyRepo.settings.setNgramLearningEnabled(enabled) }
                                historyTick++
                            }
                        },
                        onPruneHistory = {
                            scope.launch {
                                withContext(Dispatchers.IO) { historyRepo.pruneExpired() }
                                historyTick++
                            }
                        },
                        onPanicWipe = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    historyRepo.panicWipeAll()
                                    File(context.filesDir, "ngram_stats.bin").delete()
                                    ttsCleaner.clearAll()
                                }
                                historyTick++
                                dictTick++
                                modelTick++
                            }
                        },
                        onClearTtsCache = {
                            scope.launch {
                                withContext(Dispatchers.IO) { ttsCleaner.clearAll() }
                                modelTick++
                            }
                        },
                        onVerifySha = {
                            scope.launch {
                                shaStatus = "CHECKING SHA-256 CHECKSUMS..."
                                shaStatus = withContext(Dispatchers.IO) {
                                    val packs = modelStore.listInstalledPacks()
                                    if (packs.isEmpty()) {
                                        "NO IMPORTED PACKS ON DISK."
                                    } else {
                                        packs.joinToString("\n") { pack ->
                                            val ok = modelStore.verifyPackSha256(pack.id)
                                            "${pack.id.uppercase()} // ${if (ok) "OK" else "FAIL"}"
                                        }
                                    }
                                }
                            }
                        },
                        onRunBenchmarks = {
                            if (!isBenchmarking) {
                                isBenchmarking = true
                                benchmarkReport = "EXECUTING BENCHMARKS..."
                                scope.launch {
                                    benchmarkReport = withContext(Dispatchers.IO) {
                                        BenchmarkRunner(context, modelStore).runAll().toFormattedText()
                                    }
                                    isBenchmarking = false
                                }
                            }
                        }
                    )
                }
            }

            TeInstrumentDock(
                activeTab = activeTab,
                onSelectTab = { activeTab = it }
            )
        }

        // Sleek pinned live input strip floating flush directly above the popped keyboard
        AnimatedVisibility(
            visible = themeSandboxVisible,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            TeThemePreviewInputBar(
                activeThemeLabel = themeCodeName(selectedTheme),
                onBindEditText = { previewEditText = it },
                onDismiss = {
                    tactileController.tap(previewEditText ?: return@TeThemePreviewInputBar)
                    previewEditText?.let { et ->
                        context.getSystemService(InputMethodManager::class.java)
                            ?.hideSoftInputFromWindow(et.windowToken, 0)
                        et.clearFocus()
                    }
                    previewEditText = null
                    themeSandboxVisible = false
                    imeWasVisibleSincePop = false
                }
            )
        }
        }
    }
}

@Composable
private fun TeThemePreviewInputBar(
    activeThemeLabel: String,
    onBindEditText: (EditText?) -> Unit,
    onDismiss: () -> Unit
) {
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { onBindEditText(null) }
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = TeHardware.Panel,
        border = BorderStroke(1.dp, TeHardware.SignalOrange),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = TeHardware.SignalOrange
            ) {
                Text(
                    text = activeThemeLabel,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = TeHardware.InkBlack,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }

            AndroidView(
                modifier = Modifier.weight(1f),
                factory = { ctx ->
                    EditText(ctx).apply {
                        background = null
                        setTextColor(android.graphics.Color.parseColor("#F4F5F7"))
                        setHintTextColor(android.graphics.Color.parseColor("#7D8392"))
                        hint = "Type here to test theme..."
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        isSingleLine = true
                        imeOptions = EditorInfo.IME_ACTION_DONE
                        setPadding(0, 4, 0, 4)
                        setOnEditorActionListener { v, actionId, _ ->
                            if (actionId == EditorInfo.IME_ACTION_DONE) {
                                v.context.getSystemService(InputMethodManager::class.java)
                                    ?.hideSoftInputFromWindow(v.windowToken, 0)
                                v.clearFocus()
                                onDismiss()
                                true
                            } else {
                                false
                            }
                        }
                        post { onBindEditText(this) }
                    }
                }
            )

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onDismiss),
                shape = RoundedCornerShape(6.dp),
                color = TeHardware.Elevated,
                border = BorderStroke(1.dp, TeHardware.SeamBright)
            ) {
                Text(
                    text = "HIDE",
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = TeHardware.CoolSilver,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

// ============================================================================
// HEADER & MACHINED KEYCAP LOGO
// ============================================================================

@Composable
private fun TeHeaderBar(
    activeTab: MainTab,
    installedCount: Int,
    totalMb: Long
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(TeHardware.Chassis.copy(alpha = 0.95f))
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeKeycapLogo(size = 38.dp)
                Spacer(Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "LOCALKEY",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            color = TeHardware.TextPrimary
                        )
                        Text(
                            text = "LK-02",
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = TeHardware.SignalOrange
                        )
                    }
                    Text(
                        text = "${activeTab.label} // ${if (installedCount > 0) "$installedCount PACKS · ${totalMb}MB" else "NO PACKS IMPORTED"}",
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = TeHardware.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = TeHardware.Panel,
                border = BorderStroke(1.dp, TeHardware.SeamBright)
            ) {
                Text(
                    text = "0-NET",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = TeHardware.PhosphorGreen,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        HorizontalDivider(color = TeHardware.Seam, thickness = 1.dp)
    }
}

@Composable
private fun TeKeycapLogo(size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val corner = CornerRadius(w * 0.22f, w * 0.22f)

        // Machined dark aluminum body
        drawRoundRect(
            brush = Brush.linearGradient(
                listOf(Color(0xFF282B33), Color(0xFF14151A)),
                start = Offset.Zero,
                end = Offset(w, h)
            ),
            topLeft = Offset.Zero,
            size = this.size,
            cornerRadius = corner
        )
        drawRoundRect(
            color = TeHardware.SeamBright,
            topLeft = Offset(0.5f, 0.5f),
            size = Size(w - 1f, h - 1f),
            cornerRadius = corner,
            style = Stroke(width = 1.dp.toPx())
        )
        // Recessed concave key dish
        val inset = w * 0.14f
        drawRoundRect(
            color = Color(0xFF121318),
            topLeft = Offset(inset, inset),
            size = Size(w - inset * 2, h - inset * 2),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = Stroke(width = 0.8.dp.toPx())
        )
        // Engraved white 'L' glyph
        val path = Path().apply {
            moveTo(w * 0.34f, h * 0.30f)
            lineTo(w * 0.34f, h * 0.67f)
            lineTo(w * 0.61f, h * 0.67f)
        }
        drawPath(
            path = path,
            color = TeHardware.BoneWhite,
            style = Stroke(width = w * 0.09f, cap = StrokeCap.Square, join = StrokeJoin.Miter)
        )
        // Signal Orange circular hardware LED
        drawCircle(
            color = TeHardware.SignalOrange,
            radius = w * 0.068f,
            center = Offset(w * 0.67f, h * 0.34f)
        )
    }
}

// ============================================================================
// MACHINED ALUMINUM BOTTOM HARDWARE DOCK
// ============================================================================

@Composable
private fun TeInstrumentDock(
    activeTab: MainTab,
    onSelectTab: (MainTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(TeHardware.Chassis)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = TeHardware.Seam, thickness = 1.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = TeHardware.Recessed,
                border = BorderStroke(1.dp, TeHardware.Seam),
                modifier = Modifier.fillMaxWidth()
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp)
                ) {
                    val tabWidth = maxWidth / MainTab.entries.size
                    val selectedIndex = MainTab.entries.indexOf(activeTab).coerceAtLeast(0)
                    val shifterOffset by animateDpAsState(
                        targetValue = tabWidth * selectedIndex,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "dockShifter"
                    )

                    // Smooth sliding hardware switcher pill
                    Surface(
                        modifier = Modifier
                            .offset(x = shifterOffset)
                            .width(tabWidth)
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = TeHardware.Elevated,
                        border = BorderStroke(1.dp, TeHardware.SeamBright)
                    ) {}

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            val view = LocalView.current
                            val haptics = LocalTeFeedback.current
                            val fg by animateColorAsState(
                                targetValue = if (selected) TeHardware.BoneWhite else TeHardware.TextMuted,
                                label = "teDockFg"
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            haptics.tab(view)
                                            onSelectTab(tab)
                                        }
                                    ),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                TeTabIcon(tab = tab, tint = fg)
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = tab.label,
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    letterSpacing = 0.6.sp,
                                    color = fg,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeTabIcon(tab: MainTab, tint: Color) {
    Canvas(modifier = Modifier.size(18.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.088f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (tab) {
            MainTab.HOME -> {
                val roof = Path().apply {
                    moveTo(w * 0.14f, h * 0.48f)
                    lineTo(w * 0.50f, h * 0.17f)
                    lineTo(w * 0.86f, h * 0.48f)
                }
                val body = Path().apply {
                    moveTo(w * 0.24f, h * 0.44f)
                    lineTo(w * 0.24f, h * 0.83f)
                    lineTo(w * 0.76f, h * 0.83f)
                    lineTo(w * 0.76f, h * 0.44f)
                }
                drawPath(roof, color = tint, style = stroke)
                drawPath(body, color = tint, style = stroke)
            }
            MainTab.MODELS -> {
                val cell = w * 0.27f
                val r = CornerRadius(w * 0.07f, w * 0.07f)
                drawRoundRect(tint, Offset(w * 0.16f, h * 0.16f), Size(cell, cell), r, style = stroke)
                drawRoundRect(tint, Offset(w * 0.57f, h * 0.16f), Size(cell, cell), r, style = stroke)
                drawRoundRect(tint, Offset(w * 0.16f, h * 0.57f), Size(cell, cell), r, style = stroke)
                drawRoundRect(tint, Offset(w * 0.57f, h * 0.57f), Size(cell, cell), r, style = stroke)
            }
            MainTab.DICTIONARY -> {
                val book = Path().apply {
                    moveTo(w * 0.18f, h * 0.22f)
                    lineTo(w * 0.50f, h * 0.27f)
                    lineTo(w * 0.82f, h * 0.22f)
                    lineTo(w * 0.82f, h * 0.78f)
                    lineTo(w * 0.50f, h * 0.83f)
                    lineTo(w * 0.18f, h * 0.78f)
                    close()
                    moveTo(w * 0.50f, h * 0.27f)
                    lineTo(w * 0.50f, h * 0.83f)
                }
                drawPath(book, color = tint, style = stroke)
            }
            MainTab.SETTINGS -> {
                drawLine(tint, Offset(w * 0.14f, h * 0.34f), Offset(w * 0.86f, h * 0.34f), strokeWidth = w * 0.088f, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.14f, h * 0.66f), Offset(w * 0.86f, h * 0.66f), strokeWidth = w * 0.088f, cap = StrokeCap.Round)
                drawCircle(color = TeHardware.Recessed, radius = w * 0.115f, center = Offset(w * 0.36f, h * 0.34f))
                drawCircle(color = tint, radius = w * 0.115f, center = Offset(w * 0.36f, h * 0.34f), style = stroke)
                drawCircle(color = TeHardware.Recessed, radius = w * 0.115f, center = Offset(w * 0.65f, h * 0.66f))
                drawCircle(color = tint, radius = w * 0.115f, center = Offset(w * 0.65f, h * 0.66f), style = stroke)
            }
        }
    }
}

// ============================================================================
// HOME TAB — HARDWARE DECK + TELEMETRY + OLED MONITOR + FADERS
// ============================================================================

@Composable
private fun HomeTabContent(
    modelsUi: ModelsUiSnapshot,
    selectedTheme: KeyboardTheme,
    selectedGlassMode: GlassBackdropMode,
    glassOpacity: Float,
    glassBlurEnabled: Boolean,
    customPhotoExists: Boolean,
    glassPhotoStatus: String,
    numberRowEnabled: Boolean,
    heightPreset: KeyboardHeightPreset,
    oneHandedMode: OneHandedMode,
    smartFormattingEnabled: Boolean,
    onEnableSettings: () -> Unit,
    onSwitchKeyboard: () -> Unit,
    onSelectTheme: (KeyboardTheme) -> Unit,
    onSelectGlassMode: (GlassBackdropMode) -> Unit,
    onChooseGlassPhoto: () -> Unit,
    onOpacityChange: (Float) -> Unit,
    onBlurToggle: (Boolean) -> Unit,
    onNumberRowToggle: (Boolean) -> Unit,
    onHeightPresetSelect: (KeyboardHeightPreset) -> Unit,
    onOneHandedSelect: (OneHandedMode) -> Unit,
    onSmartFormattingToggle: (Boolean) -> Unit
) {
    val view = LocalView.current
    val haptics = LocalTeFeedback.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, top = 14.dp, end = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 00 // QUICK INPUT KEYS + COMPACT TELEMETRY STRIP
        item(key = "control_deck") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1.2f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptics.tap(view)
                                onEnableSettings()
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = TeHardware.BoneWhite
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Enable Keyboard",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = TeHardware.InkBlack
                            )
                            Text(
                                text = "↗",
                                fontSize = 14.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = TeHardware.InkBlack
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptics.tap(view)
                                onSwitchKeyboard()
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = TeHardware.Elevated,
                        border = BorderStroke(1.dp, TeHardware.SeamBright)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Switch IME",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TeHardware.TextPrimary
                            )
                            Text(
                                text = "⇄",
                                fontSize = 15.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TeHardware.CoolSilver
                            )
                        }
                    }
                }

                // Compact 2-Column Instrument Gauges
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val sttReady = modelsUi.statuses["tinyasr-en"]?.installed == true
                    TeInstrumentPanel(
                        code = "01 / ENGINE",
                        headline = if (sttReady) "tinyasr" else "standby",
                        caption = "LFM2.5 · VAD",
                        modifier = Modifier.weight(1f)
                    ) {
                        Canvas(modifier = Modifier.fillMaxWidth().height(7.dp)) {
                            val heights = listOf(0.4f, 0.9f, 0.6f, 1.0f, 0.7f, 0.45f, 0.85f, 0.5f, 0.75f, 0.35f)
                            val barW = 3.dp.toPx()
                            val gap = (size.width - barW * heights.size) / (heights.size - 1)
                            heights.forEachIndexed { idx, frac ->
                                val bh = size.height * frac
                                drawRect(
                                    color = if (idx == 3 || idx == 6) TeHardware.SignalOrange else TeHardware.SeamBright,
                                    topLeft = Offset(idx * (barW + gap), size.height - bh),
                                    size = Size(barW, bh)
                                )
                            }
                        }
                    }

                    TeInstrumentPanel(
                        code = "02 / VAULT",
                        headline = "${modelsUi.totalMb} MB",
                        caption = "${modelsUi.installedCount} PACKS",
                        modifier = Modifier.weight(1f)
                    ) {
                        Canvas(modifier = Modifier.fillMaxWidth().height(7.dp)) {
                            val ticks = 14
                            val step = size.width / ticks
                            for (i in 0..ticks) {
                                val x = i * step
                                val th = if (i % 4 == 0) size.height else size.height * 0.55f
                                drawLine(
                                    color = if (i <= 9) TeHardware.BoneWhite else TeHardware.SeamBright,
                                    start = Offset(x, size.height),
                                    end = Offset(x, size.height - th),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }
                        }
                    }
                }
            }
        }

        // 03 // SURFACE OPTICS & PRECISION FADER
        item(key = "optics") {
            TeHardwareModule(
                index = "03",
                title = "SURFACE OPTICS",
                rightTag = themeCodeName(selectedTheme)
            ) {
                TeMicroLabel("THEME PRESET")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    KeyboardTheme.entries.chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { theme ->
                                val label = when (theme) {
                                    KeyboardTheme.DYNAMIC_MATERIAL_YOU -> "Dynamic"
                                    KeyboardTheme.LIQUID_GLASS -> "Glass"
                                    KeyboardTheme.MATERIAL_OBSIDIAN -> "Obsidian"
                                    KeyboardTheme.AMOLED_BLACK -> "AMOLED"
                                    KeyboardTheme.MINIMAL_BORDERLESS -> "Minimal"
                                }
                                TeLedKeyButton(
                                    label = label,
                                    selected = selectedTheme == theme,
                                    onClick = { onSelectTheme(theme) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowItems.size < 3) {
                                repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }

                if (selectedTheme == KeyboardTheme.LIQUID_GLASS) {
                    HorizontalDivider(color = TeHardware.Seam, thickness = 1.dp)
                    TeMicroLabel("GLASS BACKDROP MODE")
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassBackdropMode.entries.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { mode ->
                                    val label = when (mode) {
                                        GlassBackdropMode.CRYSTAL_BOTANICAL -> "Botanical"
                                        GlassBackdropMode.PRISM_AURORA -> "Aurora"
                                        GlassBackdropMode.CUSTOM_PHOTO -> "Custom Photo"
                                        GlassBackdropMode.LIVE_APP_BLUR -> "Live Blur"
                                    }
                                    TeLedKeyButton(
                                        label = label,
                                        selected = selectedGlassMode == mode,
                                        onClick = { onSelectGlassMode(mode) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    haptics.tap(view)
                                    onChooseGlassPhoto()
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = TeHardware.Elevated,
                            border = BorderStroke(1.dp, TeHardware.SeamBright)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                                Text(
                                    text = if (customPhotoExists) "Change Photo" else "Choose Photo",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TeHardware.TextPrimary
                                )
                            }
                        }
                        Text(
                            text = when {
                                glassPhotoStatus.isNotEmpty() -> glassPhotoStatus
                                customPhotoExists -> "PHOTO LOADED"
                                else -> "NO CUSTOM PHOTO"
                            },
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = if (customPhotoExists) TeHardware.PhosphorGreen else TeHardware.TextMuted
                        )
                    }

                    HorizontalDivider(color = TeHardware.Seam, thickness = 1.dp)

                    TePrecisionFader(
                        label = "BACKDROP OPACITY",
                        initialOpacity = glassOpacity,
                        onOpacityCommit = onOpacityChange
                    )

                    HorizontalDivider(color = TeHardware.Seam, thickness = 1.dp)

                    TeHardwareToggleRow(
                        title = "Optical Frost Blur",
                        subtitle = if (glassBlurEnabled) "Real-time frosted key dispersion" else "Clear refraction only",
                        checked = glassBlurEnabled,
                        onCheckedChange = onBlurToggle
                    )
                }
            }
        }

        // 04 // ERGONOMICS & MECHANICS
        item(key = "ergonomics") {
            TeHardwareModule(
                index = "04",
                title = "ERGONOMICS",
                rightTag = heightPreset.displayName.uppercase()
            ) {
                TeHardwareToggleRow(
                    title = "5th Number Row (1–0)",
                    subtitle = "Dedicated numeric strip above QWERTY",
                    checked = numberRowEnabled,
                    onCheckedChange = onNumberRowToggle
                )

                HorizontalDivider(color = TeHardware.Seam, thickness = 1.dp)

                TeMicroLabel("KEYCAP HEIGHT")
                TeSteppedRocker(
                    items = KeyboardHeightPreset.entries,
                    selected = heightPreset,
                    labelOf = { if (it == KeyboardHeightPreset.EXTRA_TALL) "X-Tall" else it.displayName },
                    onSelect = onHeightPresetSelect
                )

                TeMicroLabel("ONE-HANDED OFFSET")
                TeSteppedRocker(
                    items = OneHandedMode.entries,
                    selected = oneHandedMode,
                    labelOf = { it.displayName },
                    onSelect = onOneHandedSelect
                )

                HorizontalDivider(color = TeHardware.Seam, thickness = 1.dp)

                TeHardwareToggleRow(
                    title = "Smart Punctuation",
                    subtitle = "Auto-close brackets & space cleanup",
                    checked = smartFormattingEnabled,
                    onCheckedChange = onSmartFormattingToggle
                )
            }
        }
    }
}

@Composable
private fun TeInstrumentPanel(
    code: String,
    headline: String,
    caption: String,
    modifier: Modifier = Modifier,
    visual: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = TeHardware.Panel,
        border = BorderStroke(1.dp, TeHardware.Seam)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(code, fontSize = 8.sp, fontFamily = FontFamily.Monospace, color = TeHardware.TextMuted)
                Text(caption, fontSize = 8.sp, fontFamily = FontFamily.Monospace, color = TeHardware.CoolSilver, maxLines = 1)
            }
            Text(headline, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = TeHardware.TextPrimary, maxLines = 1)
            visual()
        }
    }
}

private fun themeCodeName(theme: KeyboardTheme): String = when (theme) {
    KeyboardTheme.DYNAMIC_MATERIAL_YOU -> "DYNAMIC"
    KeyboardTheme.LIQUID_GLASS -> "LIQUID"
    KeyboardTheme.MATERIAL_OBSIDIAN -> "OBSIDIAN"
    KeyboardTheme.AMOLED_BLACK -> "AMOLED"
    KeyboardTheme.MINIMAL_BORDERLESS -> "MINIMAL"
}

// ============================================================================
// MODELS TAB — TELEMETRY STORAGE RULER & HARDWARE SPEC ROWS
// ============================================================================

@Composable
private fun ModelsTabContent(
    modelsUi: ModelsUiSnapshot,
    selectedProfile: LlmProfile,
    selectedVoice: String,
    replayCacheEnabled: Boolean,
    importStatus: String,
    onSelectProfile: (LlmProfile) -> Unit,
    onImportLlm: (LlmProfile) -> Unit,
    onImportStt: (PackSpec) -> Unit,
    onImportTts: (PackSpec) -> Unit,
    onDeletePack: (String) -> Unit,
    onSelectVoice: (String) -> Unit,
    onReplayCacheToggle: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, top = 14.dp, end = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "storage_ruler") {
            TeHardwareModule(
                index = "00",
                title = "DISK ALLOCATION",
                rightTag = "${modelsUi.totalMb} MB · ${modelsUi.installedCount} PACKS"
            ) {
                val total = max(1L, modelsUi.totalMb).toFloat()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(TeHardware.Recessed)
                        .padding(1.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (modelsUi.llmMb > 0) Box(Modifier.weight((modelsUi.llmMb / total).coerceAtLeast(0.05f)).fillMaxHeight().background(TeHardware.SignalOrange))
                    if (modelsUi.sttMb > 0) Box(Modifier.weight((modelsUi.sttMb / total).coerceAtLeast(0.05f)).fillMaxHeight().background(TeHardware.BoneWhite))
                    if (modelsUi.ttsMb > 0) Box(Modifier.weight((modelsUi.ttsMb / total).coerceAtLeast(0.03f)).fillMaxHeight().background(TeHardware.CoolSilver))
                    if (modelsUi.totalMb == 0L) Box(Modifier.fillMaxSize().background(TeHardware.Seam))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TeLegend("LLM ${modelsUi.llmMb}MB", TeHardware.SignalOrange)
                    TeLegend("STT ${modelsUi.sttMb}MB", TeHardware.BoneWhite)
                    TeLegend("TTS ${modelsUi.ttsMb}MB", TeHardware.CoolSilver)
                }
            }
        }

        if (importStatus.isNotEmpty()) {
            item(key = "import_status") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = TeHardware.Recessed,
                    border = BorderStroke(1.dp, TeHardware.SignalOrange),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = importStatus.uppercase(),
                        modifier = Modifier.padding(12.dp),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = TeHardware.SignalOrange
                    )
                }
            }
        }

        item(key = "llm") {
            TeHardwareModule(index = "01", title = "TEXT AI (GGUF)", rightTag = "LLAMA.CPP") {
                TeSteppedRocker(
                    items = LlmProfile.entries,
                    selected = selectedProfile,
                    labelOf = { if (it == LlmProfile.FAST_1_2B) "Fast 1.2B" else "Quality 1.7B" },
                    onSelect = onSelectProfile
                )
                LlmProfile.entries.forEach { profile ->
                    val status = modelsUi.statuses[profile.id]
                    val subtitle = if (status?.installed == true) "INSTALLED · ${status.sizeMb} MB" else "NOT IMPORTED"
                    TePackRow(
                        title = profile.displayName,
                        spec = if (profile == LlmProfile.FAST_1_2B) "LFM2.5 · Q4_K_M" else "QWEN 3 · Q4_K_M",
                        subtitle = subtitle,
                        installed = status?.installed == true,
                        onImport = { onImportLlm(profile) },
                        onDelete = { onDeletePack(profile.id) }
                    )
                }
            }
        }

        item(key = "stt") {
            TeHardwareModule(index = "02", title = "VOICE ENCLAVE (STT)", rightTag = "TINYASR + VAD") {
                STT_PACK_SPECS.forEach { spec ->
                    val status = modelsUi.statuses[spec.id]
                    val subtitle = if (status?.installed == true) {
                        if (status.sizeMb > 0) "INSTALLED · ${status.sizeMb} MB" else "INSTALLED"
                    } else {
                        "NOT IMPORTED"
                    }
                    TePackRow(
                        title = spec.label,
                        spec = spec.spec,
                        subtitle = subtitle,
                        installed = status?.installed == true,
                        onImport = { onImportStt(spec) },
                        onDelete = { onDeletePack(spec.id) }
                    )
                }
            }
        }

        item(key = "tts") {
            TeHardwareModule(index = "03", title = "SPEECH SYNTHESIS", rightTag = "NEURAL TTS") {
                TeMicroLabel("ACTIVE VOICE PROFILE")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TtsVoiceCatalog.voices.forEach { profile ->
                        TeLedKeyButton(
                            label = profile.shortLabel,
                            selected = profile.id.equals(selectedVoice, ignoreCase = true),
                            onClick = { onSelectVoice(profile.id) }
                        )
                    }
                }
                HorizontalDivider(color = TeHardware.Seam, thickness = 1.dp)
                TeHardwareToggleRow(
                    title = "Replay Audio Cache",
                    subtitle = "Off = zero-disk stream; On = 25 MB TTL cache",
                    checked = replayCacheEnabled,
                    onCheckedChange = onReplayCacheToggle
                )
                TTS_PACK_SPECS.forEach { spec ->
                    val status = modelsUi.statuses[spec.id]
                    TePackRow(
                        title = spec.label,
                        spec = spec.spec,
                        subtitle = if (status?.installed == true) "INSTALLED" else "NOT IMPORTED",
                        installed = status?.installed == true,
                        onImport = { onImportTts(spec) },
                        onDelete = { onDeletePack(spec.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TeLegend(label: String, swatch: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(7.dp).background(swatch))
        Text(label, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = TeHardware.TextMuted)
    }
}

// ============================================================================
// WORDS TAB — SWISS LEXICON MATRIX
// ============================================================================

@Composable
private fun DictionaryTabContent(
    snippets: List<TextSnippet>,
    ngramSnapshot: NgramSnapshot,
    touchOffsets: Map<String, Pair<Float, Float>>,
    onSaveSnippet: (String, String, () -> Unit) -> Unit,
    onDeleteSnippet: (String) -> Unit,
    onAddWord: (String, () -> Unit) -> Unit,
    onRemoveWord: (String) -> Unit,
    onClearDictionary: () -> Unit,
    onResetCalibration: () -> Unit
) {
    val view = LocalView.current
    val haptics = LocalTeFeedback.current
    var newTrigger by remember { mutableStateOf("") }
    var newExpansion by remember { mutableStateOf("") }
    var newWord by remember { mutableStateOf("") }
    var wordsDropdownExpanded by rememberSaveable { mutableStateOf(false) }

    val topWords = remember(ngramSnapshot) {
        ngramSnapshot.unigrams.entries.sortedByDescending { it.value }.take(25)
    }
    val topDrifts = remember(touchOffsets) {
        touchOffsets.entries
            .sortedByDescending { hypot(it.value.first.toDouble(), it.value.second.toDouble()) }
            .take(8)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, top = 14.dp, end = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "counters") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TeCounterBox("SNIPPETS", snippets.size.toString(), Modifier.weight(1f))
                TeCounterBox("N-GRAMS", ngramSnapshot.unigrams.size.toString(), Modifier.weight(1f))
                TeCounterBox("OFFSETS", touchOffsets.size.toString(), Modifier.weight(1f))
            }
        }

        item(key = "snippet_add") {
            TeHardwareModule(index = "01", title = "SLASH SNIPPETS", rightTag = "AES-256") {
                Text(
                    "Type a /trigger to expand encrypted snippets in one tap.",
                    fontSize = 12.sp,
                    color = TeHardware.TextMuted
                )
                OutlinedTextField(
                    value = newTrigger,
                    onValueChange = { newTrigger = it },
                    label = { Text("Trigger (e.g. /mail)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = teFieldColors()
                )
                OutlinedTextField(
                    value = newExpansion,
                    onValueChange = { newExpansion = it },
                    label = { Text("Expanded text") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = teFieldColors()
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            haptics.tap(view)
                            onSaveSnippet(newTrigger, newExpansion) {
                                newTrigger = ""
                                newExpansion = ""
                            }
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = TeHardware.BoneWhite
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Save Snippet",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TeHardware.InkBlack
                        )
                    }
                }
            }
        }

        items(snippets, key = { "snip_${it.trigger}" }) { snip ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TeHardware.Panel,
                border = BorderStroke(1.dp, TeHardware.Seam)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = TeHardware.Recessed,
                            border = BorderStroke(1.dp, TeHardware.SignalOrange.copy(alpha = 0.7f))
                        ) {
                            Text(
                                text = snip.trigger,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = TeHardware.SignalOrange,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = snip.expansion,
                            fontSize = 12.sp,
                            color = TeHardware.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "DEL",
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = TeHardware.DangerRed,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                haptics.tap(view)
                                onDeleteSnippet(snip.trigger)
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }

        item(key = "dict_header") {
            TeHardwareModule(index = "02", title = "PERSONAL DICTIONARY", rightTag = "${ngramSnapshot.bigrams.size} PAIRS") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newWord,
                        onValueChange = { newWord = it },
                        label = { Text("Add word") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = teFieldColors()
                    )
                    Surface(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                haptics.tap(view)
                                onAddWord(newWord) { newWord = "" }
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = TeHardware.SignalOrange
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp)) {
                            Text("ADD", fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = TeHardware.BoneWhite)
                        }
                    }
                }

                // Collapsible Dropdown for Learned Words
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            haptics.tap(view)
                            wordsDropdownExpanded = !wordsDropdownExpanded
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = TeHardware.Recessed,
                    border = BorderStroke(1.dp, TeHardware.SeamBright)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Learned Words (${ngramSnapshot.unigrams.size})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TeHardware.TextPrimary
                        )
                        Text(
                            text = if (wordsDropdownExpanded) "▲" else "▼",
                            fontSize = 11.sp,
                            color = TeHardware.CoolSilver
                        )
                    }
                }

                AnimatedVisibility(visible = wordsDropdownExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (topWords.isEmpty()) {
                            Text("No learned words yet.", fontSize = 12.sp, color = TeHardware.TextMuted)
                        } else {
                            topWords.forEach { (word, count) ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = TeHardware.Recessed,
                                    border = BorderStroke(1.dp, TeHardware.Seam)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("$word ($count×)", fontSize = 13.sp, color = TeHardware.TextPrimary)
                                        Text(
                                            text = "REMOVE",
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = TeHardware.TextMuted,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable {
                                                    haptics.tap(view)
                                                    onRemoveWord(word)
                                                }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Text(
                                    text = "CLEAR LEARNED WORDS",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = TeHardware.DangerRed,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            haptics.tap(view)
                                            onClearDictionary()
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "touch_calibration") {
            TeHardwareModule(index = "03", title = "TOUCH CALIBRATION", rightTag = "ADAPTIVE") {
                Text(
                    if (touchOffsets.isEmpty()) "No per-key drift learned yet."
                    else "${touchOffsets.size} key offsets calibrated from neighbor corrections.",
                    fontSize = 12.sp,
                    color = TeHardware.TextMuted
                )
                topDrifts.forEach { (key, delta) ->
                    Text(
                        "KEY '${key.uppercase()}' // dx=${"%+.2f".format(delta.first)}dp  dy=${"%+.2f".format(delta.second)}dp",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = TeHardware.CoolSilver
                    )
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            haptics.tap(view)
                            onResetCalibration()
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = TeHardware.Elevated,
                    border = BorderStroke(1.dp, TeHardware.SeamBright)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("Reset Calibration", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TeHardware.TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun TeCounterBox(label: String, value: String, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = TeHardware.Panel,
        border = BorderStroke(1.dp, TeHardware.Seam)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = TeHardware.TextMuted)
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = TeHardware.TextPrimary)
        }
    }
}

// ============================================================================
// SYSTEM TAB — HARDWARE PRIVACY & OLED DIAGNOSTICS
// ============================================================================

@Composable
private fun SettingsTabContent(
    historyUi: HistoryUiSnapshot,
    modelsUi: ModelsUiSnapshot,
    shaStatus: String,
    benchmarkReport: String,
    isBenchmarking: Boolean,
    onToggleHistoryType: (HistoryEntryType, Boolean) -> Unit,
    onToggleNgramLearning: (Boolean) -> Unit,
    onPruneHistory: () -> Unit,
    onPanicWipe: () -> Unit,
    onClearTtsCache: () -> Unit,
    onVerifySha: () -> Unit,
    onRunBenchmarks: () -> Unit
) {
    val view = LocalView.current
    val haptics = LocalTeFeedback.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, top = 14.dp, end = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "history_privacy") {
            TeHardwareModule(index = "01", title = "PRIVACY ENCLAVE", rightTag = "AES-256-GCM") {
                Text(
                    "Hardware Keystore encrypted store • Password & incognito fields excluded",
                    fontSize = 12.sp,
                    color = TeHardware.TextMuted
                )
                historyUi.items.forEach { entry ->
                    HorizontalDivider(color = TeHardware.Seam, thickness = 1.dp)
                    TeHardwareToggleRow(
                        title = "${entry.type.name} (${entry.count})",
                        subtitle = "Retains up to ${entry.type.maxRows} entries",
                        checked = entry.enabled,
                        onCheckedChange = { checked -> onToggleHistoryType(entry.type, checked) }
                    )
                }
                HorizontalDivider(color = TeHardware.Seam, thickness = 1.dp)
                TeHardwareToggleRow(
                    title = "Personal N-gram Learning",
                    subtitle = "Learn typed words & phrases locally",
                    checked = historyUi.ngramEnabled,
                    onCheckedChange = onToggleNgramLearning
                )
                HorizontalDivider(color = TeHardware.Seam, thickness = 1.dp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                haptics.tap(view)
                                onPruneHistory()
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = TeHardware.Elevated,
                        border = BorderStroke(1.dp, TeHardware.SeamBright)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Prune Expired", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TeHardware.TextPrimary)
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                haptics.tap(view)
                                onPanicWipe()
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = TeHardware.DangerBg,
                        border = BorderStroke(1.dp, TeHardware.DangerRed.copy(alpha = 0.6f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Panic Wipe", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TeHardware.DangerRed)
                        }
                    }
                }
            }
        }

        item(key = "diagnostics") {
            TeHardwareModule(index = "02", title = "OLED DIAGNOSTICS", rightTag = "ARM64 C++17") {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = TeHardware.Recessed,
                    border = BorderStroke(1.dp, TeHardware.Seam),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(modelsUi.nativeStatus, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = TeHardware.PhosphorGreen)
                        Text(
                            "MODELS // ${modelsUi.installedCount} PACKS (${modelsUi.totalMb} MB) · TTS CACHE ${modelsUi.cacheBytes} B",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TeHardware.TextMuted
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                haptics.tap(view)
                                onClearTtsCache()
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = TeHardware.Elevated,
                        border = BorderStroke(1.dp, TeHardware.SeamBright)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Clear TTS Cache", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = TeHardware.TextPrimary)
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                haptics.tap(view)
                                onVerifySha()
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = TeHardware.Elevated,
                        border = BorderStroke(1.dp, TeHardware.SeamBright)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Verify SHA-256", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = TeHardware.TextPrimary)
                        }
                    }
                }
                if (shaStatus.isNotEmpty()) {
                    Text(shaStatus, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = TeHardware.CoolSilver)
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !isBenchmarking) {
                            haptics.tap(view)
                            onRunBenchmarks()
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isBenchmarking) TeHardware.Elevated else TeHardware.BoneWhite
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (isBenchmarking) "Benchmarking..." else "Run On-Device Benchmarks",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isBenchmarking) TeHardware.TextMuted else TeHardware.InkBlack
                        )
                    }
                }
                if (benchmarkReport.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TeHardware.Recessed,
                        border = BorderStroke(1.dp, TeHardware.Seam),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = benchmarkReport,
                            modifier = Modifier.padding(12.dp),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = TeHardware.TextPrimary
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// TEENAGE ENGINEERING REUSABLE INSTRUMENT PRIMITIVES
// ============================================================================

@Composable
private fun TeHardwareModule(
    index: String,
    title: String,
    rightTag: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = TeHardware.Panel,
        border = BorderStroke(1.dp, TeHardware.Seam),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Precision instrument header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TeHardware.Elevated.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = index,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = TeHardware.SignalOrange
                    )
                    Text(
                        text = title,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp,
                        color = TeHardware.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = rightTag,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TeHardware.TextMuted
                )
            }
            HorizontalDivider(color = TeHardware.Seam, thickness = 1.dp)
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}

@Composable
private fun TeMicroLabel(text: String) {
    Text(
        text = text,
        fontSize = 10.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.6.sp,
        color = TeHardware.TextMuted
    )
}

@Composable
private fun TeLedKeyButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val haptics = LocalTeFeedback.current
    Surface(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable {
                haptics.tap(view)
                onClick()
            },
        shape = RoundedCornerShape(10.dp),
        color = if (selected) TeHardware.BoneWhite else TeHardware.Recessed,
        border = BorderStroke(1.dp, if (selected) TeHardware.BoneWhite else TeHardware.Seam)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) TeHardware.InkBlack else TeHardware.CoolSilver,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun <T> TeSteppedRocker(
    items: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit
) {
    val view = LocalView.current
    val haptics = LocalTeFeedback.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = TeHardware.Recessed,
        border = BorderStroke(1.dp, TeHardware.SeamBright),
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            items.forEachIndexed { idx, item ->
                val isSelected = item == selected
                if (idx > 0) {
                    Box(Modifier.width(1.dp).fillMaxHeight().background(TeHardware.Seam))
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (isSelected) TeHardware.BoneWhite else Color.Transparent)
                        .clickable {
                            haptics.tap(view)
                            onSelect(item)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelOf(item),
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) TeHardware.InkBlack else TeHardware.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TePrecisionFader(
    label: String,
    initialOpacity: Float,
    onOpacityCommit: (Float) -> Unit
) {
    val view = LocalView.current
    val haptics = LocalTeFeedback.current
    var localVal by remember(initialOpacity) { mutableFloatStateOf(initialOpacity.coerceIn(0f, 1f)) }
    var lastDetentStep by remember(initialOpacity) { mutableIntStateOf((initialOpacity.coerceIn(0f, 1f) * 40f).roundToInt()) }
    var barWidthPx by remember { mutableIntStateOf(1) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TeMicroLabel(label)
            Text(
                text = "${(localVal * 100f).roundToInt()}%",
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = TeHardware.SignalOrange
            )
        }

        // Hardware Analog Fader Track with millimeter ticks & machined cap
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(TeHardware.Recessed)
                .onSizeChanged { barWidthPx = it.width.coerceAtLeast(1) }
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        val next = (pos.x / barWidthPx.toFloat()).coerceIn(0f, 1f)
                        localVal = next
                        lastDetentStep = (next * 40f).roundToInt()
                        haptics.tap(view)
                        onOpacityCommit(next)
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val next = (change.position.x / barWidthPx.toFloat()).coerceIn(0f, 1f)
                        localVal = next
                        val step = (next * 40f).roundToInt()
                        if (step != lastDetentStep) {
                            lastDetentStep = step
                            haptics.sliderTick(view)
                        }
                        onOpacityCommit(next)
                    }
                }
                .drawBehind {
                    drawRoundRect(
                        color = TeHardware.SeamBright,
                        cornerRadius = CornerRadius(10.dp.toPx()),
                        style = Stroke(1.dp.toPx())
                    )
                    // Millimeter scale ticks along bottom edge
                    val ticks = 20
                    val step = size.width / ticks
                    for (i in 1 until ticks) {
                        val tx = i * step
                        val th = if (i % 5 == 0) 10.dp.toPx() else 5.dp.toPx()
                        drawLine(
                            color = TeHardware.SeamBright,
                            start = Offset(tx, size.height),
                            end = Offset(tx, size.height - th),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    // Signal Orange active level bar + Bone-White fader cap
                    val fillW = (size.width * localVal).coerceIn(10.dp.toPx(), size.width)
                    drawRect(
                        color = TeHardware.SignalOrange.copy(alpha = 0.28f),
                        topLeft = Offset(0f, 0f),
                        size = Size(fillW, size.height)
                    )
                    val capX = (fillW - 5.dp.toPx()).coerceIn(4.dp.toPx(), size.width - 10.dp.toPx())
                    drawRoundRect(
                        color = TeHardware.BoneWhite,
                        topLeft = Offset(capX, 5.dp.toPx()),
                        size = Size(6.dp.toPx(), size.height - 10.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx())
                    )
                }
        )
    }
}

@Composable
private fun TeHardwareToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val view = LocalView.current
    val haptics = LocalTeFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    val next = !checked
                    haptics.toggle(view, next)
                    onCheckedChange(next)
                }
            )
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = TeHardware.TextPrimary)
            Text(subtitle, fontSize = 11.sp, color = TeHardware.TextMuted)
        }
        TeHardwareSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun TeHardwareSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val view = LocalView.current
    val haptics = LocalTeFeedback.current
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 3.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "teSwitch"
    )
    Surface(
        modifier = Modifier
            .width(52.dp)
            .height(29.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable {
                val next = !checked
                haptics.toggle(view, next)
                onCheckedChange(next)
            },
        shape = RoundedCornerShape(999.dp),
        color = TeHardware.Recessed,
        border = BorderStroke(1.dp, if (checked) TeHardware.SignalOrange else TeHardware.SeamBright)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            Surface(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(21.dp),
                shape = CircleShape,
                color = if (checked) TeHardware.BoneWhite else TeHardware.SeamBright
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (checked) TeHardware.SignalOrange else TeHardware.Recessed)
                    )
                }
            }
        }
    }
}

@Composable
private fun TePackRow(
    title: String,
    spec: String,
    subtitle: String,
    installed: Boolean,
    onImport: () -> Unit,
    onDelete: () -> Unit
) {
    val view = LocalView.current
    val haptics = LocalTeFeedback.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = TeHardware.Recessed,
        border = BorderStroke(1.dp, TeHardware.Seam),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TeHardware.TextPrimary)
                Text(spec, fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = TeHardware.TextMuted)
                Text(
                    text = subtitle,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = if (installed) TeHardware.PhosphorGreen else TeHardware.TextMuted
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            haptics.tap(view)
                            onImport()
                        },
                    shape = RoundedCornerShape(8.dp),
                    color = if (installed) TeHardware.Elevated else TeHardware.BoneWhite,
                    border = BorderStroke(1.dp, if (installed) TeHardware.SeamBright else TeHardware.BoneWhite)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                        Text(
                            text = if (installed) "UPDATE" else "IMPORT",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = if (installed) TeHardware.TextPrimary else TeHardware.InkBlack
                        )
                    }
                }
                if (installed) {
                    Surface(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                haptics.tap(view)
                                onDelete()
                            },
                        shape = RoundedCornerShape(8.dp),
                        color = TeHardware.DangerBg,
                        border = BorderStroke(1.dp, TeHardware.DangerRed.copy(alpha = 0.5f))
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 9.dp)) {
                            Text(
                                text = "DEL",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = TeHardware.DangerRed
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun teFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = TeHardware.SignalOrange,
    unfocusedBorderColor = TeHardware.SeamBright,
    focusedLabelColor = TeHardware.SignalOrange,
    unfocusedLabelColor = TeHardware.TextMuted,
    focusedTextColor = TeHardware.TextPrimary,
    unfocusedTextColor = TeHardware.TextPrimary,
    cursorColor = TeHardware.SignalOrange
)

private fun saveScaledGlassPhoto(context: Context, uri: Uri): Boolean =
    runCatching {
        val outFile = File(context.filesDir, "liquid_glass_backdrop.jpg")
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@runCatching false
        var sample = 1
        while (max(boundsOpts.outWidth / sample, boundsOpts.outHeight / sample) > 2048) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@runCatching false
        val maxDim = max(decoded.width, decoded.height)
        val scaled = if (maxDim > 1440) {
            val factor = 1440f / maxDim.toFloat()
            val w = (decoded.width * factor).roundToInt().coerceAtLeast(1)
            val h = (decoded.height * factor).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, w, h, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }
        FileOutputStream(outFile).use { fos ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 90, fos)
        }
        scaled.recycle()
        true
    }.getOrDefault(false)

private fun resolveFileName(context: Context, uri: Uri): String? {
    val cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
    return cursor?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }
}
