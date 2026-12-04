package com.localkey.ime

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Color
import android.graphics.Typeface
import android.inputmethodservice.InputMethodService
import android.os.IBinder
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.localkey.ai.ILocalAiService
import com.localkey.ai.ITextAiCallback
import com.localkey.ai.ITtsCallback
import com.localkey.ai.LlmProfile
import com.localkey.ime.security.InputSecurityGuard

/**
 * Main InputMethodService running in the lean IME process.
 * Heavy AI execution is delegated over AIDL to `:ai` (LocalAiService).
 */
class LocalKeyImeService : InputMethodService() {

    private var aiService: ILocalAiService? = null
    private var isBound = false
    private var manualIncognito = false
    private var isShift = false
    private var statusBanner: TextView? = null
    private var modelToggleBtn: Button? = null
    private var incognitoBtn: Button? = null

    private val aiConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            aiService = ILocalAiService.Stub.asInterface(service)
            updateToolbarStatus()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            aiService = null
        }
    }

    override fun onCreate() {
        super.onCreate()
        bindAiService()
    }

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#181A20"))
            setPadding(dp(6), dp(6), dp(6), dp(10))
        }

        statusBanner = TextView(this).apply {
            setTextColor(Color.parseColor("#A7B0C0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(dp(6), dp(2), dp(6), dp(4))
            text = "LocalKey Offline AI Ready"
        }
        root.addView(statusBanner)

        root.addView(buildAiToolbar())

        val rows = listOf(
            listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
            listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
            listOf("SHIFT", "z", "x", "c", "v", "b", "n", "m", "DEL"),
            listOf("123", "SPACE", ".", "ENTER")
        )

        rows.forEach { rowKeys ->
            root.addView(buildKeyRow(rowKeys))
        }

        updateToolbarStatus()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        updateToolbarStatus()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        // Signal `:ai` to enforce TTS cache limits when keyboard hides.
        runCatching { aiService?.stopSpeaking() }
    }

    override fun onDestroy() {
        if (isBound) {
            runCatching { unbindService(aiConnection) }
            isBound = false
        }
        super.onDestroy()
    }

    private fun bindAiService() {
        val intent = Intent().apply {
            component = ComponentName(packageName, "com.localkey.ai.LocalAiService")
        }
        isBound = runCatching {
            bindService(intent, aiConnection, Context.BIND_AUTO_CREATE)
        }.getOrDefault(false)
    }

    private fun buildAiToolbar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }

        modelToggleBtn = toolbarButton("0.6B") {
            val current = runCatching { aiService?.activeLlmProfile }.getOrNull()
            val next = if (current == LlmProfile.QUALITY_1_7B.id) {
                LlmProfile.FAST_0_6B.id
            } else {
                LlmProfile.QUALITY_1_7B.id
            }
            runCatching { aiService?.setLlmProfile(next) }
            updateToolbarStatus()
        }

        val grammarBtn = toolbarButton("Fix") { triggerGrammarFix() }
        val replyBtn = toolbarButton("Reply") { triggerReplySuggestions() }
        val speakBtn = toolbarButton("TTS") { triggerTtsSpeak() }

        incognitoBtn = toolbarButton("Priv") {
            manualIncognito = !manualIncognito
            updateToolbarStatus()
        }

        listOfNotNull(modelToggleBtn, grammarBtn, replyBtn, speakBtn, incognitoBtn).forEach { btn ->
            bar.addView(
                btn,
                LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                    setMargins(dp(2), 0, dp(2), 0)
                }
            )
        }
        return bar
    }

    private fun buildKeyRow(keys: List<String>): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, dp(3))
        }

        keys.forEach { key ->
            val weight = when (key) {
                "SPACE" -> 4.2f
                "SHIFT", "DEL", "ENTER" -> 1.5f
                else -> 1f
            }
            val btn = Button(this).apply {
                text = when (key) {
                    "SPACE" -> "Space"
                    "SHIFT" -> "⇧"
                    "DEL" -> "⌫"
                    "ENTER" -> "↵"
                    else -> if (isShift) key.uppercase() else key
                }
                isAllCaps = false
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setBackgroundColor(Color.parseColor("#2A2E39"))
                setPadding(0, 0, 0, 0)
                setOnClickListener { handleKeyPress(key) }
            }
            row.addView(
                btn,
                LinearLayout.LayoutParams(0, dp(46), weight).apply {
                    setMargins(dp(2), 0, dp(2), 0)
                }
            )
        }
        return row
    }

    private fun handleKeyPress(key: String) {
        val ic = currentInputConnection ?: return
        when (key) {
            "SHIFT" -> {
                isShift = !isShift
                setInputView(onCreateInputView())
            }
            "DEL" -> ic.deleteSurroundingText(1, 0)
            "SPACE" -> ic.commitText(" ", 1)
            "ENTER" -> ic.commitText("\n", 1)
            "123" -> Toast.makeText(this, "Numeric layout coming in Phase 1", Toast.LENGTH_SHORT).show()
            else -> {
                val output = if (isShift) key.uppercase() else key
                ic.commitText(output, 1)
                if (isShift) {
                    isShift = false
                    setInputView(onCreateInputView())
                }
            }
        }
    }

    private fun triggerGrammarFix() {
        if (isSensitiveContext()) {
            statusBanner?.text = "AI disabled in password / incognito field"
            return
        }
        val ic = currentInputConnection ?: return
        val draft = ic.getTextBeforeCursor(512, 0)?.toString().orEmpty()
        if (draft.isBlank()) {
            statusBanner?.text = "Type some text first to fix grammar"
            return
        }
        aiService?.fixGrammar(draft, object : ITextAiCallback.Stub() {
            override fun onTokenChunk(token: String?) {}
            override fun onCompleted(fullText: String?) {
                statusBanner?.post {
                    statusBanner?.text = "Grammar ready: ${fullText?.take(48).orEmpty()}"
                }
            }
            override fun onError(code: Int, message: String?) {
                statusBanner?.post { statusBanner?.text = "AI error: $message" }
            }
        })
    }

    private fun triggerReplySuggestions() {
        if (isSensitiveContext()) {
            statusBanner?.text = "AI disabled in password / incognito field"
            return
        }
        aiService?.suggestReplies("Hey, free later?", "", object : ITextAiCallback.Stub() {
            override fun onTokenChunk(token: String?) {}
            override fun onCompleted(fullText: String?) {
                val first = fullText?.lineSequence()?.firstOrNull().orEmpty()
                statusBanner?.post { statusBanner?.text = "Reply chip: $first" }
            }
            override fun onError(code: Int, message: String?) {
                statusBanner?.post { statusBanner?.text = "AI error: $message" }
            }
        })
    }

    private fun triggerTtsSpeak() {
        val draft = currentInputConnection?.getTextBeforeCursor(256, 0)?.toString().orEmpty()
        if (draft.isBlank()) {
            statusBanner?.text = "Type text to read aloud (Kokoro af_heart)"
            return
        }
        aiService?.speakText(draft, "af_heart", object : ITtsCallback.Stub() {
            override fun onPlaybackStarted() {
                statusBanner?.post { statusBanner?.text = "Speaking via Kokoro (af_heart)..." }
            }
            override fun onPlaybackFinished() {
                statusBanner?.post { statusBanner?.text = "TTS finished (zero-disk stream)" }
            }
            override fun onError(code: Int, message: String?) {
                statusBanner?.post { statusBanner?.text = "TTS error: $message" }
            }
        })
    }

    private fun isSensitiveContext(): Boolean =
        InputSecurityGuard.isSensitiveInput(currentInputEditorInfo, manualIncognito)

    private fun updateToolbarStatus() {
        val profile = runCatching { aiService?.activeLlmProfile }.getOrNull() ?: LlmProfile.FAST_0_6B.id
        modelToggleBtn?.text = if (profile == LlmProfile.QUALITY_1_7B.id) "1.7B" else "0.6B"
        val sensitive = isSensitiveContext()
        incognitoBtn?.setBackgroundColor(
            if (manualIncognito) Color.parseColor("#6B3FA0") else Color.parseColor("#232834")
        )
        statusBanner?.text = when {
            sensitive -> "Incognito / Sensitive field — history & AI paused"
            aiService != null -> "Offline AI Ready ($profile)"
            else -> "Connecting to :ai service..."
        }
    }

    private fun toolbarButton(label: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setBackgroundColor(Color.parseColor("#232834"))
            setPadding(dp(4), 0, dp(4), 0)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { onClick() }
        }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
