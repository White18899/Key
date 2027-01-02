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
import androidx.compose.runtime.DisposableEffect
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

private object LuxuryBento {
    val VoidBg = Color(0xFF060607)
    val VelvetTop = Color(0xFF151618)
    val VelvetBottom = Color(0xFF0D0E10)
    val VelvetCard = Color(0xFF101114)
    val Elevated = Color(0xFF1D1E22)
    val Recessed = Color(0xFF08090B)
    val Divider = Color(0x18FFFFFF)
    val DockBg = Color(0xFF090A0C)

    // Monochrome Obsidian Titanium + Champagne Pearl accents
    val Champagne = Color(0xFFF5F3EE)
    val ObsidianInk = Color(0xFF090A0C)
    val Platinum = Color(0xFFDADCE2)
    val GraphiteMuted = Color(0xFF6B6E77)
    val Emerald = Color(0xFF34D399)
    val RoseRed = Color(0xFFFF5C6C)
    val RoseBg = Color(0xFF261216)

    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xFF989BA3)
    val TextMuted = Color(0xFF646770)

    val CardBrush = Brush.verticalGradient(listOf(VelvetTop, VelvetBottom))
    val SpecularBorder = Brush.linearGradient(
        colors = listOf(
            Color(0x30FFFFFF),
            Color(0x16FFFFFF),
            Color(0x08FFFFFF)
        )
    )
    val SubtleBorder = Brush.linearGradient(
        colors = listOf(
            Color(0x1EFFFFFF),
            Color(0x10FFFFFF),
            Color(0x06FFFFFF)
        )
    )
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
    val nativeStatus: String = "Checking runtime...",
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
    PackSpec("tinyasr-en", "TinyASR English", "TZF · Streaming", ".tzf", false),
    PackSpec("tinyasr-hi", "TinyASR Hindi / Marathi", "TZF · Indic", ".tzf", false),
    PackSpec("silero-vad", "Silero VAD", "ONNX · Endpoint", ".onnx", false),
    PackSpec("parakeet-tdt", "Parakeet TDT 0.6B", "ONNX · En High", ".onnx", true),
    PackSpec("whisper-small", "Whisper Small", "ONNX · Multilingual", ".onnx", true)
)

private val TTS_PACK_SPECS = listOf(
    PackSpec("kokoro-en", "Kokoro-82M English", "ONNX · 24 kHz", ".onnx", true),
    PackSpec("piper-hi", "Piper Hindi", "ONNX · Compact", ".onnx", true),
    PackSpec("vits-ja", "Japanese VITS", "ONNX · Timbre", ".onnx", true)
)

private val LuxuryDarkScheme = darkColorScheme(
    primary = LuxuryBento.Champagne,
    onPrimary = LuxuryBento.ObsidianInk,
    primaryContainer = LuxuryBento.Elevated,
    onPrimaryContainer = LuxuryBento.TextPrimary,
    background = LuxuryBento.VoidBg,
    onBackground = LuxuryBento.TextPrimary,
    surface = LuxuryBento.VelvetCard,
    onSurface = LuxuryBento.TextPrimary,
    surfaceVariant = LuxuryBento.Elevated,
    onSurfaceVariant = LuxuryBento.TextSecondary,
    outline = Color(0x24FFFFFF),
    error = LuxuryBento.RoseRed,
    onError = Color.White
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#060607")),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#060607"))
        )
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = LuxuryDarkScheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = LuxuryBento.VoidBg) {
                    DarkLuxuryBentoApp()
                }
            }
        }
    }
}

