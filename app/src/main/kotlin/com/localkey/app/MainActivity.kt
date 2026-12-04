package com.localkey.app

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.localkey.ai.LlmProfile
import com.localkey.nativebridge.NativeEngineBridge
import com.localkey.storage.cache.TtsCacheCleaner
import com.localkey.storage.history.HistoryEntryType
import com.localkey.storage.history.LocalHistoryRepository
import java.io.File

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
    var selectedProfile by remember { mutableStateOf(LlmProfile.FAST_0_6B) }
    var selectedVoice by remember { mutableStateOf("af_heart") }
    val ttsCleaner = remember { TtsCacheCleaner(File(context.cacheDir, "tts")) }
    val historyRepo = remember { LocalHistoryRepository.getInstance(context) }
    var cacheBytes by remember { mutableStateOf(ttsCleaner.currentSizeBytes()) }
    var historyRefreshTick by remember { mutableIntStateOf(0) }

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
                "Zero INTERNET permission • On-device Qwen 3, Zipformer, Whisper, Kokoro-82M & Piper",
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
                    Text("2. Text AI Model Profile (Qwen 3)", style = MaterialTheme.typography.titleMedium)
                    Text("Active: ${selectedProfile.displayName}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { selectedProfile = LlmProfile.FAST_0_6B }) {
                            Text("Fast 0.6B")
                        }
                        OutlinedButton(onClick = { selectedProfile = LlmProfile.QUALITY_1_7B }) {
                            Text("Quality 1.7B")
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("3. TTS Voice Profile (Option A Router)", style = MaterialTheme.typography.titleMedium)
                    Text("Selected voice: $selectedVoice")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("af_heart", "af_bella", "bf_emma", "bm_george").forEach { id ->
                            OutlinedButton(onClick = { selectedVoice = id }) {
                                Text(id)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("hi_priyamvada", "ja_fallback").forEach { id ->
                            OutlinedButton(onClick = { selectedVoice = id }) {
                                Text(id)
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
                    Text("5. Native & Storage Diagnostics", style = MaterialTheme.typography.titleMedium)
                    Text("Native bridge: ${NativeEngineBridge.getRuntimeStatus()}", style = MaterialTheme.typography.bodySmall)
                    Text("TTS replay cache: $cacheBytes bytes", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = {
                        ttsCleaner.clearAll()
                        cacheBytes = ttsCleaner.currentSizeBytes()
                    }) {
                        Text("Clear TTS Cache Now")
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
