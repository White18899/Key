package com.localkey.ime

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.content.ContextCompat
import com.localkey.ai.ILocalAiService
import com.localkey.ai.ISttCallback
import com.localkey.ai.ITextAiCallback
import com.localkey.ai.ITtsCallback
import com.localkey.ai.LlmProfile
import com.localkey.ai.SttMode
import com.localkey.ime.ai.PendingAiEdit
import com.localkey.ime.clipboard.ClipboardWatcher
import com.localkey.ime.layout.EnterAction
import com.localkey.ime.layout.KeyboardInputController
import com.localkey.ime.layout.KeyboardPage
import com.localkey.ime.security.InputSecurityGuard
import com.localkey.ime.spell.SuggestionCandidate
import com.localkey.ime.spell.SymSpellEngine
import com.localkey.ime.ui.KeyboardCallbacks
import com.localkey.ime.ui.KeyboardThemePalette
import com.localkey.ime.ui.LocalKeyKeyboardView
import com.localkey.storage.crypto.AndroidKeystoreCipherProvider
import com.localkey.storage.history.HistoryEntryType
import com.localkey.storage.history.LocalHistoryRepository
import com.localkey.storage.ime.ImePreferences
import com.localkey.storage.ngram.EncryptedNgramPersistence
import com.localkey.storage.ngram.NgramSnapshot
import com.localkey.storage.tts.TtsPreferences
import java.io.File
import java.util.concurrent.Executors

/**
 * Main InputMethodService running in the lean IME process.
 * Executes SymSpell+KenLM suggestions on a pinned worker thread (<5 ms)
 * and delegates heavy LLM/STT/TTS execution over AIDL to `:ai` (LocalAiService).
 */
class LocalKeyImeService : InputMethodService(), KeyboardCallbacks {

    private val controller = KeyboardInputController()
    private val spellEngine = SymSpellEngine()
    private val spellExecutor = Executors.newSingleThreadExecutor()
    private val storageExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var historyRepository: LocalHistoryRepository
    private lateinit var ngramPersistence: EncryptedNgramPersistence
    private lateinit var ttsPreferences: TtsPreferences
    private lateinit var imePreferences: ImePreferences
    private var clipboardWatcher: ClipboardWatcher? = null

    @Volatile
    private var dictionariesLoaded = false

    private var keyboardView: LocalKeyKeyboardView? = null
    private var aiService: ILocalAiService? = null
    private var isBound = false
    private var manualIncognito = false
    private var pendingAiEdit: PendingAiEdit? = null
    private var appliedAiEdit: PendingAiEdit? = null
    private var activeSttMode: SttMode = SttMode.ZIPFORMER_STREAMING
    private var isMicListening: Boolean = false
    private var lastVoicePartial: String = ""

