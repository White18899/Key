package com.localkey.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

private object LkColors {
    val Bg = Color(0xFF0B0D12)
    val NavBg = Color(0xFF10131C)
    val Card = Color(0xFF141821)
    val CardBorder = Color(0xFF232A38)
    val PillBg = Color(0xFF1B212E)
    val Accent = Color(0xFF90C2FF)
    val AccentOn = Color(0xFF08192E)
    val AccentContainer = Color(0xFF1A2A40)
    val TextPrimary = Color(0xFFF1F5FA)
    val TextMuted = Color(0xFF8C97AB)
    val Success = Color(0xFF7CE3A6)
    val SuccessBg = Color(0xFF13261C)
    val Danger = Color(0xFFF28B82)
    val DangerBg = Color(0xFF2A181A)
}

private enum class MainTab(val label: String) {
    HOME("Home"),
    MODELS("Models"),
    DICTIONARY("Words"),
    SETTINGS("Settings")
}

private data class PackSpec(
    val id: String,
    val label: String,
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
    val nativeStatus: String = "Checking...",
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
    PackSpec("tinyasr-en", "TinyASR English", ".tzf", false),
    PackSpec("tinyasr-hi", "TinyASR Hindi / Marathi", ".tzf", false),
    PackSpec("silero-vad", "Silero VAD", ".onnx", false),
    PackSpec("parakeet-tdt", "Parakeet TDT 0.6B", ".onnx", true),
    PackSpec("whisper-small", "Whisper Small", ".onnx", true)
)

private val TTS_PACK_SPECS = listOf(
    PackSpec("kokoro-en", "Kokoro-82M English", ".onnx", true),
    PackSpec("piper-hi", "Piper Hindi", ".onnx", true),
    PackSpec("vits-ja", "Japanese VITS", ".onnx", true)
)

private val LocalKeyDarkScheme = darkColorScheme(
    primary = LkColors.Accent,
    onPrimary = LkColors.AccentOn,
    primaryContainer = LkColors.AccentContainer,
    onPrimaryContainer = LkColors.TextPrimary,
    background = LkColors.Bg,
    onBackground = LkColors.TextPrimary,
    surface = LkColors.Card,
    onSurface = LkColors.TextPrimary,
    surfaceVariant = LkColors.PillBg,
    onSurfaceVariant = LkColors.TextMuted,
    outline = LkColors.CardBorder,
    error = LkColors.Danger,
    onError = Color(0xFF330C0E)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#0B0D12")),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#10131C"))
        )
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = LocalKeyDarkScheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = LkColors.Bg) {
                    LocalKeyMainApp()
                }
            }
        }
    }
}

