package com.localkey.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localkey.ai.ILocalAiService
import com.localkey.ai.ITextAiCallback
import com.localkey.ai.ITtsCallback
import com.localkey.ai.Qwen3PromptBuilder
import com.localkey.ai.TtsVoiceCatalog
import com.localkey.storage.tts.TtsPreferences

/**
 * Floating translucent mini-reader triggered from Android's text selection menu (PROCESS_TEXT)
 * or Share sheet (ACTION_SEND) so hard passages can be read aloud or simplified without
 * needing a text input box.
 */
class ProcessTextReaderActivity : ComponentActivity() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var ttsPrefs: TtsPreferences

    private var aiService: ILocalAiService? = null
    private var isBound = false
    private var activeSpeakToken = 0L
    private var activeSimplifyToken = 0L

    private var originalText by mutableStateOf("")
    private var simplifiedText by mutableStateOf<String?>(null)
    private var streamingSimplified by mutableStateOf("")
    private var showSimplifiedTab by mutableStateOf(false)
    private var isSimplifying by mutableStateOf(false)
    private var speechSpeed by mutableFloatStateOf(1.0f)
    private var voiceId by mutableStateOf(TtsPreferences.DEFAULT_VOICE_ID)
    private var showVoicePicker by mutableStateOf(false)

    private var ttsPhase by mutableStateOf("connecting")
    private var currentSegment by mutableIntStateOf(0)
    private var totalSegments by mutableIntStateOf(1)
    private var activeSegmentPreview by mutableStateOf("")
    private var isPlaying by mutableStateOf(false)
    private var statusMessage by mutableStateOf<String?>(null)

    private val aiConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            aiService = ILocalAiService.Stub.asInterface(service)
            if (originalText.isNotBlank() && !isSimplifying) {
                speakCurrentTabText()
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            aiService = null
            isPlaying = false
            ttsPhase = "error"
            statusMessage = "AI service disconnected"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ttsPrefs = TtsPreferences(this)
        voiceId = ttsPrefs.getSelectedVoiceId()
        speechSpeed = ttsPrefs.getSpeechSpeed()

        val extracted = extractTextFromIntent(intent)
        if (extracted.isBlank()) {
            finish()
            return
        }
        originalText = extracted
        bindAiService()

        setContent {
            val obsidianScheme = darkColorScheme(
                primary = Color(0xFF3B6FF5),
                surface = Color(0xFF171A22),
                background = Color(0xFF12141A),
                onSurface = Color(0xFFF2F4F8),
                onBackground = Color(0xFFF2F4F8)
            )
            MaterialTheme(colorScheme = obsidianScheme) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { finishReader() },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 14.dp)
                            .navigationBarsPadding()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {},
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF171A22),
                        tonalElevation = 8.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "LocalKey Reader",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFF2F4F8)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${TtsVoiceCatalog.shortLabel(voiceId)} ▾",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (showVoicePicker) Color.White else Color(0xFFF2F4F8),
                                        modifier = Modifier
                                            .background(
                                                if (showVoicePicker) Color(0xFF3B6FF5) else Color(0xFF232834),
                                                RoundedCornerShape(6.dp)
                                            )
                                            .clickable { showVoicePicker = !showVoicePicker }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                    Text(
                                        text = TtsPreferences.formatSpeed(speechSpeed),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFF8AB4F8),
                                        modifier = Modifier
                                            .background(Color(0xFF232834), RoundedCornerShape(6.dp))
                                            .clickable { cycleSpeedAndReplay() }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            if (showVoicePicker) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TtsVoiceCatalog.voices.forEach { profile ->
                                        val isSelected = profile.id.equals(voiceId, ignoreCase = true)
                                        Text(
                                            text = profile.shortLabel,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSelected) Color.White else Color(0xFFCBD5E1),
                                            modifier = Modifier
                                                .background(
                                                    if (isSelected) Color(0xFF3B6FF5) else Color(0xFF232834),
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable { selectVoiceAndReplay(profile.id) }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val origSelected = !showSimplifiedTab
                                val simpSelected = showSimplifiedTab
                                ReaderTabPill(
                                    label = "Original",
                                    selected = origSelected,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    showSimplifiedTab = false
                                    speakCurrentTabText()
                                }
                                ReaderTabPill(
                                    label = if (isSimplifying) "Simplifying..." else "✨ Simplified",
                                    selected = simpSelected,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    activateSimplifiedTab()
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = formatStatusLine(),
                                    fontSize = 12.sp,
                                    color = if (ttsPhase == "error") Color(0xFFF87171) else Color(0xFF9BA3B4),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isSimplifying || ttsPhase == "connecting" || ttsPhase == "preparing" || ttsPhase == "generating") {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                } else {
                                    val fraction = if (totalSegments > 0) {
                                        (currentSegment.toFloat() / totalSegments.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    LinearProgressIndicator(
                                        progress = { if (ttsPhase == "finished") 1f else fraction },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            if (activeSegmentPreview.isNotBlank() && isPlaying) {
                                Text(
                                    text = "Now: \"$activeSegmentPreview\"",
                                    fontSize = 12.sp,
                                    color = Color(0xFF8AB4F8),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            val displayBody = when {
                                showSimplifiedTab && isSimplifying -> streamingSimplified.ifBlank { "Simplifying locally with Qwen 3..." }
                                showSimplifiedTab -> simplifiedText ?: "Tap Simplified to rewrite into plain English."
                                else -> originalText
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 64.dp, max = 180.dp)
                                    .background(Color(0xFF12141A), RoundedCornerShape(10.dp))
                                    .verticalScroll(rememberScrollState())
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = displayBody,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    color = Color(0xFFF2F4F8)
                                )
                            }

                            Spacer(modifier = Modifier.height(2.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { finishReader() },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Close")
                                }
                                Button(
                                    onClick = {
                                        if (isPlaying) {
                                            stopCurrentSpeech()
                                        } else {
                                            speakCurrentTabText()
                                        }
                                    },
                                    enabled = !isSimplifying,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isPlaying) Color(0xFF334155) else Color(0xFF3B6FF5)
                                    ),
                                    modifier = Modifier.weight(1.4f)
                                ) {
                                    Text(if (isPlaying) "■ Stop" else "▶ Read Aloud")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        voiceId = ttsPrefs.getSelectedVoiceId()
        speechSpeed = ttsPrefs.getSpeechSpeed()
        showVoicePicker = false
        val extracted = extractTextFromIntent(intent)
        if (extracted.isNotBlank()) {
            stopCurrentSpeech()
            activeSimplifyToken += 1L
            isSimplifying = false
            originalText = extracted
            simplifiedText = null
            streamingSimplified = ""
            showSimplifiedTab = false
            speakCurrentTabText()
        }
    }

    override fun onDestroy() {
        activeSpeakToken += 1L
        activeSimplifyToken += 1L
        runCatching { aiService?.stopSpeaking() }
        runCatching { aiService?.cancelTextGeneration() }
        if (isBound) {
            runCatching { unbindService(aiConnection) }
            isBound = false
        }
        super.onDestroy()
    }

    private fun extractTextFromIntent(src: Intent?): String {
        if (src == null) return ""
        val processText = src.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
        val sharedText = src.getStringExtra(Intent.EXTRA_TEXT)
        return (processText ?: sharedText).orEmpty().trim()
    }

    private fun bindAiService() {
        val intent = Intent().apply {
            component = ComponentName(packageName, "com.localkey.ai.LocalAiService")
        }
        isBound = runCatching {
            bindService(intent, aiConnection, Context.BIND_AUTO_CREATE)
        }.getOrDefault(false)
    }

    private fun speakCurrentTabText() {
        val textToSpeak = if (showSimplifiedTab) {
            simplifiedText.orEmpty()
        } else {
            originalText
        }
        if (textToSpeak.isBlank()) return

        val service = aiService
        if (service == null) {
            ttsPhase = "connecting"
            statusMessage = "Connecting to local AI service..."
            return
        }

        val token = ++activeSpeakToken
        ttsPhase = "preparing"
        statusMessage = null
        currentSegment = 0
        totalSegments = 1
        activeSegmentPreview = ""
        isPlaying = true

        service.speakTextAtSpeed(textToSpeak, voiceId, speechSpeed, object : ITtsCallback.Stub() {
            override fun onProgress(phase: String?, segmentIdx: Int, total: Int, segText: String?) {
                mainHandler.post {
                    if (token != activeSpeakToken) return@post
                    ttsPhase = phase.orEmpty().ifBlank { "speaking" }
                    currentSegment = segmentIdx
                    totalSegments = total.coerceAtLeast(1)
                    if (!segText.isNullOrBlank()) {
                        activeSegmentPreview = segText
                    }
                }
            }

            override fun onPlaybackStarted() {
                mainHandler.post {
                    if (token == activeSpeakToken) isPlaying = true
                }
            }

            override fun onPlaybackFinished() {
                mainHandler.post {
                    if (token != activeSpeakToken) return@post
                    isPlaying = false
                    ttsPhase = "finished"
                    currentSegment = totalSegments
                }
            }

            override fun onError(code: Int, message: String?) {
                mainHandler.post {
                    if (token != activeSpeakToken) return@post
                    isPlaying = false
                    ttsPhase = "error"
                    statusMessage = message ?: "TTS unavailable"
                }
            }
        })
    }

    private fun activateSimplifiedTab() {
        showSimplifiedTab = true
        val existing = simplifiedText
        if (!existing.isNullOrBlank()) {
            speakCurrentTabText()
            return
        }
        if (isSimplifying) return

        val service = aiService
        if (service == null) {
            statusMessage = "AI service connecting..."
            return
        }

        stopCurrentSpeech()
        val reqToken = ++activeSimplifyToken
        isSimplifying = true
        streamingSimplified = ""
        statusMessage = null

        val buf = StringBuilder()
        service.simplifyText(originalText, object : ITextAiCallback.Stub() {
            override fun onTokenChunk(token: String?) {
                if (token.isNullOrEmpty()) return
                buf.append(token)
                val clean = Qwen3PromptBuilder.stripThinkTags(buf.toString())
                mainHandler.post {
                    if (reqToken == activeSimplifyToken && clean.isNotEmpty()) {
                        streamingSimplified = clean
                    }
                }
            }

            override fun onCompleted(fullText: String?) {
                val cleaned = Qwen3PromptBuilder.stripThinkTags(fullText.orEmpty())
                mainHandler.post {
                    if (reqToken != activeSimplifyToken) return@post
                    isSimplifying = false
                    if (cleaned.isEmpty()) {
                        ttsPhase = "error"
                        statusMessage = "Could not simplify text"
                        return@post
                    }
                    simplifiedText = cleaned
                    if (showSimplifiedTab) {
                        speakCurrentTabText()
                    }
                }
            }

            override fun onError(code: Int, message: String?) {
                mainHandler.post {
                    if (reqToken != activeSimplifyToken) return@post
                    isSimplifying = false
                    ttsPhase = "error"
                    statusMessage = message ?: "Qwen simplify unavailable"
                }
            }
        })
    }

    private fun cycleSpeedAndReplay() {
        val next = TtsPreferences.nextSpeed(speechSpeed)
        speechSpeed = next
        ttsPrefs.setSpeechSpeed(next)
        if (!isSimplifying) {
            speakCurrentTabText()
        }
    }

    private fun selectVoiceAndReplay(newVoiceId: String) {
        voiceId = newVoiceId
        ttsPrefs.setSelectedVoiceId(newVoiceId)
        showVoicePicker = false
        if (!isSimplifying) {
            speakCurrentTabText()
        }
    }

    private fun stopCurrentSpeech() {
        activeSpeakToken += 1L
        runCatching { aiService?.stopSpeaking() }
        isPlaying = false
        if (ttsPhase != "error" && ttsPhase != "finished") {
            ttsPhase = "stopped"
        }
    }

    private fun finishReader() {
        stopCurrentSpeech()
        activeSimplifyToken += 1L
        runCatching { aiService?.cancelTextGeneration() }
        finish()
    }

    private fun formatStatusLine(): String {
        if (!statusMessage.isNullOrBlank()) return statusMessage!!
        if (isSimplifying) return "Simplifying locally with Qwen 3..."
        return when (ttsPhase) {
            "connecting" -> "Connecting to offline TTS..."
            "preparing" -> "Preparing speech..."
            "generating" -> if (totalSegments > 1) "Generating $currentSegment / $totalSegments..." else "Generating..."
            "speaking" -> if (totalSegments > 1) "Speaking segment $currentSegment / $totalSegments" else "Speaking..."
            "finished" -> "Finished reading ✓"
            "stopped" -> "Paused / Stopped"
            else -> "Ready"
        }
    }
}

@androidx.compose.runtime.Composable
private fun ReaderTabPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (selected) Color(0xFF3B6FF5) else Color(0xFF232834)
    val fg = if (selected) Color.White else Color(0xFF9BA3B4)
    Box(
        modifier = modifier
            .background(bg, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp, horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
