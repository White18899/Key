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
import androidx.compose.material3.Typography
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
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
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

@OptIn(ExperimentalTextApi::class)
private val LuxuryScriptFont = FontFamily(
    Font(resId = R.font.script_brand, weight = FontWeight.Normal)
)

@OptIn(ExperimentalTextApi::class)
private val LuxuryEditorialCursiveFont = FontFamily(
    Font(
        resId = R.font.cormorant_italic,
        weight = FontWeight.Medium,
        style = FontStyle.Italic,
        variationSettings = FontVariation.Settings(FontVariation.weight(520))
    ),
    Font(
        resId = R.font.cormorant_italic,
        weight = FontWeight.SemiBold,
        style = FontStyle.Italic,
        variationSettings = FontVariation.Settings(FontVariation.weight(620))
    ),
    Font(
        resId = R.font.cormorant_italic,
        weight = FontWeight.Bold,
        style = FontStyle.Italic,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    )
)

@OptIn(ExperimentalTextApi::class)
private val LuxurySansFont = FontFamily(
    Font(
        resId = R.font.sans_regular,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))
    ),
    Font(
        resId = R.font.sans_regular,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        resId = R.font.sans_regular,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))
    ),
    Font(
        resId = R.font.sans_regular,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    )
)

private val LuxuryTypography = Typography(
    displayLarge = TextStyle(fontFamily = LuxuryScriptFont),
    headlineMedium = TextStyle(fontFamily = LuxuryEditorialCursiveFont, fontStyle = FontStyle.Italic),
    titleLarge = TextStyle(fontFamily = LuxuryEditorialCursiveFont, fontStyle = FontStyle.Italic),
    titleMedium = TextStyle(fontFamily = LuxurySansFont, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontFamily = LuxurySansFont, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontFamily = LuxurySansFont, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontFamily = LuxurySansFont, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontFamily = LuxurySansFont, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontFamily = LuxurySansFont, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontFamily = LuxurySansFont, fontWeight = FontWeight.Medium)
)

private object LkType {
    private val noPad = PlatformTextStyle(includeFontPadding = false)

