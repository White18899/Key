package com.localkey.app

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.localkey.ai.BenchmarkRunner
import com.localkey.ai.LlmProfile
import com.localkey.ai.TtsVoiceCatalog
import com.localkey.app.vitro.rememberVitroBackdrop
import com.localkey.app.vitro.vitroBackdrop
import com.localkey.app.vitro.vitroGlassEffect
import com.localkey.ime.ui.vitro.VitroAppearance
import com.localkey.ime.ui.vitro.VitroGlass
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
import com.localkey.storage.tts.TtsPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    LocalKeyHomeScreen()
                }
            }
        }
    }
}

@Composable
private fun LocalKeyHomeScreen() {
    val context = LocalContext.current
    val ttsCleaner = remember { TtsCacheCleaner(File(context.cacheDir, "tts")) }
    val ttsPrefs = remember { TtsPreferences(context) }
    val cipherProvider = remember { AndroidKeystoreCipherProvider() }
    val imePrefs = remember { ImePreferences(context) }
    val snippetStore = remember { EncryptedSnippetStore(File(context.filesDir, "snippets.bin"), cipherProvider) }
    val ngramStore = remember { EncryptedNgramPersistence(File(context.filesDir, "ngram_stats.bin"), cipherProvider) }
    val historyRepo = remember { LocalHistoryRepository.getInstance(context) }
    val modelStore = remember { LocalModelStore.forContext(context) }
    val coroutineScope = rememberCoroutineScope()
    var selectedTheme by remember { mutableStateOf(imePrefs.getTheme()) }
    var selectedGlassMode by remember { mutableStateOf(imePrefs.getGlassBackdropMode()) }
    var glassOpacity by remember { mutableFloatStateOf(imePrefs.getGlassBackdropOpacity()) }
    var glassBlurEnabled by remember { mutableStateOf(imePrefs.isGlassBlurEnabled()) }
    var customGlassPhotoExists by remember { mutableStateOf(File(context.filesDir, "liquid_glass_backdrop.jpg").exists()) }
    var glassPhotoStatus by remember { mutableStateOf("") }
    var selectedHeightPreset by remember { mutableStateOf(imePrefs.getHeightPreset()) }
    var selectedOneHanded by remember { mutableStateOf(imePrefs.getOneHandedMode()) }
    var numberRowEnabled by remember { mutableStateOf(imePrefs.isNumberRowEnabled()) }
    var smartFormattingEnabled by remember { mutableStateOf(imePrefs.isSmartFormattingEnabled()) }
    var snippetRefreshTick by remember { mutableIntStateOf(0) }
    var dictRefreshTick by remember { mutableIntStateOf(0) }
    var newSnippetTrigger by remember { mutableStateOf("") }
    var newSnippetExpansion by remember { mutableStateOf("") }
    var newCustomWord by remember { mutableStateOf("") }
    val savedSnippets = remember(snippetRefreshTick) { snippetStore.list() }
    val ngramSnapshot = remember(dictRefreshTick) { ngramStore.load() }
    val touchOffsets = remember(dictRefreshTick) { imePrefs.getTouchCalibration() }
    var selectedProfile by remember { mutableStateOf(LlmProfile.FAST_1_2B) }
    var selectedVoice by remember { mutableStateOf(ttsPrefs.getSelectedVoiceId()) }
    var replayCacheEnabled by remember { mutableStateOf(ttsPrefs.isReplayCacheEnabled()) }
    var cacheBytes by remember { mutableStateOf(ttsCleaner.currentSizeBytes()) }
    var historyRefreshTick by remember { mutableIntStateOf(0) }
    var modelRefreshTick by remember { mutableIntStateOf(0) }
    var pendingImportProfile by remember { mutableStateOf<LlmProfile?>(null) }
    var pendingSttPack by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }
    var pendingTtsPack by remember { mutableStateOf<Pair<String, String>?>(null) }
    var importStatus by remember { mutableStateOf("") }
    var shaStatus by remember { mutableStateOf("") }
    var benchmarkReport by remember { mutableStateOf("Tap Run Benchmarks to measure on-device RAM, thermal, and AI throughput.") }
    var isBenchmarking by remember { mutableStateOf(false) }

    val glassPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        glassPhotoStatus = "Saving glass photo..."
        coroutineScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val outFile = File(context.filesDir, "liquid_glass_backdrop.jpg")
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, boundsOpts)
                    }
                    if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
                        return@runCatching false
                    }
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
            }
            if (saved) {
                customGlassPhotoExists = true
                selectedGlassMode = GlassBackdropMode.CUSTOM_PHOTO
                imePrefs.setGlassBackdropMode(GlassBackdropMode.CUSTOM_PHOTO)
                imePrefs.bumpGlassBackdropRevision()
                glassPhotoStatus = "Custom glass photo saved — reopen keyboard to preview."
            } else {
                glassPhotoStatus = "Could not load selected image."
            }
        }
    }

    val ttsPackPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val (packId, displayName) = pendingTtsPack ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        importStatus = "Importing $displayName..."
        coroutineScope.launch {
            val resultMsg = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val manifest = modelStore.importZipPack(
                            packId = packId,
                            category = "tts",
                            displayName = displayName,
                            inputStream = stream
                        )
                        "Imported ${manifest.displayName} (${manifest.files.size} file(s))"
                    } ?: "Failed to open selected archive"
                }.getOrElse { "Import error: ${it.message}" }
            }
            importStatus = resultMsg
            modelRefreshTick++
        }
    }

    val sttPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val (packId, displayName, isZip) = pendingSttPack ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        importStatus = "Importing $displayName..."
        coroutineScope.launch {
            val resultMsg = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = resolveFileName(context, uri) ?: "$packId.onnx"
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val manifest = if (isZip || fileName.endsWith(".zip", ignoreCase = true)) {
                            modelStore.importZipPack(
                                packId = packId,
                                category = "stt",
                                displayName = displayName,
                                inputStream = stream
                            )
                        } else {
                            modelStore.importSingleModelFile(
                                packId = packId,
                                category = "stt",
                                displayName = displayName,
                                fileName = fileName,
                                inputStream = stream
                            )
                        }
                        "Imported ${manifest.displayName} (${manifest.files.size} file(s))"
                    } ?: "Failed to open selected file"
                }.getOrElse { "Import error: ${it.message}" }
            }
            importStatus = resultMsg
            modelRefreshTick++
        }
    }

    val ggufPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val target = pendingImportProfile ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        importStatus = "Importing ${target.displayName}..."
        coroutineScope.launch {
            val resultMsg = withContext(Dispatchers.IO) {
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
                        "Imported ${manifest.displayName} (${mb} MB)"
                    } ?: "Failed to open selected file"
                }.getOrElse { "Import error: ${it.message}" }
            }
            importStatus = resultMsg
            modelRefreshTick++
        }
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("LocalKey — Offline AI Keyboard", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Zero INTERNET permission • On-device LFM2.5, Qwen 3, TinyASR, Parakeet, Whisper, Kokoro-82M & Piper",
                style = MaterialTheme.typography.bodySmall
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. Enable & Select Keyboard", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                        }) {
                            Text("Enable in Settings")
                        }
                        OutlinedButton(onClick = {
                            val imm = context.getSystemService(InputMethodManager::class.java)
                            imm?.showInputMethodPicker()
                        }) {
                            Text("Switch Keyboard")
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1b. Keyboard Appearance & Layout", style = MaterialTheme.typography.titleMedium)
                    Text("Theme: ${selectedTheme.displayName}", style = MaterialTheme.typography.bodySmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        KeyboardTheme.entries.forEach { theme ->
                            val isSelected = theme == selectedTheme
                            val shortName = when (theme) {
                                KeyboardTheme.DYNAMIC_MATERIAL_YOU -> "Dynamic"
                                KeyboardTheme.LIQUID_GLASS -> "Liquid Glass"
                                KeyboardTheme.MATERIAL_OBSIDIAN -> "Obsidian"
                                KeyboardTheme.AMOLED_BLACK -> "AMOLED"
                                KeyboardTheme.MINIMAL_BORDERLESS -> "Borderless"
                            }
                            if (isSelected) {
                                Button(onClick = {
                                    selectedTheme = theme
                                    imePrefs.setTheme(theme)
                                }) { Text(shortName) }
                            } else {
                                OutlinedButton(onClick = {
                                    selectedTheme = theme
                                    imePrefs.setTheme(theme)
                                }) { Text(shortName) }
                            }
                        }
                    }
                    if (selectedTheme == KeyboardTheme.LIQUID_GLASS) {
                        Text(
                            "Optical Backdrop: ${selectedGlassMode.displayName}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GlassBackdropMode.entries.forEach { mode ->
                                val active = mode == selectedGlassMode
                                if (active) {
                                    Button(onClick = {
                                        selectedGlassMode = mode
                                        imePrefs.setGlassBackdropMode(mode)
                                    }) { Text(mode.displayName) }
                                } else {
                                    OutlinedButton(onClick = {
                                        selectedGlassMode = mode
                                        imePrefs.setGlassBackdropMode(mode)
                                    }) { Text(mode.displayName) }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(onClick = {
                                glassPhotoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }) {
                                Text(if (customGlassPhotoExists) "Change Photo" else "Choose Photo")
                            }
                            if (glassPhotoStatus.isNotEmpty()) {
                                Text(glassPhotoStatus, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text(
                            "Backdrop Opacity: ${(glassOpacity * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = glassOpacity,
                            onValueChange = { next ->
                                glassOpacity = next
                                imePrefs.setGlassBackdropOpacity(next)
                            },
                            valueRange = 0.0f..1.0f
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Glass Blur", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    if (glassBlurEnabled) "Frosted blur behind glass & keys" else "Crystal clear refraction (no blur)",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Switch(
                                checked = glassBlurEnabled,
                                onCheckedChange = { checked ->
                                    glassBlurEnabled = checked
                                    imePrefs.setGlassBlurEnabled(checked)
                                }
                            )
                        }
                        val vitroBackdrop = rememberVitroBackdrop()
                        var previewClear by remember { mutableStateOf(false) }
                        Text("Vitro Optics Preview (Tap pills)", style = MaterialTheme.typography.bodySmall)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                                .clip(RoundedCornerShape(20.dp))
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .vitroBackdrop(vitroBackdrop)
                            ) {
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color(0xFF141B22),
                                            Color(0xFF283A44),
                                            Color(0xFF121820)
                                        )
                                    )
                                )
                                drawCircle(
                                    color = Color(0xFFD9383A),
                                    radius = size.minDimension * 0.42f,
                                    center = Offset(size.width * 0.20f, size.height * 0.38f)
                                )
                                drawCircle(
                                    color = Color(0xFF18B89A),
                                    radius = size.minDimension * 0.36f,
                                    center = Offset(size.width * 0.56f, size.height * 0.72f)
                                )
                                drawCircle(
                                    color = Color(0xFF7B4DFF),
                                    radius = size.minDimension * 0.40f,
                                    center = Offset(size.width * 0.86f, size.height * 0.32f)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val regularSource = remember { MutableInteractionSource() }
                                val clearSource = remember { MutableInteractionSource() }
                                val regularGlass = VitroGlass.Regular.copy(
                                    blurRadiusDp = if (glassBlurEnabled) VitroGlass.Regular.blurRadiusDp else 0f,
                                    appearance = VitroAppearance.Dark,
                                    dispersion = 0.04f,
                                    isInteractive = true
                                )
                                val clearGlass = VitroGlass.Clear.copy(
                                    blurRadiusDp = if (glassBlurEnabled) VitroGlass.Clear.blurRadiusDp else 0f,
                                    appearance = VitroAppearance.Dark,
                                    dispersion = 0.05f,
                                    dimming = 0.14f,
                                    isInteractive = true
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .vitroGlassEffect(
                                            backdrop = vitroBackdrop,
                                            glass = if (!previewClear) regularGlass else clearGlass,
                                            cornerRadius = 22.dp,
                                            interactionSource = regularSource
                                        )
                                        .clickable(regularSource, indication = null) { previewClear = false },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Vitro Regular", color = Color.White, style = MaterialTheme.typography.labelLarge)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .vitroGlassEffect(
                                            backdrop = vitroBackdrop,
                                            glass = clearGlass,
                                            cornerRadius = 22.dp,
                                            interactionSource = clearSource
                                        )
                                        .clickable(clearSource, indication = null) { previewClear = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Vitro Clear", color = Color.White, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("5th Number Row (1–0)", style = MaterialTheme.typography.bodyMedium)
                            Text("Dedicated number row above Q–P", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = numberRowEnabled,
                            onCheckedChange = { checked ->
                                numberRowEnabled = checked
                                imePrefs.setNumberRowEnabled(checked)
                            }
                        )
                    }
                    Text(
                        "Key Size / Height: ${selectedHeightPreset.displayName}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        KeyboardHeightPreset.entries.forEach { preset ->
                            val isSelected = preset == selectedHeightPreset
                            val onSelect = {
                                selectedHeightPreset = preset
                                imePrefs.setHeightPreset(preset)
                            }
                            if (isSelected) {
                                Button(onClick = onSelect) { Text(preset.displayName) }
                            } else {
                                OutlinedButton(onClick = onSelect) { Text(preset.displayName) }
                            }
                        }
                    }
                    Text(
                        "One-Handed Mode: ${selectedOneHanded.displayName}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OneHandedMode.entries.forEach { mode ->
                            val isSelected = mode == selectedOneHanded
                            val onSelect = {
                                selectedOneHanded = mode
                                imePrefs.setOneHandedMode(mode)
                            }
                            if (isSelected) {
                                Button(onClick = onSelect) { Text(mode.displayName) }
                            } else {
                                OutlinedButton(onClick = onSelect) { Text(mode.displayName) }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Smart Punctuation & Bracket Pairs", style = MaterialTheme.typography.bodyMedium)
                            Text("Auto-close (), [], {}, compress spaces before , . ? !", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = smartFormattingEnabled,
                            onCheckedChange = { checked ->
                                smartFormattingEnabled = checked
                                imePrefs.setSmartFormattingEnabled(checked)
                            }
                        )
                    }
                    OutlinedButton(onClick = {
                        imePrefs.saveTouchCalibration(emptyMap())
                        dictRefreshTick++
                    }) {
                        Text("Reset Adaptive Touch Calibration")
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1c. Encrypted Slash Snippets (/triggers)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Type a /trigger anywhere (e.g. /mail, /upi) to expand it with 1 tap in the suggestion bar.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = newSnippetTrigger,
                        onValueChange = { newSnippetTrigger = it },
                        label = { Text("Trigger (e.g. /mail)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newSnippetExpansion,
                        onValueChange = { newSnippetExpansion = it },
                        label = { Text("Expanded text") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val trig = newSnippetTrigger
                            val exp = newSnippetExpansion
                            coroutineScope.launch {
                                val saved = withContext(Dispatchers.IO) {
                                    snippetStore.upsert(trig, exp)
                                }
                                if (saved) {
                                    newSnippetTrigger = ""
                                    newSnippetExpansion = ""
                                    snippetRefreshTick++
                                }
                            }
                        }
                    ) {
                        Text("Save Encrypted Snippet")
                    }
                    savedSnippets.forEach { snip ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(snip.trigger, style = MaterialTheme.typography.titleSmall)
                                Text(snip.expansion, style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = {
                                coroutineScope.launch {
                                    withContext(Dispatchers.IO) { snippetStore.delete(snip.trigger) }
                                    snippetRefreshTick++
                                }
                            }) {
                                Text("Delete")
                            }
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1d. Personal Dictionary & Touch Drift Inspector", style = MaterialTheme.typography.titleMedium)
                    val sortedPersonalWords = remember(ngramSnapshot) {
                        ngramSnapshot.unigrams.entries
                            .sortedByDescending { it.value }
                            .take(25)
                    }
                    Text(
                        "Learned words stored encrypted locally: ${ngramSnapshot.unigrams.size} word(s), ${ngramSnapshot.bigrams.size} phrase pair(s)",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newCustomWord,
                            onValueChange = { newCustomWord = it },
                            label = { Text("Add custom word") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            val cleanWord = newCustomWord.trim().lowercase().filter { it.isLetter() || it == '\'' }
                            if (cleanWord.length >= 2) {
                                coroutineScope.launch {
                                    withContext(Dispatchers.IO) {
                                        val snap = ngramStore.load()
                                        val updated = snap.unigrams.toMutableMap()
                                        updated[cleanWord] = maxOf(updated[cleanWord] ?: 0, 10)
                                        ngramStore.save(NgramSnapshot(updated, snap.bigrams))
                                        imePrefs.bumpNgramRevision()
                                    }
                                    newCustomWord = ""
                                    dictRefreshTick++
                                }
                            }
                        }) {
                            Text("Add")
                        }
                    }
                    if (sortedPersonalWords.isEmpty()) {
                        Text(
                            "No personal words recorded yet.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        sortedPersonalWords.forEach { (word, count) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("$word ($count×)", style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = {
                                    coroutineScope.launch {
                                        withContext(Dispatchers.IO) {
                                            val snap = ngramStore.load()
                                            val updatedUni = snap.unigrams.toMutableMap().apply { remove(word) }
                                            val updatedBi = snap.bigrams.filterKeys { key ->
                                                !key.startsWith("$word\t") && !key.endsWith("\t$word")
                                            }
                                            ngramStore.save(NgramSnapshot(updatedUni, updatedBi))
                                            imePrefs.bumpNgramRevision()
                                        }
                                        dictRefreshTick++
                                    }
                                }) {
                                    Text("Remove")
                                }
                            }
                        }
                        OutlinedButton(onClick = {
                            coroutineScope.launch {
                                withContext(Dispatchers.IO) {
                                    ngramStore.delete()
                                    imePrefs.bumpNgramRevision()
                                }
                                dictRefreshTick++
                            }
                        }) {
                            Text("Clear Learned Dictionary")
                        }
                    }

                    Text(
                        "Adaptive Key Drift Offsets (${touchOffsets.size} calibrated key(s)):",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (touchOffsets.isEmpty()) {
                        Text(
                            "No per-key drift learned yet (updates privately from neighbor corrections).",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        touchOffsets.entries
                            .sortedByDescending { kotlin.math.hypot(it.value.first.toDouble(), it.value.second.toDouble()) }
                            .take(12)
                            .forEach { (key, delta) ->
                                Text(
                                    "Key '$key': dx=${"%+.2f".format(delta.first)}dp, dy=${"%+.2f".format(delta.second)}dp",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("2. Text AI Model Profile & Local GGUF Import", style = MaterialTheme.typography.titleMedium)
                    Text("Active: ${selectedProfile.displayName}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { selectedProfile = LlmProfile.FAST_1_2B }) {
                            Text("Fast 1.2B")
                        }
                        OutlinedButton(onClick = { selectedProfile = LlmProfile.QUALITY_1_7B }) {
                            Text("Quality 1.7B")
                        }
                    }

                    LlmProfile.entries.forEach { profile ->
                        val installed = remember(modelRefreshTick) {
                            modelStore.isPackInstalled(profile.id, ".gguf")
                        }
                        val manifest = remember(modelRefreshTick) {
                            modelStore.readManifest(profile.id)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(profile.displayName, style = MaterialTheme.typography.bodyMedium)
                                val detail = if (installed && manifest != null) {
                                    val mb = (manifest.files.firstOrNull()?.sizeBytes ?: 0L) / (1024 * 1024)
                                    "Installed ($mb MB)"
                                } else {
                                    "Not imported (.gguf)"
                                }
                                Text(detail, style = MaterialTheme.typography.bodySmall)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = {
                                    pendingImportProfile = profile
                                    ggufPickerLauncher.launch(arrayOf("*/*"))
                                }) {
                                    Text("Import")
                                }
                                if (installed) {
                                    OutlinedButton(onClick = {
                                        modelStore.deletePack(profile.id)
                                        modelRefreshTick++
                                    }) {
                                        Text("Del")
                                    }
                                }
                            }
                        }
                    }
                    if (importStatus.isNotEmpty()) {
                        Text(importStatus, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("2b. Voice-to-Text Packs (TinyASR / Parakeet / Whisper)", style = MaterialTheme.typography.titleMedium)
                    listOf(
                        Triple("tinyasr-en", "TinyASR English (.tzf / .tzf.gz)", false),
                        Triple("tinyasr-hi", "TinyASR Hindi/Marathi/Urdu (.tzf / .tzf.gz)", false),
                        Triple("silero-vad", "Silero VAD (.onnx)", false),
                        Triple("parakeet-tdt", "Parakeet TDT 0.6B v2 (.zip)", true),
                        Triple("zipformer-en", "Zipformer Streaming (.zip)", true),
                        Triple("whisper-small", "Whisper Small Quantized (.zip)", true)
                    ).forEach { (packId, label, isZip) ->
                        val expectedExt = if (packId.startsWith("tinyasr")) ".tzf" else ".onnx"
                        val installed = remember(modelRefreshTick) {
                            modelStore.isPackInstalled(packId, expectedExt)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    if (installed) "Installed" else "Not imported",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = {
                                    pendingSttPack = Triple(packId, label, isZip)
                                    sttPickerLauncher.launch(arrayOf("*/*"))
                                }) {
                                    Text("Import")
                                }
                                if (installed) {
                                    OutlinedButton(onClick = {
                                        modelStore.deletePack(packId)
                                        modelRefreshTick++
                                    }) {
                                        Text("Del")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("3. TTS Voice Profile & Packs (Option A Router)", style = MaterialTheme.typography.titleMedium)
                    val activeProfile = TtsVoiceCatalog.resolve(selectedVoice)
                    Text("Selected voice: ${activeProfile.displayName} (${activeProfile.id})")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TtsVoiceCatalog.voices.forEach { profile ->
                            val isSelected = profile.id.equals(selectedVoice, ignoreCase = true)
                            val onSelect = {
                                selectedVoice = profile.id
                                ttsPrefs.setSelectedVoiceId(profile.id)
                            }
                            if (isSelected) {
                                Button(onClick = onSelect) {
                                    Text(profile.shortLabel)
                                }
                            } else {
                                OutlinedButton(onClick = onSelect) {
                                    Text(profile.shortLabel)
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Keep Short-Lived Replay Cache", style = MaterialTheme.typography.bodyMedium)
                            Text("Off = zero-disk PCM streaming; On = 25 MB / 15m TTL", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = replayCacheEnabled,
                            onCheckedChange = { checked ->
                                replayCacheEnabled = checked
                                ttsPrefs.setReplayCacheEnabled(checked)
                                if (!checked) {
                                    ttsCleaner.clearAll()
                                    cacheBytes = ttsCleaner.currentSizeBytes()
                                }
                            }
                        )
                    }
                    listOf(
                        "kokoro-en" to "Kokoro-82M English (.zip)",
                        "piper-hi" to "Piper Hindi Priyamvada (.zip)",
                        "vits-ja" to "Japanese VITS Optional (.zip)"
                    ).forEach { (packId, label) ->
                        val installed = remember(modelRefreshTick) {
                            modelStore.isPackInstalled(packId, ".onnx")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, style = MaterialTheme.typography.bodyMedium)
                                Text(if (installed) "Installed" else "Not imported", style = MaterialTheme.typography.bodySmall)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = {
                                    pendingTtsPack = packId to label
                                    ttsPackPickerLauncher.launch(arrayOf("*/*"))
                                }) {
                                    Text("Import")
                                }
                                if (installed) {
                                    OutlinedButton(onClick = {
                                        modelStore.deletePack(packId)
                                        modelRefreshTick++
                                    }) {
                                        Text("Del")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("4. Compressed & Encrypted Local History", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "GZIP + Keystore AES-256-GCM • Excluded from passwords & incognito",
                        style = MaterialTheme.typography.bodySmall
                    )

                    HistoryEntryType.entries.forEach { type ->
                        val enabled = remember(historyRefreshTick) {
                            historyRepo.settings.isTypeEnabled(type)
                        }
                        val count = remember(historyRefreshTick) {
                            historyRepo.count(type)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${type.name} ($count items)", style = MaterialTheme.typography.bodyMedium)
                                Text("Max ${type.maxRows} rows", style = MaterialTheme.typography.bodySmall)
                            }
                            Switch(
                                checked = enabled,
                                onCheckedChange = { checked ->
                                    historyRepo.settings.setTypeEnabled(type, checked)
                                    historyRefreshTick++
                                }
                            )
                        }
                    }

                    val ngramEnabled = remember(historyRefreshTick) {
                        historyRepo.settings.isNgramLearningEnabled()
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Personal N-gram Learning", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = ngramEnabled,
                            onCheckedChange = { checked ->
                                historyRepo.settings.setNgramLearningEnabled(checked)
                                historyRefreshTick++
                            }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            historyRepo.pruneExpired()
                            historyRefreshTick++
                        }) {
                            Text("Prune Expired")
                        }
                        Button(onClick = {
                            historyRepo.panicWipeAll()
                            File(context.filesDir, "ngram_stats.bin").delete()
                            cacheBytes = ttsCleaner.currentSizeBytes()
                            historyRefreshTick++
                        }) {
                            Text("Panic Wipe All")
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val totalModelMb = remember(modelRefreshTick) {
                        modelStore.totalInstalledBytes() / (1024L * 1024L)
                    }
                    val installedCount = remember(modelRefreshTick) {
                        modelStore.listInstalledPacks().size
                    }
                    Text("5. Native, Integrity & Benchmarks", style = MaterialTheme.typography.titleMedium)
                    Text("Native bridge: ${NativeEngineBridge.getRuntimeStatus()}", style = MaterialTheme.typography.bodySmall)
                    Text("Installed packs: $installedCount ($totalModelMb MB on disk)", style = MaterialTheme.typography.bodySmall)
                    Text("TTS replay cache: $cacheBytes bytes", style = MaterialTheme.typography.bodySmall)
                    if (shaStatus.isNotEmpty()) {
                        Text(shaStatus, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            ttsCleaner.clearAll()
                            cacheBytes = ttsCleaner.currentSizeBytes()
                        }) {
                            Text("Clear TTS Cache")
                        }
                        OutlinedButton(onClick = {
                            coroutineScope.launch {
                                shaStatus = withContext(Dispatchers.IO) {
                                    val packs = modelStore.listInstalledPacks()
                                    if (packs.isEmpty()) {
                                        "No imported model packs to verify."
                                    } else {
                                        packs.joinToString(" | ") { pack ->
                                            val ok = modelStore.verifyPackSha256(pack.id)
                                            "${pack.id}: ${if (ok) "SHA-256 OK" else "FAILED"}"
                                        }
                                    }
                                }
                            }
                        }) {
                            Text("Verify SHA-256")
                        }
                    }
                    Button(
                        enabled = !isBenchmarking,
                        onClick = {
                            isBenchmarking = true
                            benchmarkReport = "Running on-device benchmarks..."
                            coroutineScope.launch {
                                val reportText = withContext(Dispatchers.IO) {
                                    BenchmarkRunner(context, modelStore).runAll().toFormattedText()
                                }
                                benchmarkReport = reportText
                                isBenchmarking = false
                            }
                        }
                    ) {
                        Text(if (isBenchmarking) "Benchmarking..." else "Run On-Device Benchmarks")
                    }
                    Text(benchmarkReport, style = MaterialTheme.typography.bodySmall)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

private fun resolveFileName(context: android.content.Context, uri: Uri): String? {
    val cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
    return cursor?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }
}