@Composable
private fun DarkLuxuryBentoApp() {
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
        glassPhotoStatus = "Saving..."
        scope.launch {
            val saved = withContext(Dispatchers.IO) { saveScaledGlassPhoto(context, uri) }
            if (saved) {
                customPhotoExists = true
                selectedGlassMode = GlassBackdropMode.CUSTOM_PHOTO
                imePrefs.setGlassBackdropMode(GlassBackdropMode.CUSTOM_PHOTO)
                imePrefs.bumpGlassBackdropRevision()
                glassPhotoStatus = "Applied"
            } else {
                glassPhotoStatus = "Failed"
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
            imm?.showSoftInput(target, 1)
        }
    }

    // Monochrome Obsidian Titanium with subtle neutral platinum top sheen
    CompositionLocalProvider(LocalTeFeedback provides tactileController) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LuxuryBento.VoidBg)
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0x16FFFFFF),
                                Color(0x06FFFFFF),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, 0f),
                            radius = size.width * 1.0f
                        )
                    )
                }
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                LuxuryHeaderBar(
                    activeTab = activeTab,
                    modelsUi = modelsUi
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
                                    shaStatus = "Verifying SHA-256 checksums..."
                                    shaStatus = withContext(Dispatchers.IO) {
                                        val packs = modelStore.listInstalledPacks()
                                        if (packs.isEmpty()) {
                                            "No imported packs found."
                                        } else {
                                            packs.joinToString("\n") { pack ->
                                                val ok = modelStore.verifyPackSha256(pack.id)
                                                "${pack.id}: ${if (ok) "SHA-256 Verified" else "Failed"}"
                                            }
                                        }
                                    }
                                }
                            },
                            onRunBenchmarks = {
                                if (!isBenchmarking) {
                                    isBenchmarking = true
                                    benchmarkReport = "Running benchmarks..."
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

                LuxuryNavigationDock(
                    activeTab = activeTab,
                    onSelectTab = { activeTab = it }
                )
            }

            // Sleek flush input strip popped on theme selection
            AnimatedVisibility(
                visible = themeSandboxVisible,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                LuxuryThemePreviewInputBar(
                    activeThemeLabel = themeBadgeLabel(selectedTheme),
                    onBindEditText = { previewEditText = it },
                    onDismiss = {
                        previewEditText?.let { et ->
                            tactileController.tap(et)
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
private fun LuxuryThemePreviewInputBar(
    activeThemeLabel: String,
    onBindEditText: (EditText?) -> Unit,
    onDismiss: () -> Unit
) {
    DisposableEffect(Unit) {
        onDispose { onBindEditText(null) }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(LuxuryBento.CardBrush)
            .drawBehind {
                drawRoundRect(
                    brush = LuxuryBento.SpecularBorder,
                    cornerRadius = CornerRadius(16.dp.toPx()),
                    style = Stroke(1.dp.toPx())
                )
            }
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = LuxuryBento.Champagne
            ) {
                Text(
                    text = activeThemeLabel,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = LuxuryBento.ObsidianInk,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            AndroidView(
                modifier = Modifier.weight(1f),
                factory = { ctx ->
                    EditText(ctx).apply {
                        background = null
                        setTextColor(android.graphics.Color.parseColor("#F5F5F7"))
                        setHintTextColor(android.graphics.Color.parseColor("#646770"))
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
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onDismiss),
                shape = RoundedCornerShape(8.dp),
                color = LuxuryBento.Elevated,
                border = BorderStroke(0.75.dp, Color(0x28FFFFFF))
            ) {
                Text(
                    text = "Hide",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = LuxuryBento.TextSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

// ============================================================================
// HEADER — CLEAN TITANIUM LOGO & MONOCHROME BRAND
// ============================================================================

@Composable
private fun LuxuryHeaderBar(
    activeTab: MainTab,
    modelsUi: ModelsUiSnapshot
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LuxuryPrismLogo(size = 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = "LocalKey",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.4).sp,
                    color = LuxuryBento.TextPrimary
                )
                Text(
                    text = "${activeTab.label.lowercase().replaceFirstChar { it.uppercase() }} • ${modelsUi.installedCount} packs • ${modelsUi.totalMb} MB",
                    fontSize = 11.sp,
                    color = LuxuryBento.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        HorizontalDivider(color = LuxuryBento.Divider, thickness = 0.75.dp)
    }
}

@Composable
private fun LuxuryPrismLogo(size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val corner = CornerRadius(w * 0.27f, w * 0.27f)

        drawRoundRect(
            brush = Brush.linearGradient(
                listOf(Color(0xFF232428), Color(0xFF0E0F11)),
                start = Offset.Zero,
                end = Offset(w, h)
            ),
            topLeft = Offset.Zero,
            size = this.size,
            cornerRadius = corner
        )
        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x28FFFFFF), Color.Transparent),
                center = Offset(w * 0.54f, h * 0.44f),
                radius = w * 0.62f
            ),
            topLeft = Offset.Zero,
            size = this.size,
            cornerRadius = corner
        )
        drawRoundRect(
            brush = LuxuryBento.SpecularBorder,
            topLeft = Offset(0.5f, 0.5f),
            size = Size(w - 1f, h - 1f),
            cornerRadius = corner,
            style = Stroke(width = 0.9.dp.toPx())
        )

        val lPath = Path().apply {
            moveTo(w * 0.34f, h * 0.30f)
            lineTo(w * 0.34f, h * 0.66f)
            lineTo(w * 0.60f, h * 0.66f)
        }
        drawPath(
            path = lPath,
            color = LuxuryBento.Champagne,
            style = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(
            color = LuxuryBento.Platinum,
            radius = w * 0.08f,
            center = Offset(w * 0.65f, h * 0.38f)
        )
    }
}

// ============================================================================
// VELVET SLIDING NAVIGATION DOCK
// ============================================================================

@Composable
private fun LuxuryNavigationDock(
    activeTab: MainTab,
    onSelectTab: (MainTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LuxuryBento.DockBg)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = LuxuryBento.Divider, thickness = 0.75.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 9.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = LuxuryBento.Recessed,
                border = BorderStroke(0.85.dp, LuxuryBento.SubtleBorder),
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
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMedium),
                        label = "luxDockSlide"
                    )

                    // Sliding frosted velvet selection capsule
                    Surface(
                        modifier = Modifier
                            .offset(x = shifterOffset)
                            .width(tabWidth)
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = LuxuryBento.Elevated,
                        border = BorderStroke(0.85.dp, LuxuryBento.SpecularBorder)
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
                                targetValue = if (selected) LuxuryBento.Champagne else LuxuryBento.TextMuted,
                                label = "luxDockFg"
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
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
                                LuxuryTabIcon(tab = tab, tint = fg)
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = tab.label.lowercase().replaceFirstChar { it.uppercase() },
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) LuxuryBento.TextPrimary else LuxuryBento.TextMuted,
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
private fun LuxuryTabIcon(tab: MainTab, tint: Color) {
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
                drawCircle(color = LuxuryBento.Recessed, radius = w * 0.115f, center = Offset(w * 0.36f, h * 0.34f))
                drawCircle(color = tint, radius = w * 0.115f, center = Offset(w * 0.36f, h * 0.34f), style = stroke)
                drawCircle(color = LuxuryBento.Recessed, radius = w * 0.115f, center = Offset(w * 0.65f, h * 0.66f))
                drawCircle(color = tint, radius = w * 0.115f, center = Offset(w * 0.65f, h * 0.66f), style = stroke)
            }
        }
    }
}

// ============================================================================
// HOME TAB — DARK LUXURY BENTO STUDIO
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
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // QUICK SETUP + COMPACT TELEMETRY BENTO MATRIX
        item(key = "hero_bento") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Champagne Pearl primary action
                    Surface(
                        modifier = Modifier
                            .weight(1.18f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .clickable {
                                haptics.tap(view)
                                onEnableSettings()
                            },
                        shape = RoundedCornerShape(15.dp),
                        color = LuxuryBento.Champagne
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 15.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Enable Keyboard",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = LuxuryBento.ObsidianInk
                            )
                            Text(
                                text = "↗",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = LuxuryBento.ObsidianInk
                            )
                        }
                    }

                    // Spatial Velvet switch action
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(LuxuryBento.CardBrush)
                            .drawBehind {
                                drawRoundRect(
                                    brush = LuxuryBento.SpecularBorder,
                                    cornerRadius = CornerRadius(15.dp.toPx()),
                                    style = Stroke(0.85.dp.toPx())
                                )
                            }
                            .clickable {
                                haptics.tap(view)
                                onSwitchKeyboard()
                            }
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
                                fontWeight = FontWeight.Medium,
                                color = LuxuryBento.TextPrimary
                            )
                            Text(
                                text = "⇄",
                                fontSize = 15.sp,
                                color = LuxuryBento.TextSecondary
                            )
                        }
                    }
                }

                // Compact 2-Column Spatial Bento Tiles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val sttReady = modelsUi.statuses["tinyasr-en"]?.installed == true
                    LuxuryCompactBentoTile(
                        title = "Voice Engine",
                        value = if (sttReady) "tinyasr" else "standby",
                        meta = "LFM2.5 · VAD",
                        accent = LuxuryBento.TextSecondary,
                        modifier = Modifier.weight(1f)
                    ) {
                        Canvas(modifier = Modifier.fillMaxWidth().height(5.dp)) {
                            val heights = listOf(0.45f, 0.9f, 0.65f, 1.0f, 0.72f, 0.5f, 0.85f, 0.4f)
                            val bw = 4.dp.toPx()
                            val gap = (size.width - bw * heights.size) / (heights.size - 1)
                            heights.forEachIndexed { idx, frac ->
                                drawRoundRect(
                                    color = if (idx == 3 || idx == 6) LuxuryBento.Champagne else Color(0xFF28292E),
                                    topLeft = Offset(idx * (bw + gap), size.height * (1f - frac)),
                                    size = Size(bw, size.height * frac),
                                    cornerRadius = CornerRadius(2.dp.toPx())
                                )
                            }
                        }
                    }

                    LuxuryCompactBentoTile(
                        title = "Local Vault",
                        value = "${modelsUi.totalMb} MB",
                        meta = "${modelsUi.installedCount} packs",
                        accent = LuxuryBento.TextSecondary,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xFF232429))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.72f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Brush.horizontalGradient(listOf(LuxuryBento.GraphiteMuted, LuxuryBento.Champagne)))
                            )
                        }
                    }
                }
            }
        }

        // 01 // APPEARANCE & OPTICS
        item(key = "optics") {
            LuxuryBentoSection(
                title = "Appearance & Optics",
                badge = themeBadgeLabel(selectedTheme)
            ) {
                LuxuryMicroLabel("SURFACE THEME")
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
                                LuxuryOptionChip(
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
                    HorizontalDivider(color = LuxuryBento.Divider, thickness = 0.75.dp)
                    LuxuryMicroLabel("GLASS BACKDROP MODE")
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
                                    LuxuryOptionChip(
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
                                .clip(RoundedCornerShape(11.dp))
                                .clickable {
                                    haptics.tap(view)
                                    onChooseGlassPhoto()
                                },
                            shape = RoundedCornerShape(11.dp),
                            color = LuxuryBento.Elevated,
                            border = BorderStroke(0.85.dp, LuxuryBento.SpecularBorder)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                                Text(
                                    text = if (customPhotoExists) "Change Photo" else "Choose Photo",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = LuxuryBento.TextPrimary
                                )
                            }
                        }
                        Text(
                            text = when {
                                glassPhotoStatus.isNotEmpty() -> glassPhotoStatus
                                customPhotoExists -> "Saved locally"
                                else -> "No custom photo"
                            },
                            fontSize = 11.sp,
                            color = if (customPhotoExists) LuxuryBento.Emerald else LuxuryBento.TextMuted
                        )
                    }

                    HorizontalDivider(color = LuxuryBento.Divider, thickness = 0.75.dp)

                    LuxurySpatialSlider(
                        label = "Backdrop Opacity",
                        initialOpacity = glassOpacity,
                        onOpacityCommit = onOpacityChange
                    )

                    HorizontalDivider(color = LuxuryBento.Divider, thickness = 0.75.dp)

                    LuxuryToggleRow(
                        title = "Optical Frost Blur",
                        subtitle = if (glassBlurEnabled) "Real-time frosted key dispersion" else "Clean refraction without blur",
                        checked = glassBlurEnabled,
                        onCheckedChange = onBlurToggle
                    )
                }
            }
        }

        // 02 // LAYOUT & TYPING
        item(key = "ergonomics") {
            LuxuryBentoSection(
                title = "Layout & Ergonomics",
                badge = heightPreset.displayName.uppercase()
            ) {
                LuxuryToggleRow(
                    title = "5th Number Row (1–0)",
                    subtitle = "Dedicated numeric strip above QWERTY",
                    checked = numberRowEnabled,
                    onCheckedChange = onNumberRowToggle
                )

                HorizontalDivider(color = LuxuryBento.Divider, thickness = 0.75.dp)

                LuxuryMicroLabel("KEY HEIGHT")
                LuxurySegmentedPicker(
                    items = KeyboardHeightPreset.entries,
                    selected = heightPreset,
                    labelOf = { if (it == KeyboardHeightPreset.EXTRA_TALL) "X-Tall" else it.displayName },
                    onSelect = onHeightPresetSelect
                )

                LuxuryMicroLabel("ONE-HANDED OFFSET")
                LuxurySegmentedPicker(
                    items = OneHandedMode.entries,
                    selected = oneHandedMode,
                    labelOf = { it.displayName },
                    onSelect = onOneHandedSelect
                )

                HorizontalDivider(color = LuxuryBento.Divider, thickness = 0.75.dp)

                LuxuryToggleRow(
                    title = "Smart Punctuation",
                    subtitle = "Auto-close brackets & space cleanup",
                    checked = smartFormattingEnabled,
                    onCheckedChange = onSmartFormattingToggle
                )
            }
        }
    }
}