    val AppTitle = TextStyle(
        fontFamily = LuxuryScriptFont,
        fontSize = 31.sp,
        lineHeight = 35.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.25.sp
    )
    val AppSubtitle = TextStyle(
        fontFamily = LuxurySansFont,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.05.sp,
        fontFeatureSettings = "tnum",
        platformStyle = noPad
    )
    val CardHeading = TextStyle(
        fontFamily = LuxuryEditorialCursiveFont,
        fontStyle = FontStyle.Italic,
        fontSize = 21.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.15).sp,
        platformStyle = noPad
    )
    val Subheading = TextStyle(
        fontFamily = LuxurySansFont,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.15.sp,
        platformStyle = noPad
    )
    val StatHero = TextStyle(
        fontFamily = LuxurySansFont,
        fontSize = 18.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
        fontFeatureSettings = "tnum",
        platformStyle = noPad
    )
    val RowTitle = TextStyle(
        fontFamily = LuxurySansFont,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.15).sp,
        platformStyle = noPad
    )
    val RowSubtitle = TextStyle(
        fontFamily = LuxurySansFont,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.05).sp,
        fontFeatureSettings = "tnum",
        platformStyle = noPad
    )
    val ButtonLabel = TextStyle(
        fontFamily = LuxurySansFont,
        fontSize = 13.5.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.15).sp,
        platformStyle = noPad
    )
    val ChipLabel = TextStyle(
        fontFamily = LuxurySansFont,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        letterSpacing = (-0.1).sp,
        platformStyle = noPad
    )
    val PillBadge = TextStyle(
        fontFamily = LuxurySansFont,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.1.sp,
        fontFeatureSettings = "tnum",
        platformStyle = noPad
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
            MaterialTheme(
                colorScheme = LuxuryDarkScheme,
                typography = LuxuryTypography
            ) {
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
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LuxuryPrismLogo(size = 44.dp)
            Spacer(Modifier.width(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = "LocalKey",
                    style = LkType.AppTitle,
                    color = LuxuryBento.Champagne
                )
                Text(
                    text = "${activeTab.label.lowercase().replaceFirstChar { it.uppercase() }} · ${modelsUi.installedCount} packs · ${modelsUi.totalMb} MB",
                    style = LkType.AppSubtitle,
                    color = LuxuryBento.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        HorizontalDivider(color = LuxuryBento.Divider, thickness = 0.75.dp)
    }
}

private val CURSIVE_L_CONTOUR = floatArrayOf(
    0.3516f, 0.4250f, 0.3726f, 0.4118f, 0.4032f, 0.3929f, 0.4366f, 0.3702f, 0.4655f, 0.3457f,
    0.4907f, 0.3183f, 0.5148f, 0.2876f, 0.5338f, 0.2561f, 0.5420f, 0.2238f, 0.5305f, 0.1926f,
    0.5064f, 0.1675f, 0.4767f, 0.1489f, 0.4440f, 0.1400f, 0.4101f, 0.1456f, 0.3777f, 0.1613f,
    0.3475f, 0.1850f, 0.3222f, 0.2167f, 0.3062f, 0.2558f, 0.2979f, 0.2971f, 0.2925f, 0.3364f,
    0.2866f, 0.3722f, 0.2791f, 0.4074f, 0.2716f, 0.4438f, 0.2644f, 0.4792f, 0.2574f, 0.5133f,
    0.2517f, 0.5463f, 0.2470f, 0.5774f, 0.2418f, 0.6064f, 0.2337f, 0.6344f, 0.2201f, 0.6667f,
    0.2028f, 0.7012f, 0.1861f, 0.7289f, 0.1787f, 0.7400f, 0.1792f, 0.7402f, 0.1683f, 0.7289f,
    0.1590f, 0.7107f, 0.1568f, 0.6973f, 0.1625f, 0.6826f, 0.1761f, 0.6626f, 0.1937f, 0.6475f,
    0.2100f, 0.6430f, 0.2308f, 0.6511f, 0.2602f, 0.6708f, 0.2946f, 0.6965f, 0.3313f, 0.7206f,
    0.3685f, 0.7435f, 0.4079f, 0.7685f, 0.4513f, 0.7912f, 0.4978f, 0.8054f, 0.5449f, 0.8078f,
    0.5908f, 0.8016f, 0.6337f, 0.7887f, 0.6731f, 0.7697f, 0.7075f, 0.7410f, 0.7358f, 0.7056f,
    0.7577f, 0.6730f, 0.7727f, 0.6510f, 0.7723f, 0.6296f, 0.7513f, 0.6330f, 0.7321f, 0.6519f,
    0.7056f, 0.6789f, 0.6757f, 0.7044f, 0.6469f, 0.7203f, 0.6164f, 0.7272f, 0.5815f, 0.7300f,
    0.5457f, 0.7287f, 0.5122f, 0.7246f, 0.4783f, 0.7165f, 0.4396f, 0.7027f, 0.3983f, 0.6857f,
    0.3587f, 0.6694f, 0.3213f, 0.6520f, 0.2836f, 0.6317f, 0.2464f, 0.6142f, 0.2100f, 0.6070f,
    0.1768f, 0.6181f, 0.1514f, 0.6405f, 0.1333f, 0.6666f, 0.1232f, 0.6927f, 0.1257f, 0.7207f,
    0.1380f, 0.7486f, 0.1580f, 0.7721f, 0.1913f, 0.7800f, 0.2209f, 0.7614f, 0.2478f, 0.7325f,
    0.2739f, 0.6986f, 0.2963f, 0.6656f, 0.3143f, 0.6342f, 0.3292f, 0.6020f, 0.3416f, 0.5697f,
    0.3526f, 0.5367f, 0.3623f, 0.5011f, 0.3703f, 0.4637f, 0.3770f, 0.4261f, 0.3834f, 0.3878f,
    0.3878f, 0.3476f, 0.3903f, 0.3086f, 0.3931f, 0.2762f, 0.3978f, 0.2533f, 0.4068f, 0.2334f,
    0.4204f, 0.2131f, 0.4352f, 0.1976f, 0.4460f, 0.1900f, 0.4610f, 0.1905f, 0.4830f, 0.2000f,
    0.5009f, 0.2143f, 0.5080f, 0.2262f, 0.5042f, 0.2433f, 0.4889f, 0.2699f, 0.4670f, 0.2986f,
    0.4445f, 0.3243f, 0.4189f, 0.3478f, 0.3881f, 0.3708f, 0.3588f, 0.3908f, 0.3384f, 0.4050f
)

private fun buildCalligraphicLPath(w: Float, h: Float): Path = Path().apply {
    val count = CURSIVE_L_CONTOUR.size / 2
    val lastIdx = count - 1
    val startX = (CURSIVE_L_CONTOUR[lastIdx * 2] + CURSIVE_L_CONTOUR[0]) * 0.5f * w
    val startY = (CURSIVE_L_CONTOUR[lastIdx * 2 + 1] + CURSIVE_L_CONTOUR[1]) * 0.5f * h
    moveTo(startX, startY)
    for (i in 0 until count) {
        val next = (i + 1) % count
        val cx = CURSIVE_L_CONTOUR[i * 2] * w
        val cy = CURSIVE_L_CONTOUR[i * 2 + 1] * h
        val mx = (CURSIVE_L_CONTOUR[i * 2] + CURSIVE_L_CONTOUR[next * 2]) * 0.5f * w
        val my = (CURSIVE_L_CONTOUR[i * 2 + 1] + CURSIVE_L_CONTOUR[next * 2 + 1]) * 0.5f * h
        quadraticTo(cx, cy, mx, my)
    }
    close()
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

        // Sculpted Variable-Width Copperplate Calligraphic 'L'
        drawPath(
            path = buildCalligraphicLPath(w, h),
            brush = Brush.linearGradient(
                colors = listOf(Color.White, LuxuryBento.Champagne, Color(0xFFDCD8CE)),
                start = Offset(w * 0.16f, h * 0.16f),
                end = Offset(w * 0.78f, h * 0.80f)
            )
        )

        // Sharp 4-Point AI Sparkle Star at Top-Right
        val sx = w * 0.72f
        val sy = h * 0.28f
        val sr = w * 0.132f
        val aiStar = Path().apply {
            moveTo(sx, sy - sr)
            quadraticTo(sx, sy, sx + sr, sy)
            quadraticTo(sx, sy, sx, sy + sr)
            quadraticTo(sx, sy, sx - sr, sy)
            quadraticTo(sx, sy, sx, sy - sr)
            close()
        }
        drawPath(path = aiStar, color = Color.White)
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
                            .height(52.dp),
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
                                    .height(52.dp)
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
                                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                            ) {
                                LuxuryTabIcon(tab = tab, tint = fg, selected = selected)
                                Text(
                                    text = tab.label.lowercase().replaceFirstChar { it.uppercase() },
                                    style = TextStyle(
                                        fontFamily = LuxurySansFont,
                                        fontSize = 10.sp,
                                        lineHeight = 11.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) LuxuryBento.TextPrimary else LuxuryBento.TextMuted,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                    ),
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
private fun LuxuryTabIcon(tab: MainTab, tint: Color, selected: Boolean) {
    Canvas(modifier = Modifier.size(19.dp)) {
        val w = size.width
        val h = size.height
        val sw = w * 0.09f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (tab) {
            MainTab.HOME -> {
                // Sleek iOS-style rounded house with doorway accent
                val house = Path().apply {
                    moveTo(w * 0.16f, h * 0.46f)
                    lineTo(w * 0.50f, h * 0.16f)
                    lineTo(w * 0.84f, h * 0.46f)
                    lineTo(w * 0.84f, h * 0.78f)
                    quadraticTo(w * 0.84f, h * 0.86f, w * 0.76f, h * 0.86f)
                    lineTo(w * 0.24f, h * 0.86f)
                    quadraticTo(w * 0.16f, h * 0.86f, w * 0.16f, h * 0.78f)
                    close()
                }
                if (selected) {
                    drawPath(house, color = tint.copy(alpha = 0.20f))
                }
                drawPath(house, color = tint, style = stroke)
                drawLine(
                    color = tint,
                    start = Offset(w * 0.50f, h * 0.62f),
                    end = Offset(w * 0.50f, h * 0.85f),
                    strokeWidth = sw,
                    cap = StrokeCap.Round
                )
            }
            MainTab.MODELS -> {
                // Precision Neural Core / AI Processor icon
                val rOuter = CornerRadius(w * 0.15f, w * 0.15f)
                val bodyTop = Offset(w * 0.24f, h * 0.24f)
                val bodySize = Size(w * 0.52f, h * 0.52f)
                if (selected) {
                    drawRoundRect(tint.copy(alpha = 0.20f), bodyTop, bodySize, rOuter)
                }
                drawRoundRect(tint, bodyTop, bodySize, rOuter, style = stroke)
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.39f, h * 0.39f),
                    size = Size(w * 0.22f, h * 0.22f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                )
                // Edge pins (top, bottom, left, right)
                listOf(0.38f, 0.62f).forEach { p ->
                    drawLine(tint, Offset(w * p, h * 0.11f), Offset(w * p, h * 0.23f), sw, StrokeCap.Round)
                    drawLine(tint, Offset(w * p, h * 0.77f), Offset(w * p, h * 0.89f), sw, StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.11f, h * p), Offset(w * 0.23f, h * p), sw, StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.77f, h * p), Offset(w * 0.89f, h * p), sw, StrokeCap.Round)
                }
            }
            MainTab.DICTIONARY -> {
                // Clean Rounded Lexicon Note / Lines icon
                val card = Path().apply {
                    moveTo(w * 0.24f, h * 0.15f)
                    lineTo(w * 0.76f, h * 0.15f)
                    quadraticTo(w * 0.82f, h * 0.15f, w * 0.82f, h * 0.22f)
                    lineTo(w * 0.82f, h * 0.84f)
                    lineTo(w * 0.50f, h * 0.71f)
                    lineTo(w * 0.18f, h * 0.84f)
                    lineTo(w * 0.18f, h * 0.22f)
                    quadraticTo(w * 0.18f, h * 0.15f, w * 0.24f, h * 0.15f)
                    close()
                }
                if (selected) {
                    drawPath(card, color = tint.copy(alpha = 0.20f))
                }
                drawPath(card, color = tint, style = stroke)
                drawLine(tint, Offset(w * 0.34f, h * 0.36f), Offset(w * 0.66f, h * 0.36f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.34f, h * 0.52f), Offset(w * 0.56f, h * 0.52f), sw, StrokeCap.Round)
            }
            MainTab.SETTINGS -> {
                // Sleek Precision Octagonal Nut / Core Settings icon
                val cx = w * 0.5f
                val cy = h * 0.5f
                val hex = Path().apply {
                    val rOuter = w * 0.37f
                    for (i in 0 until 6) {
                        val a = Math.toRadians((i * 60 - 90).toDouble())
                        val px = cx + (rOuter * kotlin.math.cos(a)).toFloat()
                        val py = cy + (rOuter * kotlin.math.sin(a)).toFloat()
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                if (selected) {
                    drawPath(hex, color = tint.copy(alpha = 0.20f))
                }
                drawPath(hex, color = tint, style = stroke)
                drawCircle(color = tint, radius = w * 0.145f, center = Offset(cx, cy), style = stroke)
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
                            .height(50.dp)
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
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Enable Keyboard",
                                style = LkType.ButtonLabel,
                                color = LuxuryBento.ObsidianInk
                            )
                            Text(
                                text = "↗",
                                style = LkType.ButtonLabel,
                                color = LuxuryBento.ObsidianInk
                            )
                        }
                    }

                    // Spatial Velvet switch action
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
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
                                .padding(horizontal = 15.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Switch IME",
                                style = LkType.ButtonLabel.copy(fontWeight = FontWeight.Medium),
                                color = LuxuryBento.TextPrimary
                            )
                            Text(
                                text = "⇄",
                                style = LkType.ButtonLabel,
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .height(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val activeMask = if (sttReady) listOf(true, true, false, true, true, false, true) else List(7) { false }
                            activeMask.forEach { active ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (active) LuxuryBento.Champagne else Color(0xFF28292E))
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
                        val total = max(1L, modelsUi.totalMb).toFloat()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(LuxuryBento.Recessed),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (modelsUi.llmMb > 0) {
                                Box(
                                    Modifier
                                        .weight((modelsUi.llmMb / total).coerceAtLeast(0.05f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(LuxuryBento.Champagne)
                                )
                            }
                            if (modelsUi.sttMb > 0) {
                                Box(
                                    Modifier
                                        .weight((modelsUi.sttMb / total).coerceAtLeast(0.05f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(LuxuryBento.Platinum.copy(alpha = 0.65f))
                                )
                            }
                            if (modelsUi.ttsMb > 0) {
                                Box(
                                    Modifier
                                        .weight((modelsUi.ttsMb / total).coerceAtLeast(0.03f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(LuxuryBento.GraphiteMuted)
                                )
                            }
                            if (modelsUi.totalMb == 0L) {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color(0xFF28292E))
                                )
                            }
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
                LuxuryOptionGroup(label = "Surface Theme") {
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
                }

                if (selectedTheme == KeyboardTheme.LIQUID_GLASS) {
                    HorizontalDivider(color = LuxuryBento.Divider, thickness = 0.75.dp)

                    LuxuryOptionGroup(label = "Glass Backdrop") {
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
                    }

                    HorizontalDivider(color = LuxuryBento.Divider, thickness = 0.75.dp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Backdrop Photo",
                                style = LkType.RowTitle,
                                color = LuxuryBento.TextPrimary
                            )
                            Text(
                                text = when {
                                    glassPhotoStatus.isNotEmpty() -> glassPhotoStatus
                                    customPhotoExists -> "Saved locally on device"
                                    else -> "No custom photo selected"
                                },
                                style = LkType.RowSubtitle,
                                color = if (customPhotoExists) LuxuryBento.Emerald else LuxuryBento.TextSecondary
                            )
                        }
                        Surface(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    haptics.tap(view)
                                    onChooseGlassPhoto()
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = LuxuryBento.Elevated,
                            border = BorderStroke(0.85.dp, LuxuryBento.SpecularBorder)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                                Text(
                                    text = if (customPhotoExists) "Change Photo" else "Choose Photo",
                                    style = LkType.ChipLabel.copy(fontWeight = FontWeight.Medium),
                                    color = LuxuryBento.TextPrimary
                                )
                            }
                        }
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
                badge = heightPreset.displayName
            ) {
                LuxuryToggleRow(
                    title = "5th Number Row (1–0)",
                    subtitle = "Dedicated numeric strip above QWERTY",
                    checked = numberRowEnabled,
                    onCheckedChange = onNumberRowToggle
                )

                HorizontalDivider(color = LuxuryBento.Divider, thickness = 0.75.dp)

                LuxuryOptionGroup(label = "Key Height") {
                    LuxurySegmentedPicker(
                        items = KeyboardHeightPreset.entries,
                        selected = heightPreset,
                        labelOf = { if (it == KeyboardHeightPreset.EXTRA_TALL) "X-Tall" else it.displayName },
                        onSelect = onHeightPresetSelect
                    )
                }

                LuxuryOptionGroup(label = "One-Handed Alignment") {
                    LuxurySegmentedPicker(
                        items = OneHandedMode.entries,
                        selected = oneHandedMode,
                        labelOf = { it.displayName },
                        onSelect = onOneHandedSelect
                    )
                }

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
    KeyboardTheme.DYNAMIC_MATERIAL_YOU -> "Dynamic"
    KeyboardTheme.LIQUID_GLASS -> "Liquid Glass"
    KeyboardTheme.MATERIAL_OBSIDIAN -> "Obsidian"
    KeyboardTheme.AMOLED_BLACK -> "AMOLED"
    KeyboardTheme.MINIMAL_BORDERLESS -> "Minimal"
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
                badge = "${modelsUi.totalMb} MB · ${modelsUi.installedCount} packs"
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
            LuxuryBentoSection(title = "Text AI Models (GGUF)", badge = "Llama.cpp") {
                LuxurySegmentedPicker(
                    items = LlmProfile.entries,
                    selected = selectedProfile,
                    labelOf = { if (it == LlmProfile.FAST_1_2B) "Fast 1.2B" else "Quality 1.7B" },
                    onSelect = onSelectProfile
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LlmProfile.entries.forEach { profile ->
                        val status = modelsUi.statuses[profile.id]
                        val subtitle = if (status?.installed == true) "Installed · ${status.sizeMb} MB" else "Not imported"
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
        }

        item(key = "stt") {
            LuxuryBentoSection(title = "Voice Input (STT)", badge = "TinyASR + VAD") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    STT_PACK_SPECS.forEach { spec ->
                        val status = modelsUi.statuses[spec.id]
                        val subtitle = if (status?.installed == true) {
                            if (status.sizeMb > 0) "Installed · ${status.sizeMb} MB" else "Installed"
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
        }

        item(key = "tts") {
            LuxuryBentoSection(title = "Read Aloud (TTS)", badge = "Neural") {
                LuxuryOptionGroup(label = "Active Voice") {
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
                }
                HorizontalDivider(color = LuxuryBento.Divider, thickness = 0.75.dp)
                LuxuryToggleRow(
                    title = "Replay Audio Cache",
                    subtitle = "Off = zero-disk stream; On = 25 MB TTL cache",
                    checked = replayCacheEnabled,
                    onCheckedChange = onReplayCacheToggle
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
            LuxuryBentoSection(title = "Personal Dictionary", badge = "${ngramSnapshot.bigrams.size} pairs") {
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
            LuxuryBentoSection(title = "Adaptive Touch Calibration", badge = "Adaptive") {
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
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = LkType.Subheading, color = accent)
            Text(value, style = LkType.StatHero, color = LuxuryBento.TextPrimary)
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
            .padding(horizontal = 14.dp, vertical = 13.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = LkType.Subheading, color = accent)
                Text(meta, style = LkType.PillBadge, color = LuxuryBento.TextMuted, maxLines = 1)
            }
            Text(
                text = value,
                style = LkType.StatHero,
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
            .padding(horizontal = 18.dp, vertical = 18.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = LkType.CardHeading,
                    color = LuxuryBento.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 10.dp)
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = LuxuryBento.Recessed,
                    border = BorderStroke(0.75.dp, Color(0x1EFFFFFF))
                ) {
                    Text(
                        text = badge,
                        style = LkType.PillBadge,
                        color = LuxuryBento.TextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun LuxuryOptionGroup(
    label: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = LkType.Subheading,
            color = LuxuryBento.TextSecondary
        )
        content()
    }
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
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                haptics.tap(view)
                onClick()
            },
        shape = RoundedCornerShape(12.dp),
        color = if (selected) LuxuryBento.Champagne else LuxuryBento.Recessed,
        border = if (selected) null else BorderStroke(0.85.dp, LuxuryBento.SubtleBorder)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = LkType.ChipLabel.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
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
            .height(42.dp)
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
                            style = LkType.ChipLabel.copy(
                                fontSize = 12.5.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            ),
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

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = LkType.RowTitle, color = LuxuryBento.TextPrimary)
            Text(
                text = "${(localVal * 100f).roundToInt()}%",
                style = LkType.RowTitle.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                color = LuxuryBento.Champagne
            )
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
        Column(
            modifier = Modifier.weight(1f).padding(end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(title, style = LkType.RowTitle, color = LuxuryBento.TextPrimary)
            Text(subtitle, style = LkType.RowSubtitle, color = LuxuryBento.TextSecondary)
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
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = LkType.RowTitle, color = LuxuryBento.TextPrimary)
                Text(spec, style = LkType.RowSubtitle, color = LuxuryBento.TextMuted)
                Text(
                    text = subtitle,
                    style = LkType.RowSubtitle.copy(fontWeight = FontWeight.Medium),
                    color = if (installed) LuxuryBento.Emerald else LuxuryBento.TextMuted
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            haptics.tap(view)
                            onImport()
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = if (installed) LuxuryBento.Elevated else LuxuryBento.Champagne,
                    border = if (installed) BorderStroke(0.75.dp, LuxuryBento.SpecularBorder) else null
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(
                            text = if (installed) "Update" else "Import",
                            style = LkType.ChipLabel.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            color = if (installed) LuxuryBento.TextPrimary else LuxuryBento.ObsidianInk
                        )
                    }
                }
                if (installed) {
                    Surface(
                        modifier = Modifier
                            .height(34.dp)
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
                                style = LkType.ChipLabel.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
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