    private val aiConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            aiService = ILocalAiService.Stub.asInterface(service)
            refreshStatusBanner()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            aiService = null
            pendingAiEdit = null
            mainHandler.post {
                keyboardView?.clearAiPreview()
                refreshStatusBanner("AI service restarted — reconnecting...")
            }
            bindAiService()
        }
    }

    override fun onCreate() {
        super.onCreate()
        historyRepository = LocalHistoryRepository.getInstance(this)
        ttsPreferences = TtsPreferences(this)
        imePreferences = ImePreferences(this)
        ngramPersistence = EncryptedNgramPersistence(
            File(filesDir, "ngram_stats.bin"),
            AndroidKeystoreCipherProvider()
        )
        clipboardWatcher = ClipboardWatcher(
            context = this,
            repository = historyRepository,
            executor = storageExecutor,
            isSensitiveProvider = { isSensitiveContext() }
        ).also { it.start() }

        loadDictionariesAsync()
        bindAiService()
    }

    override fun onCreateInputView(): View {
        val view = LocalKeyKeyboardView(this, controller, this)
        keyboardView = view
        applyVisualPreferences(currentInputEditorInfo)
        refreshStatusBanner()
        refreshSuggestionsAsync()
        return view
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val before = currentInputConnection?.getTextBeforeCursor(128, 0)?.toString()
        controller.onContextStart(before)
        applyVisualPreferences(info)
        refreshStatusBanner()
        refreshSuggestionsAsync()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        controller.clearPendingUndo()
        keyboardView?.exitEmojiSearch()
        keyboardView?.hideTransientBanner()
        if (isMicListening) {
            isMicListening = false
            runCatching { aiService?.stopListening() }
            runCatching { currentInputConnection?.finishComposingText() }
        }
        runCatching { aiService?.stopSpeaking() }
        savePersonalNgramsAndPruneAsync()
    }

    override fun onDestroy() {
        clipboardWatcher?.stop()
        savePersonalNgramsAndPruneAsync()
        spellExecutor.shutdownNow()
        storageExecutor.shutdown()
        if (isBound) {
            runCatching { unbindService(aiConnection) }
            isBound = false
        }
        super.onDestroy()
    }

    // --- KeyboardCallbacks ---

    override fun onCommitChar(text: String) {
        if (keyboardView?.isEmojiSearchActive() == true) {
            keyboardView?.handleEmojiSearchChar(text)
            return
        }
        val ic = currentInputConnection ?: return
        ic.commitText(text, 1)
        controller.onCharacterCommitted()
        if (controller.currentPage == KeyboardPage.QWERTY) {
            keyboardView?.syncShiftVisuals()
        }
        keyboardView?.showSuggestionStrip()
        refreshSuggestionsAsync()
    }

    override fun onCommitEmoji(emoji: String) {
        val ic = currentInputConnection ?: return
        ic.commitText(emoji, 1)
        if (!isSensitiveContext()) {
            imePreferences.recordRecentEmoji(emoji)
            keyboardView?.updateRecentEmojis(imePreferences.getRecentEmojis())
        }
    }

    override fun onBackspace() {
        if (keyboardView?.isEmojiSearchActive() == true) {
            keyboardView?.handleEmojiSearchBackspace()
            return
        }
        val ic = currentInputConnection ?: return
        val undo = controller.consumeAutoCorrectUndo()
        if (undo != null) {
            val before = ic.getTextBeforeCursor(undo.correctedWordWithTrailing.length, 0)?.toString()
            if (before == undo.correctedWordWithTrailing) {
                ic.deleteSurroundingText(undo.correctedWordWithTrailing.length, 0)
                ic.commitText(undo.originalWord, 1)
                refreshSuggestionsAsync()
                return
            }
        }
        ic.deleteSurroundingText(1, 0)
        refreshSuggestionsAsync()
    }

    override fun onBackspaceWord() {
        val ic = currentInputConnection ?: return
        controller.clearPendingUndo()
        val before = ic.getTextBeforeCursor(64, 0)?.toString().orEmpty()
        val deleteCount = KeyboardInputController.previousWordDeleteCount(before)
        if (deleteCount > 0) {
            ic.deleteSurroundingText(deleteCount, 0)
        }
        refreshSuggestionsAsync()
    }

    override fun onSpaceTap() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(128, 0)?.toString().orEmpty()
        val wordCtx = KeyboardInputController.extractWordContext(before)
        val allowLearning = !isSensitiveContext()

        if (wordCtx.currentWord.isNotEmpty() && dictionariesLoaded && allowLearning) {
            val correction = spellEngine.bestAutoCorrection(wordCtx.currentWord, wordCtx.previousWord)
            if (correction != null && correction != wordCtx.currentWord) {
                ic.deleteSurroundingText(wordCtx.currentWord.length, 0)
                val replacementWithSpace = "$correction "
                ic.commitText(replacementWithSpace, 1)
                controller.recordAutoCorrect(wordCtx.currentWord, replacementWithSpace)
                spellEngine.recordCommittedWord(wordCtx.previousWord, correction, allowLearning = true)
                refreshSuggestionsAsync()
                return
            }
        }

        if (wordCtx.currentWord.isNotEmpty()) {
            spellEngine.recordCommittedWord(wordCtx.previousWord, wordCtx.currentWord, allowLearning)
        }
        controller.clearPendingUndo()
        ic.commitText(" ", 1)
        refreshSuggestionsAsync()
    }

    override fun onMoveCursor(steps: Int) {
        controller.clearPendingUndo()
        val keyCode = if (steps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        repeat(kotlin.math.abs(steps).coerceAtMost(8)) {
            sendDownUpKeyEvents(keyCode)
        }
    }

    override fun onEnter() {
        controller.clearPendingUndo()
        val ic = currentInputConnection ?: return
        val editorInfo = currentInputEditorInfo
        val action = editorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
            ?: EditorInfo.IME_ACTION_NONE
        val draftBeforeEnter = currentInputConnection?.getTextBeforeCursor(512, 0)?.toString().orEmpty()
        val sensitive = isSensitiveContext()
        if (!sensitive && draftBeforeEnter.isNotBlank()) {
            storageExecutor.execute {
                historyRepository.save(HistoryEntryType.TYPED, draftBeforeEnter, isSensitiveContext = false)
            }
        }
        if (editorInfo != null &&
            action != EditorInfo.IME_ACTION_NONE &&
            action != EditorInfo.IME_ACTION_UNSPECIFIED &&
            (editorInfo.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0
        ) {
            ic.performEditorAction(action)
        } else {
            ic.commitText("\n", 1)
        }
        controller.onContextStart("\n")
        keyboardView?.syncShiftVisuals()
        refreshSuggestionsAsync()
    }

    override fun onShiftTap() {
        controller.onShiftTap()
        keyboardView?.syncShiftVisuals()
    }

    override fun onSwitchPage(page: KeyboardPage) {
        controller.setPage(page)
        keyboardView?.refreshLayout()
    }

    override fun onSuggestionPicked(candidate: SuggestionCandidate) {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(128, 0)?.toString().orEmpty()
        val wordCtx = KeyboardInputController.extractWordContext(before)

        if (wordCtx.currentWord.isNotEmpty()) {
            ic.deleteSurroundingText(wordCtx.currentWord.length, 0)
        }
        val committed = "${candidate.text} "
        ic.commitText(committed, 1)
        spellEngine.recordCommittedWord(wordCtx.previousWord, candidate.text, !isSensitiveContext())
        controller.onCharacterCommitted()
        keyboardView?.syncShiftVisuals()
        refreshSuggestionsAsync()
    }

    override fun onToggleLlmProfile() {
        val current = runCatching { aiService?.activeLlmProfile }.getOrNull()
        val next = if (current == LlmProfile.QUALITY_1_7B.id) {
            LlmProfile.FAST_0_6B.id
        } else {
            LlmProfile.QUALITY_1_7B.id
        }
        runCatching { aiService?.setLlmProfile(next) }
        refreshStatusBanner()
    }

    override fun onActionFixGrammar() {
        if (isSensitiveContext()) {
            refreshStatusBanner("AI disabled in password / incognito field")
            return
        }
        val draft = currentInputConnection?.getTextBeforeCursor(512, 0)?.toString().orEmpty()
        if (draft.isBlank()) {
            refreshStatusBanner("Type text first to fix grammar")
            return
        }
        aiService?.fixGrammar(draft, object : ITextAiCallback.Stub() {
            override fun onTokenChunk(token: String?) {}
            override fun onCompleted(fullText: String?) {
                val result = fullText?.trim().orEmpty()
                if (result.isEmpty()) return
                val edit = PendingAiEdit(draft, result, "Grammar")
                pendingAiEdit = edit
                storageExecutor.execute {
                    historyRepository.save(
                        HistoryEntryType.AI_EDIT,
                        "$draft -> $result",
                        isSensitiveContext = isSensitiveContext()
                    )
                }
                mainHandler.post {
                    keyboardView?.showAiPreview(edit)
                }
            }
            override fun onError(code: Int, message: String?) {
                mainHandler.post { refreshStatusBanner(message ?: "AI unavailable") }
            }
        })
    }

    override fun onActionSuggestReplies() {
        if (isSensitiveContext()) {
            refreshStatusBanner("AI disabled in password / incognito field")
            return
        }
        storageExecutor.execute {
            val latestClip = historyRepository.list(HistoryEntryType.CLIPBOARD, limit = 1)
                .firstOrNull()?.text
            val contextMessage = latestClip
                ?: currentInputConnection?.getTextBeforeCursor(256, 0)?.toString()?.takeIf { it.isNotBlank() }
                ?: "Hey, are you free later?"
            val currentDraft = if (latestClip != null) {
                currentInputConnection?.getTextBeforeCursor(128, 0)?.toString().orEmpty()
            } else {
                ""
            }

            aiService?.suggestReplies(contextMessage, currentDraft, object : ITextAiCallback.Stub() {
                override fun onTokenChunk(token: String?) {}
                override fun onCompleted(fullText: String?) {
                    val chips = fullText?.lineSequence()
                        ?.map { it.trim() }
                        ?.filter { it.isNotEmpty() }
                        ?.take(3)
                        ?.map { SuggestionCandidate(it, 0, 10.0, isCorrection = false) }
                        ?.toList()
                        .orEmpty()
                    mainHandler.post {
                        if (chips.isNotEmpty()) {
                            keyboardView?.clearAiPreview()
                            keyboardView?.showSuggestionStrip()
                            keyboardView?.updateSuggestions(chips, typingActive = true)
                            refreshStatusBanner("Reply chips ready")
                        }
                    }
                }
                override fun onError(code: Int, message: String?) {
                    mainHandler.post { refreshStatusBanner(message ?: "AI unavailable") }
                }
            })
        }
    }

    override fun onActionRewriteTone(tone: String) {
        if (isSensitiveContext()) {
            refreshStatusBanner("AI disabled in password / incognito field")
            return
        }
        val draft = currentInputConnection?.getTextBeforeCursor(512, 0)?.toString().orEmpty()
        if (draft.isBlank()) {
            refreshStatusBanner("Type text first to rewrite tone")
            return
        }
        aiService?.rewriteTone(draft, tone, object : ITextAiCallback.Stub() {
            override fun onTokenChunk(token: String?) {}
            override fun onCompleted(fullText: String?) {
                val result = fullText?.trim().orEmpty()
                if (result.isEmpty()) return
                val edit = PendingAiEdit(draft, result, "Tone ($tone)")
                pendingAiEdit = edit
                storageExecutor.execute {
                    historyRepository.save(
                        HistoryEntryType.AI_EDIT,
                        "$draft -> $result",
                        isSensitiveContext = isSensitiveContext()
                    )
                }
                mainHandler.post {
                    keyboardView?.showAiPreview(edit)
                }
            }
            override fun onError(code: Int, message: String?) {
                mainHandler.post { refreshStatusBanner(message ?: "AI unavailable") }
            }
        })
    }

    override fun onActionApplyAiEdit() {
        val edit = pendingAiEdit ?: return
        val ic = currentInputConnection ?: return
        val currentBefore = ic.getTextBeforeCursor(edit.originalText.length, 0)?.toString()
        if (currentBefore == edit.originalText) {
            ic.deleteSurroundingText(edit.originalText.length, 0)
            ic.commitText(edit.proposedText, 1)
            appliedAiEdit = edit
            pendingAiEdit = null
            keyboardView?.showUndoAiOption(edit)
        } else {
            ic.commitText(edit.proposedText, 1)
            pendingAiEdit = null
            keyboardView?.clearAiPreview()
        }
        refreshSuggestionsAsync()
    }

    override fun onActionUndoAiEdit() {
        val applied = appliedAiEdit ?: return
        val ic = currentInputConnection ?: return
        val currentBefore = ic.getTextBeforeCursor(applied.proposedText.length, 0)?.toString()
        if (currentBefore == applied.proposedText) {
            ic.deleteSurroundingText(applied.proposedText.length, 0)
            ic.commitText(applied.originalText, 1)
        }
        appliedAiEdit = null
        keyboardView?.clearAiPreview()
        refreshStatusBanner("Reverted ${applied.label}")
        refreshSuggestionsAsync()
    }

    override fun onActionDiscardAiEdit() {
        pendingAiEdit = null
        appliedAiEdit = null
        keyboardView?.clearAiPreview()
        refreshStatusBanner()
    }

    override fun onActionMic() {
        val hasPerm = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            refreshStatusBanner("Grant microphone permission to dictate")
            runCatching {
                val intent = Intent().apply {
                    component = ComponentName(packageName, "com.localkey.app.MicPermissionActivity")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            }
            return
        }

        controller.setPage(KeyboardPage.VOICE)
        isMicListening = true
        lastVoicePartial = ""
        keyboardView?.updateVoiceState(activeSttMode.displayName, isListening = true, isSpeaking = false, partialText = "")
        keyboardView?.refreshLayout()

        aiService?.startListening(activeSttMode.id, object : ISttCallback.Stub() {
            override fun onAudioLevel(rms: Float) {
                mainHandler.post { keyboardView?.updateVoiceAudioLevel(rms) }
            }

            override fun onSpeechStateChanged(speaking: Boolean) {
                mainHandler.post {
                    keyboardView?.updateVoiceState(
                        activeSttMode.displayName,
                        isListening = isMicListening,
                        isSpeaking = speaking,
                        partialText = lastVoicePartial
                    )
                }
            }

            override fun onPartialText(text: String?) {
                val clean = text?.trim().orEmpty()
                if (clean.isEmpty()) return
                lastVoicePartial = clean
                mainHandler.post {
                    currentInputConnection?.setComposingText(clean, 1)
                    keyboardView?.updateVoiceState(
                        activeSttMode.displayName,
                        isListening = isMicListening,
                        isSpeaking = true,
                        partialText = clean
                    )
                }
            }

            override fun onFinalText(text: String?) {
                val finalClean = text?.trim().orEmpty()
                isMicListening = false
                mainHandler.post {
                    val ic = currentInputConnection
                    if (finalClean.isNotEmpty() && ic != null) {
                        ic.commitText("$finalClean ", 1)
                        val sensitive = isSensitiveContext()
                        if (!sensitive) {
                            storageExecutor.execute {
                                historyRepository.save(HistoryEntryType.VTT, finalClean, isSensitiveContext = false)
                            }
                        }
                    } else {
                        ic?.finishComposingText()
                    }
                    controller.setPage(KeyboardPage.QWERTY)
                    keyboardView?.updateVoiceState(activeSttMode.displayName, isListening = false, isSpeaking = false, partialText = "")
                    keyboardView?.refreshLayout()
                    refreshSuggestionsAsync()
                }
            }

            override fun onError(code: Int, message: String?) {
                isMicListening = false
                mainHandler.post {
                    currentInputConnection?.finishComposingText()
                    keyboardView?.updateVoiceState(
                        activeSttMode.displayName,
                        isListening = false,
                        isSpeaking = false,
                        partialText = message ?: "Voice error"
                    )
                    refreshStatusBanner(message ?: "Voice unavailable")
                }
            }
        })
    }

    override fun onActionStopMic() {
        isMicListening = false
        runCatching { aiService?.stopListening() }
    }

    override fun onActionCancelMic() {
        isMicListening = false
        runCatching { aiService?.stopListening() }
        currentInputConnection?.setComposingText("", 1)
        currentInputConnection?.finishComposingText()
        lastVoicePartial = ""
        controller.setPage(KeyboardPage.QWERTY)
        keyboardView?.refreshLayout()
        refreshStatusBanner()
    }

    override fun onToggleSttMode() {
        val next = if (activeSttMode == SttMode.ZIPFORMER_STREAMING) {
            SttMode.WHISPER_SMALL
        } else {
            SttMode.ZIPFORMER_STREAMING
        }
        activeSttMode = next
        if (isMicListening) {
            onActionStopMic()
            onActionMic()
        } else {
            keyboardView?.updateVoiceState(activeSttMode.displayName, isListening = false, isSpeaking = false, partialText = lastVoicePartial)
            keyboardView?.refreshLayout()
        }
    }

    override fun onActionSpeak() {
        val voiceId = ttsPreferences.getSelectedVoiceId()
        val draft = currentInputConnection?.getTextBeforeCursor(512, 0)?.toString().orEmpty()
        if (draft.isBlank()) {
            refreshStatusBanner("Type text to read aloud ($voiceId)")
            return
        }
        aiService?.speakText(draft, voiceId, object : ITtsCallback.Stub() {
            override fun onPlaybackStarted() {
                mainHandler.post { refreshStatusBanner("Speaking ($voiceId)...") }
            }
            override fun onPlaybackFinished() {
                val mode = if (ttsPreferences.isReplayCacheEnabled()) "replay cache" else "zero-disk stream"
                mainHandler.post { refreshStatusBanner("TTS finished ($mode)") }
            }
            override fun onError(code: Int, message: String?) {
                mainHandler.post { refreshStatusBanner(message ?: "TTS unavailable") }
            }
        })
    }

    override fun onToggleIncognito() {
        manualIncognito = !manualIncognito
        if (manualIncognito) {
            controller.clearPendingUndo()
        }
        refreshStatusBanner(if (manualIncognito) "Incognito ON — history & learning paused" else "Incognito OFF")
    }

    override fun onOpenSettings() {
        runCatching {
            val intent = Intent().apply {
                component = ComponentName(packageName, "com.localkey.app.MainActivity")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        }
    }

    override fun onOpenHistory(type: HistoryEntryType) {
        controller.setPage(KeyboardPage.CLIPBOARD)
        storageExecutor.execute {
            val items = historyRepository.list(type, limit = 30)
            mainHandler.post {
                keyboardView?.updateHistoryItems(type, items)
                keyboardView?.refreshLayout()
            }
        }
    }

    override fun onToggleHistoryPin(id: String, type: HistoryEntryType) {
        storageExecutor.execute {
            historyRepository.togglePin(id)
            val items = historyRepository.list(type, limit = 30)
            mainHandler.post { keyboardView?.updateHistoryItems(type, items) }
        }
    }

    override fun onDeleteHistoryItem(id: String, type: HistoryEntryType) {
        storageExecutor.execute {
            historyRepository.delete(id)
            val items = historyRepository.list(type, limit = 30)
            mainHandler.post { keyboardView?.updateHistoryItems(type, items) }
        }
    }

    override fun onClearHistoryType(type: HistoryEntryType) {
        storageExecutor.execute {
            historyRepository.clearType(type)
            val items = historyRepository.list(type, limit = 30)
            mainHandler.post { keyboardView?.updateHistoryItems(type, items) }
        }
    }

    private fun loadDictionariesAsync() {
        spellExecutor.execute {
            runCatching {
                assets.open("dicts/en_freq.txt").use { unigrams ->
                    assets.open("dicts/en_bigrams.txt").use { bigrams ->
                        spellEngine.loadFromStreams(unigrams, bigrams)
                    }
                }
                if (historyRepository.settings.isNgramLearningEnabled()) {
                    val snapshot = ngramPersistence.load()
                    spellEngine.importPersonalNgrams(snapshot.unigrams, snapshot.bigrams)
                }
                dictionariesLoaded = true
                mainHandler.post { refreshSuggestionsAsync() }
            }
        }
    }

    private fun savePersonalNgramsAndPruneAsync() {
        storageExecutor.execute {
            if (historyRepository.settings.isNgramLearningEnabled()) {
                val (unigrams, bigrams) = spellEngine.exportPersonalNgrams()
                if (unigrams.isNotEmpty() || bigrams.isNotEmpty()) {
                    ngramPersistence.save(NgramSnapshot(unigrams, bigrams))
                }
            }
            historyRepository.pruneExpired()
        }
    }

    private fun refreshSuggestionsAsync() {
        if (!dictionariesLoaded) return
        val before = currentInputConnection?.getTextBeforeCursor(128, 0)?.toString().orEmpty()
        val sensitive = isSensitiveContext()
        if (sensitive) {
            keyboardView?.updateSuggestions(emptyList(), typingActive = false)
            return
        }
        val wordCtx = KeyboardInputController.extractWordContext(before)
        val typingActive = before.isNotEmpty()
        spellExecutor.execute {
            val candidates = spellEngine.suggest(
                currentWord = wordCtx.currentWord,
                previousWord = wordCtx.previousWord,
                limit = 3
            )
            mainHandler.post {
                keyboardView?.updateSuggestions(candidates, typingActive = typingActive)
            }
        }
    }

    private fun bindAiService() {
        val intent = Intent().apply {
            component = ComponentName(packageName, "com.localkey.ai.LocalAiService")
        }
        isBound = runCatching {
            bindService(intent, aiConnection, Context.BIND_AUTO_CREATE)
        }.getOrDefault(false)
    }

    private fun isSensitiveContext(): Boolean =
        InputSecurityGuard.isSensitiveInput(currentInputEditorInfo, manualIncognito)

    private fun applyVisualPreferences(editorInfo: EditorInfo?) {
        val theme = imePreferences.getTheme()
        val palette = KeyboardThemePalette.forTheme(theme)
        runCatching {
            @Suppress("DEPRECATION")
            window?.window?.navigationBarColor = palette.background
        }
        keyboardView?.applyConfig(
            theme = theme,
            numberRowEnabled = imePreferences.isNumberRowEnabled(),
            action = EnterAction.fromEditorInfo(editorInfo),
            recents = imePreferences.getRecentEmojis()
        )
    }

    private fun refreshStatusBanner(overrideMessage: String? = null) {
        val profile = runCatching { aiService?.activeLlmProfile }.getOrNull() ?: LlmProfile.FAST_0_6B.id
        val llmLabel = if (profile == LlmProfile.QUALITY_1_7B.id) "1.7B" else "0.6B"
        val sensitive = isSensitiveContext()
        val transient = overrideMessage ?: if (sensitive) {
            "Incognito / Sensitive field — learning & AI paused"
        } else {
            null
        }
        keyboardView?.updateStatus(llmLabel, manualIncognito, transient)
    }
}