private fun themeBadgeLabel(theme: KeyboardTheme): String = when (theme) {
    KeyboardTheme.DYNAMIC_MATERIAL_YOU -> "DYNAMIC"
    KeyboardTheme.LIQUID_GLASS -> "LIQUID"
    KeyboardTheme.MATERIAL_OBSIDIAN -> "OBSIDIAN"
    KeyboardTheme.AMOLED_BLACK -> "AMOLED"
    KeyboardTheme.MINIMAL_BORDERLESS -> "MINIMAL"
}

// ============================================================================
// MODELS TAB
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
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "storage_bar") {
            LuxuryBentoSection(
                title = "On-Device Vault",
                badge = "${modelsUi.totalMb} MB · ${modelsUi.installedCount} PACKS"
            ) {
                val total = max(1L, modelsUi.totalMb).toFloat()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(LuxuryBento.Recessed)
                        .padding(1.5.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (modelsUi.llmMb > 0) Box(Modifier.weight((modelsUi.llmMb / total).coerceAtLeast(0.05f)).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(LuxuryBento.Champagne))
                    if (modelsUi.sttMb > 0) Box(Modifier.weight((modelsUi.sttMb / total).coerceAtLeast(0.05f)).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(LuxuryBento.Platinum.copy(alpha = 0.65f)))
                    if (modelsUi.ttsMb > 0) Box(Modifier.weight((modelsUi.ttsMb / total).coerceAtLeast(0.03f)).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(LuxuryBento.GraphiteMuted))
                    if (modelsUi.totalMb == 0L) Box(Modifier.fillMaxSize().clip(RoundedCornerShape(999.dp)).background(LuxuryBento.Elevated))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    VaultLegend("Text AI ${modelsUi.llmMb} MB", LuxuryBento.Champagne)
                    VaultLegend("Voice ${modelsUi.sttMb} MB", LuxuryBento.Platinum.copy(alpha = 0.65f))
                    VaultLegend("TTS ${modelsUi.ttsMb} MB", LuxuryBento.GraphiteMuted)
                }
            }
        }

        if (importStatus.isNotEmpty()) {
            item(key = "import_status") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = LuxuryBento.Elevated,
                    border = BorderStroke(0.85.dp, Color(0x30FFFFFF)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = importStatus,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        fontSize = 12.sp,
                        color = LuxuryBento.Champagne
                    )
                }
            }
        }

        item(key = "llm") {
            LuxuryBentoSection(title = "Text AI Models (GGUF)", badge = "LLAMA.CPP") {
                LuxurySegmentedPicker(
                    items = LlmProfile.entries,
                    selected = selectedProfile,
                    labelOf = { if (it == LlmProfile.FAST_1_2B) "Fast 1.2B" else "Quality 1.7B" },
                    onSelect = onSelectProfile
                )
                LlmProfile.entries.forEach { profile ->
                    val status = modelsUi.statuses[profile.id]
                    val subtitle = if (status?.installed == true) "Installed • ${status.sizeMb} MB" else "Not imported"
                    LuxuryPackRow(
                        title = profile.displayName,
                        spec = if (profile == LlmProfile.FAST_1_2B) "LFM2.5 · Q4_K_M" else "Qwen 3 · Q4_K_M",
                        subtitle = subtitle,
                        installed = status?.installed == true,
                        onImport = { onImportLlm(profile) },
                        onDelete = { onDeletePack(profile.id) }
                    )
                }
            }
        }

        item(key = "stt") {
            LuxuryBentoSection(title = "Voice Input (STT)", badge = "TINYASR + VAD") {
                STT_PACK_SPECS.forEach { spec ->
                    val status = modelsUi.statuses[spec.id]
                    val subtitle = if (status?.installed == true) {
                        if (status.sizeMb > 0) "Installed • ${status.sizeMb} MB" else "Installed"
                    } else {
                        "Not imported"
                    }
                    LuxuryPackRow(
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
            LuxuryBentoSection(title = "Read Aloud (TTS)", badge = "NEURAL") {
                LuxuryMicroLabel("ACTIVE VOICE")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TtsVoiceCatalog.voices.forEach { profile ->
                        LuxuryOptionChip(
                            label = profile.shortLabel,
                            selected = profile.id.equals(selectedVoice, ignoreCase = true),
                            onClick = { onSelectVoice(profile.id) }
                        )
                    }
                }
                HorizontalDivider(color = LuxuryBento.Divider, thickness = 0.75.dp)
                LuxuryToggleRow(
                    title = "Replay Audio Cache",
                    subtitle = "Off = zero-disk stream; On = 25 MB TTL cache",
                    checked = replayCacheEnabled,
                    onCheckedChange = onReplayCacheToggle
                )
                TTS_PACK_SPECS.forEach { spec ->
                    val status = modelsUi.statuses[spec.id]
                    LuxuryPackRow(
                        title = spec.label,
                        spec = spec.spec,
                        subtitle = if (status?.installed == true) "Installed" else "Not imported",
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
private fun VaultLegend(label: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(tint))
        Text(label, fontSize = 11.sp, color = LuxuryBento.TextSecondary)
    }
}

// ============================================================================
// WORDS TAB — SNIPPETS & COLLAPSIBLE DICTIONARY DROPDOWN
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
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "counters") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LuxuryStatTile("Snippets", snippets.size.toString(), LuxuryBento.TextSecondary, Modifier.weight(1f))
                LuxuryStatTile("Words", ngramSnapshot.unigrams.size.toString(), LuxuryBento.TextSecondary, Modifier.weight(1f))
                LuxuryStatTile("Calibrated", touchOffsets.size.toString(), LuxuryBento.TextSecondary, Modifier.weight(1f))
            }
        }

        item(key = "snippet_add") {
            LuxuryBentoSection(title = "Slash Snippets", badge = "AES-256") {
                Text(
                    "Type a /trigger to expand encrypted snippets in one tap.",
                    fontSize = 12.sp,
                    color = LuxuryBento.TextSecondary
                )
                OutlinedTextField(
                    value = newTrigger,
                    onValueChange = { newTrigger = it },
                    label = { Text("Trigger (e.g. /mail)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = luxuryFieldColors()
                )
                OutlinedTextField(
                    value = newExpansion,
                    onValueChange = { newExpansion = it },
                    label = { Text("Expanded text") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = luxuryFieldColors()
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptics.tap(view)
                            onSaveSnippet(newTrigger, newExpansion) {
                                newTrigger = ""
                                newExpansion = ""
                            }
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = LuxuryBento.Champagne
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Save Snippet",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = LuxuryBento.ObsidianInk
                        )
                    }
                }
            }
        }

        items(snippets, key = { "snip_${it.trigger}" }) { snip ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(LuxuryBento.CardBrush)
                    .drawBehind {
                        drawRoundRect(
                            brush = LuxuryBento.SubtleBorder,
                            cornerRadius = CornerRadius(16.dp.toPx()),
                            style = Stroke(0.75.dp.toPx())
                        )
                    }
                    .padding(horizontal = 14.dp, vertical = 11.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = LuxuryBento.Elevated,
                            border = BorderStroke(0.75.dp, Color(0x28FFFFFF))
                        ) {
                            Text(
                                text = snip.trigger,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = LuxuryBento.Champagne,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = snip.expansion,
                            fontSize = 13.sp,
                            color = LuxuryBento.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Del",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = LuxuryBento.RoseRed,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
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
            LuxuryBentoSection(title = "Personal Dictionary", badge = "${ngramSnapshot.bigrams.size} PAIRS") {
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
                        shape = RoundedCornerShape(12.dp),
                        colors = luxuryFieldColors()
                    )
                    Surface(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptics.tap(view)
                                onAddWord(newWord) { newWord = "" }
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = LuxuryBento.Champagne
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp)) {
                            Text("Add", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = LuxuryBento.ObsidianInk)
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptics.tap(view)
                            wordsDropdownExpanded = !wordsDropdownExpanded
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = LuxuryBento.Recessed,
                    border = BorderStroke(0.85.dp, LuxuryBento.SubtleBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Learned Words (${ngramSnapshot.unigrams.size})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = LuxuryBento.TextPrimary
                        )
                        Text(
                            text = if (wordsDropdownExpanded) "▲" else "▼",
                            fontSize = 11.sp,
                            color = LuxuryBento.TextSecondary
                        )
                    }
                }

                AnimatedVisibility(visible = wordsDropdownExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (topWords.isEmpty()) {
                            Text("No learned words yet.", fontSize = 12.sp, color = LuxuryBento.TextMuted)
                        } else {
                            topWords.forEach { (word, count) ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = LuxuryBento.Recessed,
                                    border = BorderStroke(0.75.dp, Color(0x16FFFFFF))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("$word ($count×)", fontSize = 13.sp, color = LuxuryBento.TextPrimary)
                                        Text(
                                            text = "Remove",
                                            fontSize = 12.sp,
                                            color = LuxuryBento.TextSecondary,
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
                                    text = "Clear Learned Words",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = LuxuryBento.RoseRed,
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
            LuxuryBentoSection(title = "Adaptive Touch Calibration", badge = "ADAPTIVE") {
                Text(
                    if (touchOffsets.isEmpty()) "No per-key drift learned yet."
                    else "${touchOffsets.size} key offsets calibrated from corrections.",
                    fontSize = 12.sp,
                    color = LuxuryBento.TextSecondary
                )
                topDrifts.forEach { (key, delta) ->
                    Text(
                        "Key '${key.uppercase()}': dx=${"%+.2f".format(delta.first)}dp  dy=${"%+.2f".format(delta.second)}dp",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = LuxuryBento.Platinum
                    )
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptics.tap(view)
                            onResetCalibration()
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = LuxuryBento.Elevated,
                    border = BorderStroke(0.85.dp, LuxuryBento.SpecularBorder)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("Reset Calibration", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = LuxuryBento.TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun LuxuryStatTile(label: String, value: String, accent: Color, modifier: Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(LuxuryBento.CardBrush)
            .drawBehind {
                drawRoundRect(
                    brush = LuxuryBento.SubtleBorder,
                    cornerRadius = CornerRadius(18.dp.toPx()),
                    style = Stroke(0.85.dp.toPx())
                )
            }
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, fontSize = 11.sp, color = accent, fontWeight = FontWeight.Medium)
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = LuxuryBento.TextPrimary)
        }
    }
}

// ============================================================================
// SYSTEM TAB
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
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "privacy") {
            LuxuryBentoSection(title = "Privacy Enclave", badge = "AES-256-GCM") {
                Text(
                    "Hardware Keystore encrypted store • Password & incognito fields excluded",
                    fontSize = 12.sp,
                    color = LuxuryBento.TextSecondary
                )
                historyUi.items.forEach { entry ->
                    HorizontalDivider(color = LuxuryBento.Divider, thickness = 0.75.dp)
                    LuxuryToggleRow(
                        title = "${entry.type.name} (${entry.count})",
                        subtitle = "Retains up to ${entry.type.maxRows} entries",
                        checked = entry.enabled,
                        onCheckedChange = { checked -> onToggleHistoryType(entry.type, checked) }
                    )
                }
                HorizontalDivider(color = LuxuryBento.Divider, thickness = 0.75.dp)
                LuxuryToggleRow(
                    title = "Personal N-gram Learning",
                    subtitle = "Learn typed words & phrases locally",
                    checked = historyUi.ngramEnabled,
                    onCheckedChange = onToggleNgramLearning
                )
                HorizontalDivider(color = LuxuryBento.Divider, thickness = 0.75.dp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptics.tap(view)
                                onPruneHistory()
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = LuxuryBento.Elevated,
                        border = BorderStroke(0.85.dp, LuxuryBento.SpecularBorder)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Prune Expired", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = LuxuryBento.TextPrimary)
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptics.tap(view)
                                onPanicWipe()
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = LuxuryBento.RoseBg,
                        border = BorderStroke(0.85.dp, LuxuryBento.RoseRed.copy(alpha = 0.45f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Panic Wipe", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = LuxuryBento.RoseRed)
                        }
                    }
                }
            }
        }

        item(key = "diagnostics") {
            LuxuryBentoSection(title = "Runtime & Diagnostics", badge = "ARM64 C++17") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LuxuryBento.Recessed,
                    border = BorderStroke(0.75.dp, Color(0x18FFFFFF)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(modelsUi.nativeStatus, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = LuxuryBento.Emerald)
                        Text(
                            "Models: ${modelsUi.installedCount} packs (${modelsUi.totalMb} MB) • TTS cache: ${modelsUi.cacheBytes} B",
                            fontSize = 11.sp,
                            color = LuxuryBento.TextSecondary
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptics.tap(view)
                                onClearTtsCache()
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = LuxuryBento.Elevated,
                        border = BorderStroke(0.85.dp, LuxuryBento.SpecularBorder)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Clear TTS Cache", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = LuxuryBento.TextPrimary)
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptics.tap(view)
                                onVerifySha()
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = LuxuryBento.Elevated,
                        border = BorderStroke(0.85.dp, LuxuryBento.SpecularBorder)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Verify SHA-256", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = LuxuryBento.TextPrimary)
                        }
                    }
                }
                if (shaStatus.isNotEmpty()) {
                    Text(shaStatus, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = LuxuryBento.Platinum)
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !isBenchmarking) {
                            haptics.tap(view)
                            onRunBenchmarks()
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isBenchmarking) LuxuryBento.Elevated else LuxuryBento.Champagne
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (isBenchmarking) "Benchmarking..." else "Run On-Device Benchmarks",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isBenchmarking) LuxuryBento.TextMuted else LuxuryBento.ObsidianInk
                        )
                    }
                }
                if (benchmarkReport.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = LuxuryBento.Recessed,
                        border = BorderStroke(0.75.dp, Color(0x18FFFFFF)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = benchmarkReport,
                            modifier = Modifier.padding(12.dp),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = LuxuryBento.TextPrimary
                        )
                    }
                }
            }
        }
    }
}