@Composable
private fun LocalKeyMainApp() {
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

    // Synchronous lightweight prefs state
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

    // Async I/O state (never computed on main/UI thread)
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
            LlmProfile.entries.forEach { profile ->
                val ok = modelStore.isPackInstalled(profile.id, ".gguf")
                val mb = modelStore.readManifest(profile.id)?.files?.firstOrNull()?.sizeBytes?.div(1024L * 1024L) ?: 0L
                map[profile.id] = PackStatus(ok, mb)
            }
            STT_PACK_SPECS.forEach { spec ->
                val ok = modelStore.isPackInstalled(spec.id, spec.expectedExt)
                val mb = modelStore.readManifest(spec.id)?.files?.sumOf { it.sizeBytes }?.div(1024L * 1024L) ?: 0L
                map[spec.id] = PackStatus(ok, mb)
            }
            TTS_PACK_SPECS.forEach { spec ->
                val ok = modelStore.isPackInstalled(spec.id, spec.expectedExt)
                val mb = modelStore.readManifest(spec.id)?.files?.sumOf { it.sizeBytes }?.div(1024L * 1024L) ?: 0L
                map[spec.id] = PackStatus(ok, mb)
            }
            ModelsUiSnapshot(
                statuses = map,
                installedCount = modelStore.listInstalledPacks().size,
                totalMb = modelStore.totalInstalledBytes() / (1024L * 1024L),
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
                glassPhotoStatus = "Saved"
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

    Scaffold(
        containerColor = LkColors.Bg,
        topBar = {
            LocalKeyTopBar(installedCount = modelsUi.installedCount, totalMb = modelsUi.totalMb)
        },
        bottomBar = {
            NavigationBar(
                containerColor = LkColors.NavBg,
                tonalElevation = 0.dp
            ) {
                MainTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { activeTab = tab },
                        icon = { TabVectorIcon(tab = tab, tint = if (selected) LkColors.Accent else LkColors.TextMuted) },
                        label = {
                            Text(
                                text = tab.label,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = LkColors.Accent,
                            selectedTextColor = LkColors.Accent,
                            unselectedIconColor = LkColors.TextMuted,
                            unselectedTextColor = LkColors.TextMuted,
                            indicatorColor = LkColors.AccentContainer
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)

        when (activeTab) {
            MainTab.HOME -> HomeTabContent(
                modifier = modifier,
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
                modifier = modifier,
                selectedProfile = selectedProfile,
                selectedVoice = selectedVoice,
                replayCacheEnabled = replayCacheEnabled,
                statuses = modelsUi.statuses,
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
                modifier = modifier,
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
                modifier = modifier,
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
                        shaStatus = "Verifying..."
                        shaStatus = withContext(Dispatchers.IO) {
                            val packs = modelStore.listInstalledPacks()
                            if (packs.isEmpty()) {
                                "No imported packs to verify."
                            } else {
                                packs.joinToString("\n") { pack ->
                                    val ok = modelStore.verifyPackSha256(pack.id)
                                    "${pack.id}: ${if (ok) "SHA-256 OK" else "FAILED"}"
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
}

@Composable
private fun LocalKeyTopBar(installedCount: Int, totalMb: Long) {
    Column(
        modifier = Modifier
            .background(LkColors.Bg)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LocalKeyLogo(size = 38.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "LocalKey",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = LkColors.TextPrimary
                    )
                    Text(
                        text = if (installedCount > 0) "$installedCount packs • $totalMb MB local" else "Private offline keyboard",
                        fontSize = 12.sp,
                        color = LkColors.TextMuted
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = LkColors.SuccessBg,
                border = BorderStroke(1.dp, LkColors.Success.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(LkColors.Success)
                    )
                    Text(
                        text = "Offline",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = LkColors.Success
                    )
                }
            }
        }
        HorizontalDivider(color = LkColors.CardBorder.copy(alpha = 0.55f), thickness = 1.dp)
    }
}

@Composable
private fun LocalKeyLogo(size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val pad = w * 0.06f

        // Keycap card fill
        drawRoundRect(
            color = Color(0xFF141D2E),
            topLeft = Offset(pad, pad),
            size = Size(w - pad * 2, h - pad * 2),
            cornerRadius = CornerRadius(w * 0.26f, w * 0.26f)
        )
        // Outer luminous rim
        drawRoundRect(
            color = LkColors.Accent,
            topLeft = Offset(pad, pad),
            size = Size(w - pad * 2, h - pad * 2),
            cornerRadius = CornerRadius(w * 0.26f, w * 0.26f),
            style = Stroke(width = w * 0.055f)
        )
        // Clean 'L' stroke
        val glyph = Path().apply {
            moveTo(w * 0.34f, h * 0.31f)
            lineTo(w * 0.34f, h * 0.64f)
            lineTo(w * 0.58f, h * 0.64f)
        }
        drawPath(
            path = glyph,
            color = LkColors.TextPrimary,
            style = Stroke(
                width = w * 0.085f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
        // Tiny 4-point spark top-right
        val sx = w * 0.68f
        val sy = h * 0.36f
        val sr = w * 0.11f
        val srIn = sr * 0.30f
        val spark = Path().apply {
            moveTo(sx, sy - sr)
            lineTo(sx + srIn, sy - srIn)
            lineTo(sx + sr, sy)
            lineTo(sx + srIn, sy + srIn)
            lineTo(sx, sy + sr)
            lineTo(sx - srIn, sy + srIn)
            lineTo(sx - sr, sy)
            lineTo(sx - srIn, sy - srIn)
            close()
        }
        drawPath(path = spark, color = LkColors.Accent)
    }
}

@Composable
private fun TabVectorIcon(tab: MainTab, tint: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (tab) {
            MainTab.HOME -> {
                val p = Path().apply {
                    moveTo(w * 0.16f, h * 0.48f)
                    lineTo(w * 0.50f, h * 0.18f)
                    lineTo(w * 0.84f, h * 0.48f)
                    moveTo(w * 0.25f, h * 0.44f)
                    lineTo(w * 0.25f, h * 0.82f)
                    lineTo(w * 0.75f, h * 0.82f)
                    lineTo(w * 0.75f, h * 0.44f)
                }
                drawPath(p, color = tint, style = stroke)
            }
            MainTab.MODELS -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.18f, h * 0.18f),
                    size = Size(w * 0.27f, h * 0.27f),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                    style = stroke
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.55f, h * 0.18f),
                    size = Size(w * 0.27f, h * 0.27f),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                    style = stroke
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.18f, h * 0.55f),
                    size = Size(w * 0.27f, h * 0.27f),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                    style = stroke
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.55f, h * 0.55f),
                    size = Size(w * 0.27f, h * 0.27f),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                    style = stroke
                )
            }
            MainTab.DICTIONARY -> {
                val book = Path().apply {
                    moveTo(w * 0.20f, h * 0.24f)
                    lineTo(w * 0.50f, h * 0.28f)
                    lineTo(w * 0.80f, h * 0.24f)
                    lineTo(w * 0.80f, h * 0.76f)
                    lineTo(w * 0.50f, h * 0.80f)
                    lineTo(w * 0.20f, h * 0.76f)
                    close()
                    moveTo(w * 0.50f, h * 0.28f)
                    lineTo(w * 0.50f, h * 0.80f)
                }
                drawPath(book, color = tint, style = stroke)
            }
            MainTab.SETTINGS -> {
                drawLine(tint, Offset(w * 0.16f, h * 0.34f), Offset(w * 0.84f, h * 0.34f), strokeWidth = w * 0.095f, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.16f, h * 0.66f), Offset(w * 0.84f, h * 0.66f), strokeWidth = w * 0.095f, cap = StrokeCap.Round)
                drawCircle(color = LkColors.NavBg, radius = w * 0.11f, center = Offset(w * 0.38f, h * 0.34f))
                drawCircle(color = tint, radius = w * 0.11f, center = Offset(w * 0.38f, h * 0.34f), style = stroke)
                drawCircle(color = LkColors.NavBg, radius = w * 0.11f, center = Offset(w * 0.64f, h * 0.66f))
                drawCircle(color = tint, radius = w * 0.11f, center = Offset(w * 0.64f, h * 0.66f), style = stroke)
            }
        }
    }
}

@Composable
private fun HomeTabContent(
    modifier: Modifier,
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
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "setup") {
            MinimalCard(title = "Keyboard Setup") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PrimaryPillButton(
                        label = "Enable in Settings",
                        onClick = onEnableSettings,
                        modifier = Modifier.weight(1f)
                    )
                    TonalPillButton(
                        label = "Switch Keyboard",
                        onClick = onSwitchKeyboard,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item(key = "appearance") {
            MinimalCard(title = "Appearance") {
                FieldLabel("Theme")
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
                                    KeyboardTheme.MINIMAL_BORDERLESS -> "Borderless"
                                }
                                SelectableChip(
                                    label = label,
                                    selected = selectedTheme == theme,
                                    onClick = { onSelectTheme(theme) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowItems.size < 3) {
                                repeat(3 - rowItems.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                if (selectedTheme == KeyboardTheme.LIQUID_GLASS) {
                    Spacer(Modifier.height(4.dp))
                    FieldLabel("Glass Backdrop")
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val rows = GlassBackdropMode.entries.chunked(2)
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { mode ->
                                    SelectableChip(
                                        label = when (mode) {
                                            GlassBackdropMode.CRYSTAL_BOTANICAL -> "Botanical"
                                            GlassBackdropMode.PRISM_AURORA -> "Aurora"
                                            GlassBackdropMode.CUSTOM_PHOTO -> "Custom Photo"
                                            GlassBackdropMode.LIVE_APP_BLUR -> "Live Blur"
                                        },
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
                        TonalPillButton(
                            label = if (customPhotoExists) "Change Photo" else "Choose Photo",
                            onClick = onChooseGlassPhoto
                        )
                        if (glassPhotoStatus.isNotEmpty()) {
                            Text(glassPhotoStatus, fontSize = 12.sp, color = LkColors.TextMuted)
                        }
                    }

                    OpacitySliderControl(
                        initialOpacity = glassOpacity,
                        onOpacityCommit = onOpacityChange
                    )

                    SettingToggleRow(
                        title = "Glass Blur",
                        subtitle = if (glassBlurEnabled) "Frosted blur behind keys" else "Clear refraction only",
                        checked = glassBlurEnabled,
                        onCheckedChange = onBlurToggle
                    )
                }
            }
        }

        item(key = "layout") {
            MinimalCard(title = "Layout & Typing") {
                SettingToggleRow(
                    title = "Number Row",
                    subtitle = "Show 1–0 above top row",
                    checked = numberRowEnabled,
                    onCheckedChange = onNumberRowToggle
                )

                FieldLabel("Key Height")
                ChipGridRow(
                    items = KeyboardHeightPreset.entries,
                    selected = heightPreset,
                    labelOf = {
                        if (it == KeyboardHeightPreset.EXTRA_TALL) "X-Tall" else it.displayName
                    },
                    onSelect = onHeightPresetSelect
                )

                FieldLabel("One-Handed")
                ChipGridRow(
                    items = OneHandedMode.entries,
                    selected = oneHandedMode,
                    labelOf = { it.displayName },
                    onSelect = onOneHandedSelect
                )

                SettingToggleRow(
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
private fun OpacitySliderControl(
    initialOpacity: Float,
    onOpacityCommit: (Float) -> Unit
) {
    var localVal by remember(initialOpacity) { mutableFloatStateOf(initialOpacity) }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Backdrop Opacity", fontSize = 13.sp, color = LkColors.TextPrimary)
            Text("${(localVal * 100f).roundToInt()}%", fontSize = 13.sp, color = LkColors.Accent, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = localVal,
            onValueChange = { next ->
                localVal = next
                onOpacityCommit(next)
            },
            valueRange = 0.0f..1.0f,
            colors = SliderDefaults.colors(
                thumbColor = LkColors.Accent,
                activeTrackColor = LkColors.Accent,
                inactiveTrackColor = LkColors.PillBg
            )
        )
    }
}

@Composable
private fun ModelsTabContent(
    modifier: Modifier,
    selectedProfile: LlmProfile,
    selectedVoice: String,
    replayCacheEnabled: Boolean,
    statuses: Map<String, PackStatus>,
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
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (importStatus.isNotEmpty()) {
            item(key = "import_status") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = LkColors.AccentContainer,
                    border = BorderStroke(1.dp, LkColors.Accent.copy(alpha = 0.3f))
                ) {
                    Text(
                        text = importStatus,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        fontSize = 12.sp,
                        color = LkColors.TextPrimary
                    )
                }
            }
        }

        item(key = "llm") {
            MinimalCard(title = "Text AI Models (GGUF)") {
                ChipGridRow(
                    items = LlmProfile.entries,
                    selected = selectedProfile,
                    labelOf = { if (it == LlmProfile.FAST_1_2B) "Fast 1.2B" else "Quality 1.7B" },
                    onSelect = onSelectProfile
                )
                Spacer(Modifier.height(4.dp))
                LlmProfile.entries.forEach { profile ->
                    val status = statuses[profile.id]
                    val subtitle = if (status?.installed == true) "Installed • ${status.sizeMb} MB" else "Not imported"
                    PackActionRow(
                        title = profile.displayName,
                        subtitle = subtitle,
                        installed = status?.installed == true,
                        onImport = { onImportLlm(profile) },
                        onDelete = { onDeletePack(profile.id) }
                    )
                }
            }
        }

        item(key = "stt") {
            MinimalCard(title = "Voice Input (TinyASR / Parakeet / Whisper)") {
                STT_PACK_SPECS.forEach { spec ->
                    val status = statuses[spec.id]
                    val subtitle = if (status?.installed == true) {
                        if (status.sizeMb > 0) "Installed • ${status.sizeMb} MB" else "Installed"
                    } else {
                        "Not imported"
                    }
                    PackActionRow(
                        title = spec.label,
                        subtitle = subtitle,
                        installed = status?.installed == true,
                        onImport = { onImportStt(spec) },
                        onDelete = { onDeletePack(spec.id) }
                    )
                }
            }
        }

        item(key = "tts") {
            MinimalCard(title = "Read Aloud (TTS)") {
                FieldLabel("Active Voice")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TtsVoiceCatalog.voices.forEach { profile ->
                        SelectableChip(
                            label = profile.shortLabel,
                            selected = profile.id.equals(selectedVoice, ignoreCase = true),
                            onClick = { onSelectVoice(profile.id) }
                        )
                    }
                }
                SettingToggleRow(
                    title = "Replay Audio Cache",
                    subtitle = "Off = zero-disk stream; On = 25 MB TTL cache",
                    checked = replayCacheEnabled,
                    onCheckedChange = onReplayCacheToggle
                )
                TTS_PACK_SPECS.forEach { spec ->
                    val status = statuses[spec.id]
                    PackActionRow(
                        title = spec.label,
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
private fun DictionaryTabContent(
    modifier: Modifier,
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
    var newTrigger by remember { mutableStateOf("") }
    var newExpansion by remember { mutableStateOf("") }
    var newWord by remember { mutableStateOf("") }

    val topWords = remember(ngramSnapshot) {
        ngramSnapshot.unigrams.entries.sortedByDescending { it.value }.take(25)
    }
    val topDrifts = remember(touchOffsets) {
        touchOffsets.entries
            .sortedByDescending { hypot(it.value.first.toDouble(), it.value.second.toDouble()) }
            .take(8)
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "snippet_add") {
            MinimalCard(title = "Slash Snippets") {
                Text(
                    "Type a /trigger to expand saved text in one tap.",
                    fontSize = 12.sp,
                    color = LkColors.TextMuted
                )
                OutlinedTextField(
                    value = newTrigger,
                    onValueChange = { newTrigger = it },
                    label = { Text("Trigger (e.g. /mail)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = lkFieldColors()
                )
                OutlinedTextField(
                    value = newExpansion,
                    onValueChange = { newExpansion = it },
                    label = { Text("Expanded text") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    colors = lkFieldColors()
                )
                PrimaryPillButton(
                    label = "Save Snippet",
                    onClick = {
                        onSaveSnippet(newTrigger, newExpansion) {
                            newTrigger = ""
                            newExpansion = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        items(snippets, key = { "snip_${it.trigger}" }) { snip ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = LkColors.Card,
                border = BorderStroke(1.dp, LkColors.CardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(snip.trigger, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = LkColors.Accent)
                        Text(snip.expansion, fontSize = 12.sp, color = LkColors.TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(onClick = { onDeleteSnippet(snip.trigger) }) {
                        Text("Remove", color = LkColors.Danger, fontSize = 12.sp)
                    }
                }
            }
        }

        item(key = "dict_header") {
            MinimalCard(title = "Personal Dictionary") {
                Text(
                    "${ngramSnapshot.unigrams.size} learned words • ${ngramSnapshot.bigrams.size} phrase pairs",
                    fontSize = 12.sp,
                    color = LkColors.TextMuted
                )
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
                        colors = lkFieldColors()
                    )
                    PrimaryPillButton(
                        label = "Add",
                        onClick = { onAddWord(newWord) { newWord = "" } }
                    )
                }
                if (topWords.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onClearDictionary) {
                            Text("Clear Learned Words", color = LkColors.Danger, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        items(topWords, key = { "word_${it.key}" }) { (word, count) ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = LkColors.Card,
                border = BorderStroke(1.dp, LkColors.CardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("$word ($count×)", fontSize = 13.sp, color = LkColors.TextPrimary)
                    TextButton(onClick = { onRemoveWord(word) }) {
                        Text("Remove", color = LkColors.TextMuted, fontSize = 12.sp)
                    }
                }
            }
        }

        item(key = "touch_calibration") {
            MinimalCard(title = "Adaptive Touch Calibration") {
                Text(
                    if (touchOffsets.isEmpty()) "No per-key drift learned yet."
                    else "${touchOffsets.size} key offsets calibrated from neighbor corrections.",
                    fontSize = 12.sp,
                    color = LkColors.TextMuted
                )
                topDrifts.forEach { (key, delta) ->
                    Text(
                        "Key '$key': dx=${"%+.2f".format(delta.first)}dp, dy=${"%+.2f".format(delta.second)}dp",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = LkColors.TextMuted
                    )
                }
                TonalPillButton(
                    label = "Reset Calibration",
                    onClick = onResetCalibration,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun SettingsTabContent(
    modifier: Modifier,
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
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "history_privacy") {
            MinimalCard(title = "Privacy & Encrypted History") {
                Text(
                    "AES-256-GCM local store • Password & incognito fields excluded",
                    fontSize = 12.sp,
                    color = LkColors.TextMuted
                )
                historyUi.items.forEach { entry ->
                    SettingToggleRow(
                        title = "${entry.type.name} (${entry.count})",
                        subtitle = "Retains up to ${entry.type.maxRows} entries",
                        checked = entry.enabled,
                        onCheckedChange = { checked -> onToggleHistoryType(entry.type, checked) }
                    )
                }
                SettingToggleRow(
                    title = "Personal N-gram Learning",
                    subtitle = "Learn typed words & phrases locally",
                    checked = historyUi.ngramEnabled,
                    onCheckedChange = onToggleNgramLearning
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TonalPillButton(
                        label = "Prune Expired",
                        onClick = onPruneHistory,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onPanicWipe,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LkColors.DangerBg,
                            contentColor = LkColors.Danger
                        ),
                        border = BorderStroke(1.dp, LkColors.Danger.copy(alpha = 0.35f))
                    ) {
                        Text("Panic Wipe", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        item(key = "diagnostics") {
            MinimalCard(title = "Diagnostics & Storage") {
                Text(modelsUi.nativeStatus, fontSize = 12.sp, color = LkColors.TextMuted)
                Text(
                    "Models: ${modelsUi.installedCount} packs (${modelsUi.totalMb} MB) • TTS cache: ${modelsUi.cacheBytes} B",
                    fontSize = 12.sp,
                    color = LkColors.TextMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TonalPillButton(
                        label = "Clear TTS Cache",
                        onClick = onClearTtsCache,
                        modifier = Modifier.weight(1f)
                    )
                    TonalPillButton(
                        label = "Verify SHA-256",
                        onClick = onVerifySha,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (shaStatus.isNotEmpty()) {
                    Text(
                        shaStatus,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = LkColors.Accent
                    )
                }
                PrimaryPillButton(
                    label = if (isBenchmarking) "Benchmarking..." else "Run On-Device Benchmarks",
                    enabled = !isBenchmarking,
                    onClick = onRunBenchmarks,
                    modifier = Modifier.fillMaxWidth()
                )
                if (benchmarkReport.isNotEmpty()) {
                    Text(
                        benchmarkReport,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = LkColors.TextMuted
                    )
                }
            }
        }
    }
}

// --- Clean Reusable Minimalist Primitives ---

@Composable
private fun MinimalCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = LkColors.Card,
        border = BorderStroke(1.dp, LkColors.CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = LkColors.TextPrimary
            )
            content()
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = LkColors.TextMuted
    )
}

@Composable
private fun <T> ChipGridRow(
    items: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { item ->
            SelectableChip(
                label = labelOf(item),
                selected = item == selected,
                onClick = { onSelect(item) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) LkColors.Accent else LkColors.PillBg,
        border = if (selected) null else BorderStroke(1.dp, LkColors.CardBorder)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (selected) LkColors.AccentOn else LkColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PrimaryPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(42.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = LkColors.Accent,
            contentColor = LkColors.AccentOn,
            disabledContainerColor = LkColors.PillBg,
            disabledContentColor = LkColors.TextMuted
        )
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TonalPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = LkColors.PillBg,
        border = BorderStroke(1.dp, LkColors.CardBorder)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = LkColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 14.sp, color = LkColors.TextPrimary)
            Text(subtitle, fontSize = 12.sp, color = LkColors.TextMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LkColors.AccentOn,
                checkedTrackColor = LkColors.Accent,
                uncheckedThumbColor = LkColors.TextMuted,
                uncheckedTrackColor = LkColors.PillBg,
                uncheckedBorderColor = LkColors.CardBorder
            )
        )
    }
}

@Composable
private fun PackActionRow(
    title: String,
    subtitle: String,
    installed: Boolean,
    onImport: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = LkColors.TextPrimary)
            Text(
                subtitle,
                fontSize = 11.sp,
                color = if (installed) LkColors.Success else LkColors.TextMuted
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                modifier = Modifier
                    .height(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onImport),
                shape = RoundedCornerShape(10.dp),
                color = LkColors.PillBg,
                border = BorderStroke(1.dp, LkColors.CardBorder)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                    Text(if (installed) "Update" else "Import", fontSize = 12.sp, color = LkColors.TextPrimary)
                }
            }
            if (installed) {
                Surface(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onDelete),
                    shape = RoundedCornerShape(10.dp),
                    color = LkColors.DangerBg,
                    border = BorderStroke(1.dp, LkColors.Danger.copy(alpha = 0.35f))
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                        Text("Del", fontSize = 12.sp, color = LkColors.Danger)
                    }
                }
            }
        }
    }
}

@Composable
private fun lkFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = LkColors.Accent,
    unfocusedBorderColor = LkColors.CardBorder,
    focusedLabelColor = LkColors.Accent,
    unfocusedLabelColor = LkColors.TextMuted,
    focusedTextColor = LkColors.TextPrimary,
    unfocusedTextColor = LkColors.TextPrimary,
    cursorColor = LkColors.Accent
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