// ============================================================================
// DARK LUXURY REUSABLE COMPONENTS
// ============================================================================

@Composable
private fun LuxuryCompactBentoTile(
    title: String,
    value: String,
    meta: String,
    accent: Color,
    modifier: Modifier = Modifier,
    bottomMeter: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(LuxuryBento.CardBrush)
            .drawBehind {
                drawRoundRect(
                    brush = LuxuryBento.SubtleBorder,
                    cornerRadius = CornerRadius(18.dp.toPx()),
                    style = Stroke(0.85.dp.toPx())
                )
            }
            .padding(horizontal = 13.dp, vertical = 10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontSize = 11.sp, color = accent, fontWeight = FontWeight.Medium)
                Text(meta, fontSize = 10.sp, color = LuxuryBento.TextMuted, maxLines = 1)
            }
            Text(
                text = value,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = LuxuryBento.TextPrimary,
                maxLines = 1
            )
            bottomMeter()
        }
    }
}

@Composable
private fun LuxuryBentoSection(
    title: String,
    badge: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(LuxuryBento.CardBrush)
            .drawBehind {
                drawRoundRect(
                    brush = LuxuryBento.SpecularBorder,
                    cornerRadius = CornerRadius(22.dp.toPx()),
                    style = Stroke(0.85.dp.toPx())
                )
            }
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LuxuryBento.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = LuxuryBento.Recessed,
                    border = BorderStroke(0.75.dp, Color(0x1EFFFFFF))
                ) {
                    Text(
                        text = badge,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        color = LuxuryBento.TextSecondary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun LuxuryMicroLabel(text: String) {
    Text(
        text = text,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.7.sp,
        color = LuxuryBento.TextMuted
    )
}

@Composable
private fun LuxuryOptionChip(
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
            .clip(RoundedCornerShape(11.dp))
            .clickable {
                haptics.tap(view)
                onClick()
            },
        shape = RoundedCornerShape(11.dp),
        color = if (selected) LuxuryBento.Champagne else LuxuryBento.Recessed,
        border = if (selected) null else BorderStroke(0.85.dp, LuxuryBento.SubtleBorder)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) LuxuryBento.ObsidianInk else LuxuryBento.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun <T> LuxurySegmentedPicker(
    items: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit
) {
    val view = LocalView.current
    val haptics = LocalTeFeedback.current
    val selectedIndex = items.indexOf(selected).coerceAtLeast(0)
    Surface(
        shape = RoundedCornerShape(13.dp),
        color = LuxuryBento.Recessed,
        border = BorderStroke(0.85.dp, LuxuryBento.SubtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp)
        ) {
            val segWidth = maxWidth / items.size.coerceAtLeast(1)
            val offsetX by animateDpAsState(
                targetValue = segWidth * selectedIndex,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMedium),
                label = "luxSegSlide"
            )
            Surface(
                modifier = Modifier
                    .offset(x = offsetX)
                    .width(segWidth)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(10.dp),
                color = LuxuryBento.Elevated,
                border = BorderStroke(0.85.dp, LuxuryBento.SpecularBorder)
            ) {}

            Row(modifier = Modifier.fillMaxSize()) {
                items.forEach { item ->
                    val isSelected = item == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    haptics.tap(view)
                                    onSelect(item)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = labelOf(item),
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) LuxuryBento.Champagne else LuxuryBento.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LuxurySpatialSlider(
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
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = LuxuryBento.TextPrimary)
            Text("${(localVal * 100f).roundToInt()}%", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = LuxuryBento.Champagne)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(LuxuryBento.Recessed)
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
                        brush = LuxuryBento.SubtleBorder,
                        cornerRadius = CornerRadius(13.dp.toPx()),
                        style = Stroke(0.85.dp.toPx())
                    )
                    val fillW = (size.width * localVal).coerceIn(0f, size.width)
                    if (fillW > 2f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(listOf(LuxuryBento.GraphiteMuted, LuxuryBento.Champagne)),
                            topLeft = Offset.Zero,
                            size = Size(fillW.coerceAtLeast(13.dp.toPx()), size.height),
                            cornerRadius = CornerRadius(13.dp.toPx())
                        )
                    }
                    val knobX = (fillW - 8.dp.toPx()).coerceIn(6.dp.toPx(), size.width - 11.dp.toPx())
                    drawRoundRect(
                        color = if (localVal > 0.08f) LuxuryBento.ObsidianInk else LuxuryBento.Champagne,
                        topLeft = Offset(knobX, 7.dp.toPx()),
                        size = Size(5.dp.toPx(), size.height - 14.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx())
                    )
                }
        )
    }
}

@Composable
private fun LuxuryToggleRow(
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
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = LuxuryBento.TextPrimary)
            Text(subtitle, fontSize = 12.sp, color = LuxuryBento.TextSecondary)
        }
        LuxurySwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun LuxurySwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val view = LocalView.current
    val haptics = LocalTeFeedback.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) LuxuryBento.Champagne else LuxuryBento.Recessed,
        label = "luxTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 23.dp else 3.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
        label = "luxThumb"
    )
    Surface(
        modifier = Modifier
            .width(50.dp)
            .height(29.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable {
                val next = !checked
                haptics.toggle(view, next)
                onCheckedChange(next)
            },
        shape = RoundedCornerShape(999.dp),
        color = trackColor,
        border = BorderStroke(0.85.dp, if (checked) LuxuryBento.Champagne else Color(0x28FFFFFF))
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            Surface(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(23.dp),
                shape = CircleShape,
                color = if (checked) LuxuryBento.ObsidianInk else LuxuryBento.TextMuted
            ) {}
        }
    }
}

@Composable
private fun LuxuryPackRow(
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
        shape = RoundedCornerShape(14.dp),
        color = LuxuryBento.Recessed,
        border = BorderStroke(0.75.dp, Color(0x16FFFFFF)),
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
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = LuxuryBento.TextPrimary)
                Text(spec, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = LuxuryBento.TextMuted)
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = if (installed) LuxuryBento.Emerald else LuxuryBento.TextMuted
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    modifier = Modifier
                        .height(33.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            haptics.tap(view)
                            onImport()
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = if (installed) LuxuryBento.Elevated else LuxuryBento.Champagne,
                    border = if (installed) BorderStroke(0.75.dp, LuxuryBento.SpecularBorder) else null
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 11.dp)) {
                        Text(
                            text = if (installed) "Update" else "Import",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (installed) LuxuryBento.TextPrimary else LuxuryBento.ObsidianInk
                        )
                    }
                }
                if (installed) {
                    Surface(
                        modifier = Modifier
                            .height(33.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                haptics.tap(view)
                                onDelete()
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = LuxuryBento.RoseBg,
                        border = BorderStroke(0.75.dp, LuxuryBento.RoseRed.copy(alpha = 0.45f))
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                            Text(
                                text = "Del",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = LuxuryBento.RoseRed
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun luxuryFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = LuxuryBento.Champagne,
    unfocusedBorderColor = Color(0x22FFFFFF),
    focusedLabelColor = LuxuryBento.Champagne,
    unfocusedLabelColor = LuxuryBento.TextMuted,
    focusedTextColor = LuxuryBento.TextPrimary,
    unfocusedTextColor = LuxuryBento.TextPrimary,
    cursorColor = LuxuryBento.Champagne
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
