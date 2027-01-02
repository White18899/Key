package com.localkey.ime

import android.Manifest
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.ImageView
import androidx.core.content.ContextCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import com.localkey.ai.ILocalAiService
import com.localkey.ai.ISttCallback
import com.localkey.ai.ITextAiCallback
import com.localkey.ai.ITtsCallback
import com.localkey.ai.LlmProfile
import com.localkey.ai.MathEvaluator
import com.localkey.ai.SttMode
import com.localkey.ime.ai.AiPreviewMode
import com.localkey.ime.ai.AiPreviewState
import com.localkey.ime.ai.AiPreviewStatus
import com.localkey.ime.ai.AiPromptEditor
import com.localkey.ime.ai.PendingAiEdit
import com.localkey.ime.ai.TextDiffUtil
import com.localkey.ime.clipboard.ClipboardAnalyzer
import com.localkey.ime.clipboard.ClipboardWatcher
import com.localkey.ime.clipboard.RecentScreenshot
import com.localkey.ime.clipboard.RecentScreenshotRepository
import com.localkey.ime.clipboard.ScreenshotAccessState
import com.localkey.ime.layout.EnterAction
import com.localkey.ime.layout.GesturePathDecoder
import com.localkey.ime.layout.KeyboardInputController
import com.localkey.ime.layout.KeyboardLayouts
import com.localkey.ime.layout.KeyboardPage
import com.localkey.ime.layout.ShiftState
import com.localkey.ime.security.InputSecurityGuard
import com.localkey.ime.spell.QwertySpatialModel
import com.localkey.ime.spell.SuggestionCandidate
import com.localkey.storage.ime.GlassBackdropMode
import com.localkey.ime.spell.SymSpellEngine
import com.localkey.ime.ui.FloatingImeContainer
import com.localkey.ime.ui.KeyboardCallbacks
import com.localkey.ime.ui.KeyboardThemePalette
import com.localkey.ime.ui.LocalKeyKeyboardView
import com.localkey.ime.ui.WhiteBackgroundDetector
import com.localkey.storage.crypto.AndroidKeystoreCipherProvider
import com.localkey.storage.history.HistoryEntryType
import com.localkey.storage.history.LocalHistoryRepository
import com.localkey.storage.ime.ImePreferences
import com.localkey.storage.ime.KeyboardTheme
import com.localkey.storage.ime.OneHandedMode
import com.localkey.storage.ngram.EncryptedNgramPersistence
import com.localkey.storage.ngram.NgramSnapshot
import com.localkey.storage.snippets.EncryptedSnippetStore
import com.localkey.storage.snippets.TextSnippet
import com.localkey.storage.tts.TtsPreferences
import kotlin.math.roundToInt
import java.io.File
import java.util.concurrent.Executors
import java.util.function.Consumer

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
    private lateinit var snippetStore: EncryptedSnippetStore
    private lateinit var ttsPreferences: TtsPreferences
    private lateinit var imePreferences: ImePreferences
    private var clipboardWatcher: ClipboardWatcher? = null

    @Volatile
    private var cachedSnippets: List<TextSnippet> = emptyList()

    @Volatile
    private var lastLoadedNgramRevision: Long = -1L

    @Volatile
    private var personalNgramsDirty: Boolean = false

    @Volatile
    private var dictionariesLoaded = false

    private var keyboardView: LocalKeyKeyboardView? = null
    private var imeRootContainer: FloatingImeContainer? = null
    private var lastWindowBgSignature: String? = null
    private var lastBlurWindowIdentity: Int = 0
    @Volatile
    private var crossWindowBlurEnabled: Boolean = true
    private var crossWindowBlurListener: Consumer<Boolean>? = null
    private var floatingWindowActive = false
    private var floatingWindowWidth = WindowManager.LayoutParams.MATCH_PARENT
    private var floatingWindowX = 0
    private var floatingWindowY = 0
    private var aiService: ILocalAiService? = null
    private var isBound = false
    private var manualIncognito = false
    private var pendingAiEdit: PendingAiEdit? = null
    private var appliedAiEdit: PendingAiEdit? = null
    private var aiPreviewState = AiPreviewState()
    private var aiClipSourceText: String? = null
    private var aiPromptInput: String = ""
    private var aiPromptCursor: Int = 0
    private var selectedTone: String = "concise"
    private var selectedReplyStance: String = "auto"
    @Volatile
    private var speculativeReplySeq: Long = 0L
    private val speculativeReplyCache = object : LinkedHashMap<String, List<String>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?): Boolean = size > 6
    }
    private var freshReplyClipText: String? = null
    private var freshReplyClipTimestampMs: Long = 0L
    private var activeAiRequestId: Long = 0L
    private var activeSttRequestId: Long = 0L
    private var hasUserChosenSttMode: Boolean = false
    private var activeSttMode: SttMode = SttMode.TINY_ASR
    private var lastSpokenText: String = ""
    private var isMicListening: Boolean = false
    private var lastVoicePartial: String = ""
    private val recentCharTaps = ArrayList<Triple<Char, Float, Float>>(16)

    private val imePrefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "keyboard_theme" ||
            key == "glass_backdrop_mode" ||
            key == "glass_backdrop_opacity" ||
            key == "glass_blur_enabled" ||
            key == "glass_backdrop_rev" ||
            key == "show_number_row" ||
            key == "keyboard_height_preset" ||
            key == "one_handed_mode"
        ) {
            mainHandler.post {
                applyVisualPreferences(currentInputEditorInfo)
            }
        }
    }

    private val aiConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            aiService = ILocalAiService.Stub.asInterface(service)
            if (!hasUserChosenSttMode) {
                val preferred = when {
                    runCatching { aiService?.isSttPackInstalled("tinyasr-en") == true }.getOrDefault(false) ->
                        SttMode.TINY_ASR
                    runCatching { aiService?.isSttPackInstalled("parakeet-tdt") == true }.getOrDefault(false) ->
                        SttMode.PARAKEET_TDT
                    else -> activeSttMode
                }
                activeSttMode = preferred
                if (isMicListening || keyboardView?.isVttVisible() == true) {
                    keyboardView?.updateVoiceState(activeSttMode.displayName, isListening = isMicListening, isSpeaking = false, partialText = lastVoicePartial)
                }
            }
            refreshStatusBanner()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            aiService = null
            pendingAiEdit = null
            activeAiRequestId += 1L
            aiClipSourceText = null
            aiPreviewState = AiPreviewState()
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
        imePreferences.registerChangeListener(imePrefsListener)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val wm = getSystemService(WINDOW_SERVICE) as? WindowManager
                if (wm != null) {
                    crossWindowBlurEnabled = wm.isCrossWindowBlurEnabled
                    val listener = Consumer<Boolean> { enabled ->
                        crossWindowBlurEnabled = enabled
                        mainHandler.post {
                            applyVisualPreferences(currentInputEditorInfo, forceBlurReapply = true)
                        }
                    }
                    crossWindowBlurListener = listener
                    wm.addCrossWindowBlurEnabledListener(mainExecutor, listener)
                }
            }
        }
        val cipherProvider = AndroidKeystoreCipherProvider()
        ngramPersistence = EncryptedNgramPersistence(
            File(filesDir, "ngram_stats.bin"),
            cipherProvider
        )
        snippetStore = EncryptedSnippetStore(
            File(filesDir, "snippets.bin"),
            cipherProvider
        )
        storageExecutor.execute {
            cachedSnippets = snippetStore.list()
        }
        clipboardWatcher = ClipboardWatcher(
            context = this,
            repository = historyRepository,
            executor = storageExecutor,
            isSensitiveProvider = { isSensitiveContext() },
            onClipCaptured = { clipText, sensitive ->
                handleCapturedClip(clipText, sensitive)
            }
        ).also { it.start() }

        loadDictionariesAsync()
        bindAiService()
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View {
        val view = LocalKeyKeyboardView(this, controller, this).apply {
            adaptiveTracker.updateOffsets(imePreferences.getTouchCalibration())
            onCharTapPoint = { ch, x, y ->
                if (!isSensitiveContext()) {
                    if (recentCharTaps.size >= 32) recentCharTaps.removeAt(0)
                    recentCharTaps.add(Triple(ch, x, y))
                }
            }
            onSwipeCompleted = { points, charCenters, keyWidthPx ->
                handleSwipeCompleted(points, charCenters, keyWidthPx)
            }
        }
        val container = FloatingImeContainer(this, view).apply {
            onWindowBoundsChanged = { widthPx, xPx, yPx, isFloating ->
                floatingWindowWidth = widthPx
                floatingWindowX = xPx
                floatingWindowY = yPx
                floatingWindowActive = isFloating
                applyFloatingWindowBounds(window?.window)
            }
            setLandscapeMode(resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
        }
        keyboardView = view
        imeRootContainer = container
        applyVisualPreferences(currentInputEditorInfo)
        refreshStatusBanner()
        refreshSuggestionsAsync()
        return container
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        imeRootContainer?.setLandscapeMode(newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE)
        applyVisualPreferences(currentInputEditorInfo)
        keyboardView?.refreshLayout()
    }

    override fun onConfigureWindow(win: Window, isFullscreen: Boolean, isCandidatesOnly: Boolean) {
        super.onConfigureWindow(win, isFullscreen, isCandidatesOnly)
        applyFloatingWindowBounds(win)
    }

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val root = imeRootContainer ?: return
        if (!root.isFloatingActive()) return
        val decor = window?.window?.decorView ?: return
        val decorHeight = decor.height.takeIf { it > 0 } ?: root.height
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_FRAME
        outInsets.contentTopInsets = decorHeight
        outInsets.visibleTopInsets = decorHeight
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        recentCharTaps.clear()
        keyboardView?.adaptiveTracker?.updateOffsets(imePreferences.getTouchCalibration())
        storageExecutor.execute {
            cachedSnippets = snippetStore.list()
            val diskRev = imePreferences.getNgramRevision()
            if (dictionariesLoaded && diskRev != lastLoadedNgramRevision &&
                historyRepository.settings.isNgramLearningEnabled()
            ) {
                val snap = ngramPersistence.load()
                spellEngine.replacePersonalNgrams(snap.unigrams, snap.bigrams)
                lastLoadedNgramRevision = diskRev
                personalNgramsDirty = false
            }
        }
        val before = currentInputConnection?.getTextBeforeCursor(128, 0)?.toString()
        if (KeyboardLayouts.isNumericEditor(info)) {
            controller.setPage(KeyboardPage.NUMPAD)
        } else if (controller.currentPage == KeyboardPage.NUMPAD) {
            controller.setPage(KeyboardPage.QWERTY)
        }
        controller.onContextStart(before)
        val activeFreshClip = freshReplyClipText?.takeIf {
            !isSensitiveContext() && (System.currentTimeMillis() - freshReplyClipTimestampMs) <= 90_000L
        }
        if (activeFreshClip == null) {
            freshReplyClipText = null
        }
        keyboardView?.setFreshReplyClip(activeFreshClip)
        applyVisualPreferences(info)
        refreshStatusBanner()
        refreshSuggestionsAsync()
    }

    override fun onWindowShown() {
        super.onWindowShown()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val wm = getSystemService(WINDOW_SERVICE) as? WindowManager
                if (wm != null) {
                    crossWindowBlurEnabled = wm.isCrossWindowBlurEnabled
                }
            }
        }
        applyVisualPreferences(currentInputEditorInfo, forceBlurReapply = true)
        if (controller.currentPage == KeyboardPage.CLIPBOARD) {
            loadRecentScreenshotsAsync()
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        recentCharTaps.clear()
        controller.clearPendingUndo()
        keyboardView?.exitInlineSearch()
        keyboardView?.hideTransientBanner()
        keyboardView?.hideTtsStatusTab()
        if (aiPreviewState.isVisible) {
            cancelAiPreviewSession()
        }
        if (isMicListening) {
            activeSttRequestId += 1L
            isMicListening = false
            runCatching { aiService?.stopListening() }
            runCatching { currentInputConnection?.finishComposingText() }
        }
        keyboardView?.hideVttStatusTab()
        runCatching { aiService?.stopSpeaking() }
        savePersonalNgramsAndPruneAsync()
    }

    override fun onDestroy() {
        imePreferences.unregisterChangeListener(imePrefsListener)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val wm = getSystemService(WINDOW_SERVICE) as? WindowManager
                val listener = crossWindowBlurListener
                if (wm != null && listener != null) {
                    wm.removeCrossWindowBlurEnabledListener(listener)
                }
            }
        }
        crossWindowBlurListener = null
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
        if (keyboardView?.isInlineSearchActive() == true) {
            keyboardView?.handleInlineSearchChar(text)
            return
        }
        if (keyboardView?.isAiPromptInputActive() == true) {
            appendAiPromptText(text)
            controller.onCharacterCommitted()
            if (controller.currentPage == KeyboardPage.QWERTY) {
                keyboardView?.syncShiftVisuals()
            }
            return
        }
        val ic = currentInputConnection ?: return
        if (controller.currentPage != KeyboardPage.NUMPAD &&
            text.length == 1 &&
            text[0] in charArrayOf('.', ',', '!', '?', ';', ':')
        ) {
            val beforePunct = ic.getTextBeforeCursor(128, 0)?.toString().orEmpty()
            val tokenStart = beforePunct.indexOfLast { it.isWhitespace() } + 1
            val rawToken = beforePunct.substring(tokenStart)
            val looksLikeUrlOrEmail = rawToken.contains('.') || rawToken.contains('@') || rawToken.contains('/')
            if (!looksLikeUrlOrEmail) {
                val wordCtx = KeyboardInputController.extractWordContext(beforePunct)
                applyAutoCorrectIfConfident(ic, wordCtx, allowLearning = !isSensitiveContext(), trailing = "")
            }
        }
        val smartPlan = if (controller.currentPage != KeyboardPage.NUMPAD &&
            imePreferences.isSmartFormattingEnabled()
        ) {
            KeyboardInputController.planSmartCommit(
                typedText = text,
                textBeforeCursor = ic.getTextBeforeCursor(32, 0)?.toString().orEmpty(),
                textAfterCursor = ic.getTextAfterCursor(8, 0)?.toString().orEmpty(),
                smartEnabled = true
            )
        } else {
            null
        }

        if (smartPlan != null) {
            if (smartPlan.deleteBefore > 0) {
                ic.deleteSurroundingText(smartPlan.deleteBefore, 0)
            }
            ic.commitText(smartPlan.commitText, 1)
            if (smartPlan.trailingPairedSuffix.isNotEmpty()) {
                ic.commitText(smartPlan.trailingPairedSuffix, 0)
            }
            controller.onCharacterCommitted()
            if (smartPlan.commitText.endsWith(". ") ||
                smartPlan.commitText.endsWith("! ") ||
                smartPlan.commitText.endsWith("? ")
            ) {
                controller.onContextStart(smartPlan.commitText)
            }
        } else {
            ic.commitText(text, 1)
            controller.onCharacterCommitted()
        }
        if (controller.currentPage == KeyboardPage.QWERTY) {
            keyboardView?.syncShiftVisuals()
        }
        keyboardView?.showSuggestionStrip()
        refreshSuggestionsAsync()
    }

    override fun onCommitEmoji(emoji: String) {
        if (keyboardView?.isAiPromptInputActive() == true) {
            appendAiPromptText(emoji)
            if (!isSensitiveContext()) {
                imePreferences.recordRecentEmoji(emoji)
                keyboardView?.updateRecentEmojis(imePreferences.getRecentEmojis())
            }
            return
        }
        val ic = currentInputConnection ?: return
        ic.commitText(emoji, 1)
        if (!isSensitiveContext()) {
            imePreferences.recordRecentEmoji(emoji)
            keyboardView?.updateRecentEmojis(imePreferences.getRecentEmojis())
        }
    }

    override fun onBackspace() {
        if (keyboardView?.isInlineSearchActive() == true) {
            keyboardView?.handleInlineSearchBackspace()
            return
        }
        if (keyboardView?.isAiPromptInputActive() == true) {
            val edit = AiPromptEditor.backspaceAt(aiPromptInput, aiPromptCursor)
            onUpdateAiPrompt(edit.text, edit.cursor)
            controller.onContextStart(edit.text.substring(0, edit.cursor))
            if (controller.currentPage == KeyboardPage.QWERTY) {
                keyboardView?.syncShiftVisuals()
            }
            return
        }
        val ic = currentInputConnection ?: return
        val undo = controller.consumeAutoCorrectUndo()
        if (undo != null) {
            val before = ic.getTextBeforeCursor(undo.correctedWordWithTrailing.length, 0)?.toString()
            if (before == undo.correctedWordWithTrailing) {
                ic.deleteSurroundingText(undo.correctedWordWithTrailing.length, 0)
                if (undo.originalWord.isNotEmpty()) {
                    ic.commitText(undo.originalWord, 1)
                    spellEngine.confirmOriginalWord(undo.originalWord, allowLearning = !isSensitiveContext())
                    if (!isSensitiveContext() && undo.originalWord.trim().length >= 2) {
                        personalNgramsDirty = true
                    }
                }
                refreshSuggestionsAsync()
                return
            }
        }
        if (imePreferences.isSmartFormattingEnabled()) {
            val beforePair = ic.getTextBeforeCursor(1, 0)?.toString()
            val afterPair = ic.getTextAfterCursor(1, 0)?.toString()
            if (KeyboardInputController.isInsideEmptyAutoPair(beforePair, afterPair)) {
                ic.deleteSurroundingText(1, 1)
                refreshSuggestionsAsync()
                return
            }
        }
        ic.deleteSurroundingText(1, 0)
        if (recentCharTaps.isNotEmpty()) {
            recentCharTaps.removeAt(recentCharTaps.lastIndex)
        }
        refreshSuggestionsAsync()
    }

    override fun onBackspaceWord() {
        if (keyboardView?.isAiPromptInputActive() == true) {
            val edit = AiPromptEditor.backspaceWordAt(aiPromptInput, aiPromptCursor)
            onUpdateAiPrompt(edit.text, edit.cursor)
            controller.onContextStart(edit.text.substring(0, edit.cursor))
            if (controller.currentPage == KeyboardPage.QWERTY) {
                keyboardView?.syncShiftVisuals()
            }
            return
        }
        val ic = currentInputConnection ?: return
        recentCharTaps.clear()
        controller.clearPendingUndo()
        val before = ic.getTextBeforeCursor(64, 0)?.toString().orEmpty()
        val deleteCount = KeyboardInputController.previousWordDeleteCount(before)
        if (deleteCount > 0) {
            ic.deleteSurroundingText(deleteCount, 0)
        }
        refreshSuggestionsAsync()
    }

    override fun onSpaceTap() {
        if (keyboardView?.isInlineSearchActive() == true) {
            keyboardView?.handleInlineSearchChar(" ")
            return
        }
        if (keyboardView?.isAiPromptInputActive() == true) {
            appendAiPromptText(" ")
            controller.onCharacterCommitted()
            if (controller.currentPage == KeyboardPage.QWERTY) {
                keyboardView?.syncShiftVisuals()
            }
            return
        }
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(128, 0)?.toString().orEmpty()
        val wordCtx = KeyboardInputController.extractWordContext(before)
        val allowLearning = !isSensitiveContext()

        if (!applyAutoCorrectIfConfident(ic, wordCtx, allowLearning, trailing = " ")) {
            if (wordCtx.currentWord.isNotEmpty()) {
                recordLearnedWord(wordCtx.previousWord, wordCtx.currentWord, allowLearning)
            }
            controller.clearPendingUndo()
            ic.commitText(" ", 1)
        }
        recentCharTaps.clear()
        refreshSuggestionsAsync()
    }

    private fun applyAutoCorrectIfConfident(
        ic: android.view.inputmethod.InputConnection,
        wordCtx: com.localkey.ime.layout.WordContext,
        allowLearning: Boolean,
        trailing: String
    ): Boolean {
        if (wordCtx.currentWord.isNotEmpty() &&
            dictionariesLoaded &&
            !InputSecurityGuard.shouldDisableAutoCorrect(currentInputEditorInfo)
        ) {
            val correction = spellEngine.bestAutoCorrection(wordCtx.currentWord, wordCtx.previousWord)
            if (correction != null && correction != wordCtx.currentWord) {
                if (allowLearning) {
                    maybeCalibrateFromNeighborSlip(wordCtx.currentWord, correction)
                }
                ic.deleteSurroundingText(wordCtx.currentWord.length, 0)
                val replacementWithTrailing = "$correction$trailing"
                ic.commitText(replacementWithTrailing, 1)
                controller.recordAutoCorrect(wordCtx.currentWord, replacementWithTrailing)
                recordLearnedWord(wordCtx.previousWord, correction, allowLearning)
                return true
            }
        }
        return false
    }

    private fun maybeCalibrateFromNeighborSlip(typed: String, corrected: String) {
        if (typed.length != corrected.length || recentCharTaps.size < typed.length) return
        val startOffset = recentCharTaps.size - typed.length
        var diffIndex = -1
        for (i in typed.indices) {
            if (typed[i].lowercaseChar() != corrected[i].lowercaseChar()) {
                if (diffIndex >= 0) return
                diffIndex = i
            }
        }
        if (diffIndex < 0) return
        val wrongChar = typed[diffIndex]
        val intendedChar = corrected[diffIndex]
        if (!QwertySpatialModel.isNeighbor(wrongChar, intendedChar)) return
        val tap = recentCharTaps[startOffset + diffIndex]
        if (keyboardView?.calibrateCharSample(intendedChar, tap.second, tap.third) == true) {
            val updated = keyboardView?.adaptiveTracker?.exportOffsets() ?: return
            storageExecutor.execute {
                imePreferences.saveTouchCalibration(updated)
            }
        }
    }

    override fun onMoveCursor(steps: Int) {
        controller.clearPendingUndo()
        if (keyboardView?.isAiPromptInputActive() == true) {
            val nextCursor = AiPromptEditor.moveCursor(aiPromptInput, aiPromptCursor, steps)
            onMoveAiPromptCursor(nextCursor)
            return
        }
        val keyCode = if (steps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        repeat(kotlin.math.abs(steps).coerceAtMost(8)) {
            sendDownUpKeyEvents(keyCode)
        }
    }

    override fun onEnter() {
        if (keyboardView?.isAiPromptInputActive() == true) {
            onSubmitAiPrompt(null)
            return
        }
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(128, 0)?.toString().orEmpty()
        val wordCtx = KeyboardInputController.extractWordContext(before)
        val sensitive = isSensitiveContext()
        if (!applyAutoCorrectIfConfident(ic, wordCtx, !sensitive, trailing = "")) {
            if (wordCtx.currentWord.isNotEmpty()) {
                recordLearnedWord(wordCtx.previousWord, wordCtx.currentWord, !sensitive)
            }
            controller.clearPendingUndo()
        }
        recentCharTaps.clear()

        val editorInfo = currentInputEditorInfo
        val action = editorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
            ?: EditorInfo.IME_ACTION_NONE
        val draftBeforeEnter = currentInputConnection?.getTextBeforeCursor(512, 0)?.toString().orEmpty()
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
        val slashQuery = KeyboardInputController.extractSlashQuery(before)
        if (!slashQuery.isNullOrEmpty() && before.endsWith(slashQuery, ignoreCase = true)) {
            ic.deleteSurroundingText(slashQuery.length, 0)
            recentCharTaps.clear()
            val expanded = if (candidate.text.endsWith(" ")) candidate.text else "${candidate.text} "
            ic.commitText(expanded, 1)
            controller.onCharacterCommitted()
            keyboardView?.syncShiftVisuals()
            refreshSuggestionsAsync()
            return
        }

        val wordCtx = KeyboardInputController.extractWordContext(before)

        if (wordCtx.currentWord.isNotEmpty()) {
            maybeCalibrateFromNeighborSlip(wordCtx.currentWord, candidate.text)
            ic.deleteSurroundingText(wordCtx.currentWord.length, 0)
        }
        recentCharTaps.clear()
        val committed = "${candidate.text} "
        ic.commitText(committed, 1)
        recordLearnedWord(wordCtx.previousWord, candidate.text, !isSensitiveContext())
        controller.onCharacterCommitted()
        keyboardView?.syncShiftVisuals()
        refreshSuggestionsAsync()
    }

    override fun onToggleLlmProfile() {
        val current = runCatching { aiService?.activeLlmProfile }.getOrNull()
        val next = if (current == LlmProfile.QUALITY_1_7B.id) {
            LlmProfile.FAST_1_2B.id
        } else {
            LlmProfile.QUALITY_1_7B.id
        }
        runCatching { aiService?.setLlmProfile(next) }
        refreshStatusBanner()
    }

    override fun onOpenAiPreview(mode: AiPreviewMode) {
        if (!aiPreviewState.isVisible) {
            aiClipSourceText = null
        }
        if (controller.currentPage != KeyboardPage.QWERTY &&
            controller.currentPage != KeyboardPage.SYMBOLS_1 &&
            controller.currentPage != KeyboardPage.SYMBOLS_2
        ) {
            controller.setPage(KeyboardPage.QWERTY)
            keyboardView?.refreshLayout()
        }
        when (mode) {
            AiPreviewMode.ASK,
            AiPreviewMode.CODE,
            AiPreviewMode.MATH -> openAssistantMode(mode)
            AiPreviewMode.FIX -> onActionFixGrammar()
            AiPreviewMode.REPLY -> onActionSuggestReplies()
            AiPreviewMode.TONE -> onActionRewriteTone(selectedTone)
        }
    }

    override fun onUpdateAiPrompt(prompt: String, cursor: Int) {
        aiPromptInput = prompt
        aiPromptCursor = AiPromptEditor.clampCursor(prompt, cursor)
        val mathPreview = if (aiPreviewState.mode == AiPreviewMode.MATH) {
            MathEvaluator.evaluate(prompt)?.formattedValue
        } else {
            null
        }
        aiPreviewState = aiPreviewState.copy(promptText = prompt, promptCursor = aiPromptCursor)
        keyboardView?.updateAiPromptPreview(prompt, aiPromptCursor, mathPreview)
    }

    override fun onMoveAiPromptCursor(cursor: Int) {
        val clamped = AiPromptEditor.clampCursor(aiPromptInput, cursor)
        aiPromptCursor = clamped
        aiPreviewState = aiPreviewState.copy(
            promptText = aiPromptInput,
            promptCursor = clamped,
            isPromptFocused = true
        )
        keyboardView?.updateAiPromptPreview(aiPromptInput, clamped, null)
        if (controller.currentPage == KeyboardPage.QWERTY) {
            controller.onContextStart(aiPromptInput.substring(0, clamped))
            keyboardView?.syncShiftVisuals()
        }
    }

    override fun onFocusAiPrompt(focused: Boolean) {
        if (!aiPreviewState.isVisible) return
        aiPromptCursor = AiPromptEditor.clampCursor(aiPromptInput, aiPromptCursor)
        aiPreviewState = aiPreviewState.copy(
            isPromptFocused = focused,
            promptCursor = aiPromptCursor
        )
        keyboardView?.showAiPreviewState(aiPreviewState)
        if (focused && controller.currentPage == KeyboardPage.QWERTY) {
            controller.onContextStart(aiPromptInput.substring(0, aiPromptCursor))
            keyboardView?.syncShiftVisuals()
        }
    }

    override fun onUseClipboardInAiPrompt() {
        val clip = readClipboardSnippet() ?: return
        if (aiPreviewState.mode.isAssistantMode()) {
            aiClipSourceText = clip
            val clipped = clip.take(360)
            onUpdateAiPrompt(clipped, clipped.length)
            onFocusAiPrompt(true)
        } else {
            aiClipSourceText = clip
        }
    }

    override fun onCopyAiOutput(text: String) {
        if (text.isBlank()) return
        runCatching {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("LocalKey AI", text))
            refreshStatusBanner("Copied AI result")
        }
    }

    override fun onSubmitAiPrompt(queryOverride: String?) {
        if (isSensitiveContext()) {
            refreshStatusBanner("AI disabled in password / incognito field")
            return
        }
        val mode = if (aiPreviewState.mode.isAssistantMode()) aiPreviewState.mode else AiPreviewMode.ASK
        val rawOverride = queryOverride?.trim()
        val combinedQuery = when {
            rawOverride != null && rawOverride.endsWith(":") -> {
                val extra = (aiClipSourceText ?: readClipboardSnippet() ?: aiPromptInput).trim()
                if (extra.isNotBlank()) "$rawOverride\n$extra" else rawOverride.removeSuffix(":")
            }
            rawOverride != null -> rawOverride
            else -> aiPromptInput.trim()
        }
        if (combinedQuery.isBlank()) {
            aiPreviewState = aiPreviewState.copy(
                isVisible = true,
                mode = mode,
                isPromptFocused = true,
                status = AiPreviewStatus.EMPTY_INPUT,
                statusMessage = "Type a question, code prompt, or math expression above."
            )
            keyboardView?.showAiPreviewState(aiPreviewState)
            return
        }

        val llmLabel = currentLlmLabel()
        if (mode == AiPreviewMode.MATH) {
            val exact = MathEvaluator.evaluate(combinedQuery)
            if (exact != null) {
                startNextAiRequest()
                val formatted = exact.formattedValue
                val edit = PendingAiEdit(originalText = "", proposedText = formatted, label = "Math")
                pendingAiEdit = edit
                aiPreviewState = aiPreviewState.copy(
                    isVisible = true,
                    mode = AiPreviewMode.MATH,
                    status = AiPreviewStatus.READY,
                    llmLabel = llmLabel,
                    sourceLabel = "Exact (<1ms)",
                    promptText = combinedQuery,
                    promptCursor = combinedQuery.length,
                    isPromptFocused = false,
                    hasClipboardText = readClipboardSnippet() != null,
                    originalText = "",
                    proposedText = formatted
                )
                keyboardView?.showAiPreviewState(aiPreviewState)
                return
            }
        }

        val requestId = startNextAiRequest()
        pendingAiEdit = null
        appliedAiEdit = null
        aiPreviewState = aiPreviewState.copy(
            isVisible = true,
            mode = mode,
            status = AiPreviewStatus.LOADING,
            llmLabel = llmLabel,
            sourceLabel = llmLabel,
            promptText = aiPromptInput.ifBlank { combinedQuery },
            promptCursor = aiPromptCursor.coerceIn(0, aiPromptInput.ifBlank { combinedQuery }.length),
            isPromptFocused = false,
            hasClipboardText = readClipboardSnippet() != null,
            originalText = "",
            streamingText = ""
        )
        keyboardView?.showAiPreviewState(aiPreviewState)

        val service = aiService
        if (service == null) {
            showAiPreviewError(requestId, mode, "AI service is connecting — tap Retry in a moment.")
            return
        }
        val streamBuffer = StringBuilder()
        service.answerAssistantQuery(combinedQuery, mode.tabLabel.lowercase(), object : ITextAiCallback.Stub() {
            override fun onTokenChunk(token: String?) {
                if (token.isNullOrEmpty()) return
                streamBuffer.append(token)
                val snapshot = streamBuffer.toString()
                mainHandler.post {
                    if (requestId == activeAiRequestId) {
                        keyboardView?.updateAiPreviewStream(snapshot)
                    }
                }
            }

            override fun onCompleted(fullText: String?) {
                val result = TextDiffUtil.sanitizeStreamingPreview(fullText.orEmpty())
                if (result.isEmpty()) {
                    mainHandler.post {
                        showAiPreviewError(requestId, mode, "No answer returned by model.")
                    }
                    return
                }
                val edit = PendingAiEdit("", result, mode.tabLabel)
                mainHandler.post {
                    if (requestId != activeAiRequestId) return@post
                    pendingAiEdit = edit
                    aiPreviewState = aiPreviewState.copy(
                        isVisible = true,
                        mode = mode,
                        status = AiPreviewStatus.READY,
                        llmLabel = currentLlmLabel(),
                        sourceLabel = if (mode == AiPreviewMode.MATH) "AI Solver" else currentLlmLabel(),
                        originalText = "",
                        proposedText = result,
                        isPromptFocused = false
                    )
                    keyboardView?.showAiPreviewState(aiPreviewState)
                }
            }

            override fun onError(code: Int, message: String?) {
                mainHandler.post {
                    showAiPreviewError(requestId, mode, message ?: "AI unavailable")
                }
            }
        })
    }

    private fun openAssistantMode(mode: AiPreviewMode) {
        if (isSensitiveContext()) {
            refreshStatusBanner("AI disabled in password / incognito field")
            return
        }
        val wasSameModeResultReady =
            aiPreviewState.isVisible && aiPreviewState.mode == mode && aiPreviewState.status == AiPreviewStatus.READY
        if (wasSameModeResultReady) {
            onFocusAiPrompt(true)
            return
        }
        val clip = readClipboardSnippet()
        val hasDraft = !currentInputConnection?.getTextBeforeCursor(16, 0).isNullOrBlank()
        aiPromptCursor = AiPromptEditor.clampCursor(aiPromptInput, aiPromptCursor)
        aiPreviewState = AiPreviewState(
            isVisible = true,
            mode = mode,
            tone = selectedTone,
            replyStance = selectedReplyStance,
            status = AiPreviewStatus.IDLE,
            llmLabel = currentLlmLabel(),
            promptText = aiPromptInput,
            promptCursor = aiPromptCursor,
            isPromptFocused = true,
            hasClipboardText = clip != null,
            hasFieldDraft = hasDraft
        )
        keyboardView?.showAiPreviewState(aiPreviewState)
        controller.onContextStart(aiPromptInput.substring(0, aiPromptCursor))
        keyboardView?.syncShiftVisuals()
        if (mode == AiPreviewMode.MATH && aiPromptInput.isNotEmpty()) {
            val mathRes = MathEvaluator.evaluate(aiPromptInput)?.formattedValue
            keyboardView?.updateAiPromptPreview(aiPromptInput, aiPromptCursor, mathRes)
        }
    }

    private fun appendAiPromptText(delta: String) {
        if (delta.isEmpty()) return
        val edit = AiPromptEditor.insertAt(aiPromptInput, aiPromptCursor, delta)
        onUpdateAiPrompt(edit.text, edit.cursor)
    }

    private fun readClipboardSnippet(): String? {
        if (isSensitiveContext()) return null
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val primary = cm?.primaryClip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (primary != null) return primary
        return historyRepository.list(HistoryEntryType.CLIPBOARD, limit = 1)
            .firstOrNull()?.text?.trim()?.takeIf { it.isNotEmpty() }
    }

    override fun onAnalyzeClipWithAi(clipText: String) {
        if (isSensitiveContext()) {
            refreshStatusBanner("AI disabled in password / incognito field")
            return
        }
        val cleanClip = clipText.trim()
        if (cleanClip.isEmpty()) return
        aiClipSourceText = cleanClip
        controller.setPage(KeyboardPage.QWERTY)
        keyboardView?.refreshLayout()
        onActionFixGrammar()
    }

    override fun onRetryAiPreview() {
        when {
            aiPreviewState.mode.isAssistantMode() -> onSubmitAiPrompt(null)
            aiPreviewState.mode == AiPreviewMode.REPLY -> runSuggestReplies(bypassCache = true)
            else -> onOpenAiPreview(aiPreviewState.mode)
        }
    }

    override fun onSelectReplyStance(stanceId: String) {
        selectedReplyStance = stanceId
        runSuggestReplies(bypassCache = false)
    }

    override fun onReplyToClip(clipText: String) {
        if (isSensitiveContext()) {
            refreshStatusBanner("AI disabled in password / incognito field")
            return
        }
        val cleaned = ClipboardAnalyzer.sanitizeCopiedChatMessage(clipText).ifEmpty { clipText.trim() }
        if (cleaned.isEmpty()) return
        freshReplyClipText = null
        keyboardView?.setFreshReplyClip(null)
        aiClipSourceText = cleaned
        selectedReplyStance = "auto"
        if (controller.currentPage != KeyboardPage.QWERTY &&
            controller.currentPage != KeyboardPage.SYMBOLS_1 &&
            controller.currentPage != KeyboardPage.SYMBOLS_2
        ) {
            controller.setPage(KeyboardPage.QWERTY)
            keyboardView?.refreshLayout()
        }
        runSuggestReplies(bypassCache = false)
    }

    override fun onQuickPasteClip(clipText: String) {
        if (clipText.isEmpty()) return
        freshReplyClipText = null
        keyboardView?.setFreshReplyClip(null)
        val ic = currentInputConnection ?: return
        ic.commitText(clipText, 1)
        controller.onCharacterCommitted()
        if (controller.currentPage == KeyboardPage.QWERTY) {
            keyboardView?.syncShiftVisuals()
        }
        refreshSuggestionsAsync()
    }

    override fun onDismissFreshReplyClip() {
        freshReplyClipText = null
        keyboardView?.setFreshReplyClip(null)
    }

    override fun onApplyAiReply(replyText: String) {
        val ic = currentInputConnection ?: return
        val committed = if (replyText.endsWith(" ")) replyText else "$replyText "
        ic.commitText(committed, 1)
        controller.onCharacterCommitted()
        cancelAiPreviewSession()
        keyboardView?.syncShiftVisuals()
        refreshSuggestionsAsync()
    }

    override fun onActionFixGrammar() {
        runTextEditPreview(
            mode = AiPreviewMode.FIX,
            emptyPrompt = "Type text in the input field first, then tap Retry.",
            editLabel = "Grammar"
        ) { service, draft, callback ->
            service.fixGrammar(draft, callback)
        }
    }

    override fun onActionSuggestReplies() {
        runSuggestReplies(bypassCache = false)
    }

    private fun runSuggestReplies(bypassCache: Boolean) {
        if (isSensitiveContext()) {
            refreshStatusBanner("AI disabled in password / incognito field")
            return
        }
        val requestId = startNextAiRequest()
        pendingAiEdit = null
        appliedAiEdit = null
        val clipOverride = aiClipSourceText
        val stance = selectedReplyStance
        val llmLabel = currentLlmLabel()
        val userDraft = if (clipOverride == null) {
            currentInputConnection?.getTextBeforeCursor(128, 0)?.toString().orEmpty().trim()
        } else {
            ""
        }
        aiPreviewState = AiPreviewState(
            isVisible = true,
            mode = AiPreviewMode.REPLY,
            tone = selectedTone,
            replyStance = stance,
            status = AiPreviewStatus.LOADING,
            llmLabel = llmLabel,
            sourceLabel = if (clipOverride != null) "Clip" else ""
        )
        keyboardView?.showAiPreviewState(aiPreviewState)

        storageExecutor.execute {
            val recentClips = if (clipOverride == null) {
                historyRepository.list(HistoryEntryType.CLIPBOARD, limit = 4)
            } else {
                emptyList()
            }
            val mergedBurst = if (clipOverride == null) ClipboardAnalyzer.mergeRecentChatBurst(recentClips) else null
            val contextMessage = if (clipOverride != null) {
                ClipboardAnalyzer.sanitizeCopiedChatMessage(clipOverride).ifEmpty { clipOverride.trim() }
            } else {
                mergedBurst
                    ?: userDraft.takeIf { it.isNotBlank() }
                    ?: recentClips.firstOrNull()?.text
                    ?: "Hey, are you free later?"
            }
            val effectiveDraft = if (clipOverride == null && mergedBurst != null) userDraft else ""
            val cacheKey = replyCacheKey(contextMessage, stance, llmLabel)
            if (!bypassCache && effectiveDraft.isBlank()) {
                val cached = synchronized(speculativeReplyCache) { speculativeReplyCache[cacheKey] }
                if (!cached.isNullOrEmpty()) {
                    mainHandler.post {
                        if (requestId != activeAiRequestId) return@post
                        freshReplyClipText = null
                        keyboardView?.setFreshReplyClip(null)
                        aiPreviewState = aiPreviewState.copy(
                            isVisible = true,
                            mode = AiPreviewMode.REPLY,
                            replyStance = stance,
                            status = AiPreviewStatus.READY,
                            llmLabel = llmLabel,
                            sourceLabel = "Instant",
                            replyContext = contextMessage,
                            replyOptions = cached
                        )
                        keyboardView?.showAiPreviewState(aiPreviewState)
                    }
                    return@execute
                }
            }

            val service = aiService
            if (service == null) {
                mainHandler.post {
                    showAiPreviewError(requestId, AiPreviewMode.REPLY, "AI service is connecting — tap Retry in a moment.")
                }
                return@execute
            }

            val aidlDraft = buildReplyDraftPayload(stance, effectiveDraft)
            val streamBuffer = StringBuilder()
            service.suggestReplies(contextMessage, aidlDraft, object : ITextAiCallback.Stub() {
                override fun onTokenChunk(token: String?) {
                    if (token.isNullOrEmpty()) return
                    streamBuffer.append(token)
                    val snapshot = streamBuffer.toString()
                    mainHandler.post {
                        if (requestId == activeAiRequestId) {
                            keyboardView?.updateAiPreviewStream(snapshot)
                        }
                    }
                }

                override fun onCompleted(fullText: String?) {
                    val options = TextDiffUtil.parseReplyOptions(fullText, maxCount = 3)
                    if (options.isNotEmpty() && effectiveDraft.isBlank()) {
                        synchronized(speculativeReplyCache) {
                            speculativeReplyCache[cacheKey] = options
                        }
                    }
                    mainHandler.post {
                        if (requestId != activeAiRequestId) return@post
                        if (options.isEmpty()) {
                            showAiPreviewError(requestId, AiPreviewMode.REPLY, "No reply options returned by model.")
                            return@post
                        }
                        aiPreviewState = aiPreviewState.copy(
                            isVisible = true,
                            mode = AiPreviewMode.REPLY,
                            replyStance = stance,
                            status = AiPreviewStatus.READY,
                            llmLabel = llmLabel,
                            sourceLabel = if (clipOverride != null) "Clip" else "",
                            replyContext = contextMessage,
                            replyOptions = options
                        )
                        keyboardView?.showAiPreviewState(aiPreviewState)
                    }
                }

                override fun onError(code: Int, message: String?) {
                    mainHandler.post {
                        showAiPreviewError(requestId, AiPreviewMode.REPLY, message ?: "AI unavailable")
                    }
                }
            })
        }
    }

    private fun handleCapturedClip(rawClip: String, sensitive: Boolean) {
        if (sensitive || isSensitiveContext()) {
            clearSpeculativeReplyState()
            return
        }
        val pasteClip = rawClip.trim()
        if (pasteClip.isEmpty()) {
            freshReplyClipText = null
            mainHandler.post { keyboardView?.setFreshReplyClip(null) }
            return
        }
        freshReplyClipText = pasteClip
        freshReplyClipTimestampMs = System.currentTimeMillis()
        mainHandler.post {
            keyboardView?.setFreshReplyClip(pasteClip)
        }
    }

    private fun clearSpeculativeReplyState() {
        speculativeReplySeq += 1L
        synchronized(speculativeReplyCache) { speculativeReplyCache.clear() }
        freshReplyClipText = null
        mainHandler.post { keyboardView?.setFreshReplyClip(null) }
    }

    private fun replyCacheKey(message: String, stance: String, llmLabel: String): String =
        "${message.trim()}|${stance.lowercase()}|$llmLabel"

    private fun buildReplyDraftPayload(stance: String, draft: String): String {
        val tag = "[STANCE:${stance.lowercase()}]"
        return if (draft.isBlank()) tag else "$tag\n$draft"
    }

    override fun onActionRewriteTone(tone: String) {
        selectedTone = tone
        runTextEditPreview(
            mode = AiPreviewMode.TONE,
            emptyPrompt = "Type text in the input field, then pick a tone to preview.",
            editLabel = "Tone ($selectedTone)"
        ) { service, draft, callback ->
            service.rewriteTone(draft, selectedTone, callback)
        }
    }

    private fun runTextEditPreview(
        mode: AiPreviewMode,
        emptyPrompt: String,
        editLabel: String,
        invokeTask: (ILocalAiService, String, ITextAiCallback) -> Unit
    ) {
        if (isSensitiveContext()) {
            refreshStatusBanner("AI disabled in password / incognito field")
            return
        }
        val clipOverride = aiClipSourceText
        val draft = clipOverride ?: currentInputConnection?.getTextBeforeCursor(512, 0)?.toString().orEmpty()
        val sourceLabel = if (clipOverride != null) "Clip" else ""
        if (draft.isBlank()) {
            activeAiRequestId += 1L
            runCatching { aiService?.cancelTextGeneration() }
            pendingAiEdit = null
            appliedAiEdit = null
            aiPreviewState = AiPreviewState(
                isVisible = true,
                mode = mode,
                tone = selectedTone,
                status = AiPreviewStatus.EMPTY_INPUT,
                llmLabel = currentLlmLabel(),
                sourceLabel = sourceLabel,
                hasClipboardText = readClipboardSnippet() != null,
                statusMessage = emptyPrompt
            )
            keyboardView?.showAiPreviewState(aiPreviewState)
            return
        }

        val requestId = startNextAiRequest()
        pendingAiEdit = null
        appliedAiEdit = null
        aiPreviewState = AiPreviewState(
            isVisible = true,
            mode = mode,
            tone = selectedTone,
            status = AiPreviewStatus.LOADING,
            llmLabel = currentLlmLabel(),
            sourceLabel = sourceLabel,
            originalText = draft
        )
        keyboardView?.showAiPreviewState(aiPreviewState)

        val service = aiService
        if (service == null) {
            showAiPreviewError(requestId, mode, "AI service is connecting — tap Retry in a moment.", draft)
            return
        }

        val streamBuffer = StringBuilder()
        invokeTask(service, draft, object : ITextAiCallback.Stub() {
            override fun onTokenChunk(token: String?) {
                if (token.isNullOrEmpty()) return
                streamBuffer.append(token)
                val snapshot = streamBuffer.toString()
                mainHandler.post {
                    if (requestId == activeAiRequestId) {
                        keyboardView?.updateAiPreviewStream(snapshot)
                    }
                }
            }

            override fun onCompleted(fullText: String?) {
                val result = TextDiffUtil.sanitizeStreamingPreview(fullText.orEmpty())
                if (result.isEmpty()) {
                    mainHandler.post {
                        showAiPreviewError(requestId, mode, "No output returned by model.", draft)
                    }
                    return
                }
                val edit = PendingAiEdit(draft, result, editLabel)
                storageExecutor.execute {
                    historyRepository.save(
                        HistoryEntryType.AI_EDIT,
                        "$draft -> $result",
                        isSensitiveContext = isSensitiveContext()
                    )
                }
                mainHandler.post {
                    if (requestId != activeAiRequestId) return@post
                    pendingAiEdit = edit
                    aiPreviewState = aiPreviewState.copy(
                        isVisible = true,
                        mode = mode,
                        tone = selectedTone,
                        status = AiPreviewStatus.READY,
                        llmLabel = currentLlmLabel(),
                        originalText = draft,
                        proposedText = result
                    )
                    keyboardView?.showAiPreviewState(aiPreviewState)
                }
            }

            override fun onError(code: Int, message: String?) {
                mainHandler.post {
                    showAiPreviewError(requestId, mode, message ?: "AI unavailable", draft)
                }
            }
        })
    }

    override fun onActionApplyAiEdit() {
        val edit = pendingAiEdit ?: aiPreviewState.toPendingEdit() ?: return
        val ic = currentInputConnection ?: return
        if (aiClipSourceText != null || aiPreviewState.mode.isAssistantMode()) {
            ic.commitText(edit.proposedText, 1)
            appliedAiEdit = edit.copy(originalText = "")
            pendingAiEdit = null
            aiPreviewState = aiPreviewState.copy(
                status = AiPreviewStatus.APPLIED,
                isPromptFocused = false
            )
            keyboardView?.showAiPreviewState(aiPreviewState)
            refreshSuggestionsAsync()
            return
        }
        val currentBefore = ic.getTextBeforeCursor(edit.originalText.length, 0)?.toString()
        if (currentBefore == edit.originalText) {
            ic.deleteSurroundingText(edit.originalText.length, 0)
            ic.commitText(edit.proposedText, 1)
            appliedAiEdit = edit
            pendingAiEdit = null
            aiPreviewState = aiPreviewState.copy(status = AiPreviewStatus.APPLIED)
            keyboardView?.showAiPreviewState(aiPreviewState)
        } else {
            ic.commitText(edit.proposedText, 1)
            cancelAiPreviewSession()
        }
        refreshSuggestionsAsync()
    }

    override fun onActionUndoAiEdit() {
        val applied = appliedAiEdit ?: return
        val ic = currentInputConnection ?: return
        val currentBefore = ic.getTextBeforeCursor(applied.proposedText.length, 0)?.toString()
        if (currentBefore == applied.proposedText) {
            ic.deleteSurroundingText(applied.proposedText.length, 0)
            if (applied.originalText.isNotEmpty()) {
                ic.commitText(applied.originalText, 1)
            }
        }
        cancelAiPreviewSession()
        refreshStatusBanner("Reverted ${applied.label}")
        refreshSuggestionsAsync()
    }

    override fun onActionDiscardAiEdit() {
        cancelAiPreviewSession()
        refreshStatusBanner()
    }

    private fun startNextAiRequest(): Long {
        speculativeReplySeq += 1L
        activeAiRequestId += 1L
        runCatching { aiService?.cancelTextGeneration() }
        return activeAiRequestId
    }

    private fun cancelAiPreviewSession() {
        speculativeReplySeq += 1L
        activeAiRequestId += 1L
        runCatching { aiService?.cancelTextGeneration() }
        pendingAiEdit = null
        appliedAiEdit = null
        aiClipSourceText = null
        aiPromptInput = ""
        aiPromptCursor = 0
        aiPreviewState = AiPreviewState()
        keyboardView?.clearAiPreview()
    }

    private fun showAiPreviewError(
        requestId: Long,
        mode: AiPreviewMode,
        message: String,
        originalText: String = ""
    ) {
        if (requestId != activeAiRequestId) return
        pendingAiEdit = null
        aiPreviewState = AiPreviewState(
            isVisible = true,
            mode = mode,
            tone = selectedTone,
            replyStance = selectedReplyStance,
            status = AiPreviewStatus.ERROR,
            llmLabel = currentLlmLabel(),
            sourceLabel = if (aiClipSourceText != null) "Clip" else "",
            promptText = aiPromptInput,
            promptCursor = aiPromptCursor.coerceIn(0, aiPromptInput.length),
            isPromptFocused = mode.isAssistantMode(),
            hasClipboardText = readClipboardSnippet() != null,
            originalText = originalText,
            statusMessage = message
        )
        keyboardView?.showAiPreviewState(aiPreviewState)
    }

    private fun currentLlmLabel(): String {
        val profile = runCatching { aiService?.activeLlmProfile }.getOrNull() ?: LlmProfile.FAST_1_2B.id
        return if (profile == LlmProfile.QUALITY_1_7B.id) "1.7B" else "1.2B"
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

        if (isMicListening) {
            onActionStopMic()
            return
        }

        val service = aiService
        if (service == null) {
            bindAiService()
            refreshStatusBanner("Connecting AI service — tap Mic again")
            return
        }

        val requestId = ++activeSttRequestId
        speculativeReplySeq += 1L
        if (controller.currentPage == KeyboardPage.EMOJI ||
            controller.currentPage == KeyboardPage.CLIPBOARD ||
            controller.currentPage == KeyboardPage.VOICE
        ) {
            controller.setPage(KeyboardPage.QWERTY)
            keyboardView?.refreshLayout()
        }
        isMicListening = true
        lastVoicePartial = ""
        keyboardView?.updateVoiceState(activeSttMode.displayName, isListening = true, isSpeaking = false, partialText = "")

        service.startListening(activeSttMode.id, object : ISttCallback.Stub() {
            override fun onAudioLevel(rms: Float) {
                mainHandler.post {
                    if (requestId != activeSttRequestId) return@post
                    keyboardView?.updateVoiceAudioLevel(rms)
                }
            }

            override fun onSpeechStateChanged(speaking: Boolean) {
                mainHandler.post {
                    if (requestId != activeSttRequestId) return@post
                    if (!isMicListening) return@post
                    keyboardView?.updateVoiceState(
                        activeSttMode.displayName,
                        isListening = true,
                        isSpeaking = speaking,
                        partialText = lastVoicePartial
                    )
                }
            }

            override fun onPartialText(text: String?) {
                val clean = text?.trim().orEmpty()
                if (clean.isEmpty()) return
                mainHandler.post {
                    if (requestId != activeSttRequestId) return@post
                    if (clean == com.localkey.ai.SttEngine.TRANSCRIBING_SIGNAL) {
                        isMicListening = false
                        keyboardView?.updateVoiceState(
                            activeSttMode.displayName,
                            isListening = false,
                            isSpeaking = false,
                            partialText = "Transcribing with ${activeSttMode.displayName}..."
                        )
                        return@post
                    }
                    lastVoicePartial = clean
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
                mainHandler.post {
                    if (requestId != activeSttRequestId) return@post
                    isMicListening = false
                    if (finalClean.isNotEmpty() && keyboardView?.isAiPromptInputActive() == true) {
                        val safeCur = aiPromptCursor.coerceIn(0, aiPromptInput.length)
                        val needSpaceBefore = safeCur > 0 && !aiPromptInput[safeCur - 1].isWhitespace()
                        val insert = if (needSpaceBefore) " $finalClean " else "$finalClean "
                        appendAiPromptText(insert)
                        if (controller.currentPage == KeyboardPage.VOICE) {
                            controller.setPage(KeyboardPage.QWERTY)
                            keyboardView?.refreshLayout()
                        }
                        keyboardView?.hideVttStatusTab()
                        return@post
                    }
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
                    if (controller.currentPage == KeyboardPage.VOICE) {
                        controller.setPage(KeyboardPage.QWERTY)
                        keyboardView?.refreshLayout()
                    }
                    keyboardView?.hideVttStatusTab()
                    if (finalClean.isEmpty()) {
                        refreshStatusBanner("No speech detected — tap Mic and speak again")
                    }
                    refreshSuggestionsAsync()
                }
            }

            override fun onError(code: Int, message: String?) {
                mainHandler.post {
                    if (requestId != activeSttRequestId) return@post
                    isMicListening = false
                    currentInputConnection?.finishComposingText()
                    keyboardView?.updateVoiceState(
                        activeSttMode.displayName,
                        isListening = false,
                        isSpeaking = false,
                        partialText = message ?: "Voice error"
                    )
                }
            }
        })
    }

    override fun onActionStopMic() {
        isMicListening = false
        if (!activeSttMode.isStreaming) {
            keyboardView?.updateVoiceState(
                activeSttMode.displayName,
                isListening = false,
                isSpeaking = false,
                partialText = "Transcribing with ${activeSttMode.displayName}..."
            )
        }
        runCatching { aiService?.stopListening() }
    }

    override fun onActionCancelMic() {
        activeSttRequestId += 1L
        isMicListening = false
        runCatching { aiService?.stopListening() }
        currentInputConnection?.setComposingText("", 1)
        currentInputConnection?.finishComposingText()
        lastVoicePartial = ""
        if (controller.currentPage == KeyboardPage.VOICE) {
            controller.setPage(KeyboardPage.QWERTY)
            keyboardView?.refreshLayout()
        }
        keyboardView?.hideVttStatusTab()
        refreshStatusBanner()
    }

    override fun onToggleSttMode() {
        hasUserChosenSttMode = true
        val candidates = listOf(
            SttMode.TINY_ASR,
            SttMode.TINY_ASR_HI,
            SttMode.PARAKEET_TDT,
            SttMode.WHISPER_SMALL
        )
        val installed = candidates.filter { mode ->
            val packId = when (mode) {
                SttMode.TINY_ASR -> "tinyasr-en"
                SttMode.TINY_ASR_HI -> "tinyasr-hi"
                SttMode.PARAKEET_TDT -> "parakeet-tdt"
                SttMode.WHISPER_SMALL -> "whisper-small"
            }
            runCatching { aiService?.isSttPackInstalled(packId) == true }.getOrDefault(false)
        }.ifEmpty { candidates }
        val idx = installed.indexOf(activeSttMode)
        val next = installed[(idx + 1) % installed.size]
        activeSttMode = next
        if (isMicListening || keyboardView?.isVttVisible() == true || controller.currentPage == KeyboardPage.VOICE) {
            activeSttRequestId += 1L
            isMicListening = false
            runCatching { aiService?.stopListening() }
            onActionMic()
        } else {
            refreshStatusBanner("Voice engine: ${activeSttMode.displayName}")
        }
    }

    override fun onActionSpeak() {
        val voiceId = ttsPreferences.getSelectedVoiceId()
        val speedLabel = TtsPreferences.formatSpeed(ttsPreferences.getSpeechSpeed())
        val draft = currentInputConnection?.getTextBeforeCursor(2000, 0)?.toString().orEmpty()
        if (draft.isBlank()) {
            keyboardView?.openTtsVoicePicker(voiceId, speedLabel, "Type text to read aloud, or pick voice")
            return
        }
        onSpeakText(draft)
    }

    override fun onSpeakText(text: String) {
        val clean = text.trim()
        val voiceId = ttsPreferences.getSelectedVoiceId()
        if (clean.isEmpty()) {
            refreshStatusBanner("No text to read aloud ($voiceId)")
            return
        }
        lastSpokenText = clean
        val speed = ttsPreferences.getSpeechSpeed()
        val speedLabel = TtsPreferences.formatSpeed(speed)
        keyboardView?.updateTtsProgress(voiceId, speedLabel, "preparing", 0, 1, clean.take(80))
        aiService?.speakTextAtSpeed(clean, voiceId, speed, object : ITtsCallback.Stub() {
            override fun onProgress(phase: String?, currentSegment: Int, totalSegments: Int, segmentText: String?) {
                mainHandler.post {
                    keyboardView?.updateTtsProgress(
                        voiceId = voiceId,
                        speedLabel = speedLabel,
                        phase = phase.orEmpty().ifBlank { "speaking" },
                        currentSegment = currentSegment,
                        totalSegments = totalSegments,
                        segmentText = segmentText.orEmpty()
                    )
                }
            }
            override fun onPlaybackStarted() {}
            override fun onPlaybackFinished() {
                mainHandler.post {
                    keyboardView?.updateTtsProgress(voiceId, speedLabel, "finished", 1, 1, "")
                }
            }
            override fun onError(code: Int, message: String?) {
                mainHandler.post {
                    keyboardView?.updateTtsProgress(voiceId, speedLabel, "error", 0, 1, message ?: "TTS unavailable")
                }
            }
        })
    }

    override fun onSelectTtsVoice(voiceId: String, replayCurrent: Boolean) {
        ttsPreferences.setSelectedVoiceId(voiceId)
        val speedLabel = TtsPreferences.formatSpeed(ttsPreferences.getSpeechSpeed())
        keyboardView?.updateTtsPrefs(voiceId, speedLabel)
        if (replayCurrent && lastSpokenText.isNotBlank()) {
            onSpeakText(lastSpokenText)
        } else {
            refreshStatusBanner("TTS voice: ${com.localkey.ai.TtsVoiceCatalog.shortLabel(voiceId)}")
        }
    }

    override fun onCycleTtsSpeed(replayCurrent: Boolean) {
        val next = TtsPreferences.nextSpeed(ttsPreferences.getSpeechSpeed())
        ttsPreferences.setSpeechSpeed(next)
        val voiceId = ttsPreferences.getSelectedVoiceId()
        val speedLabel = TtsPreferences.formatSpeed(next)
        keyboardView?.updateTtsPrefs(voiceId, speedLabel)
        if (replayCurrent && lastSpokenText.isNotBlank()) {
            onSpeakText(lastSpokenText)
        } else {
            refreshStatusBanner("TTS speed: $speedLabel")
        }
    }

    override fun onActionStopSpeak() {
        runCatching { aiService?.stopSpeaking() }
        keyboardView?.hideTtsStatusTab()
    }

    override fun onToggleIncognito() {
        manualIncognito = !manualIncognito
        if (manualIncognito) {
            controller.clearPendingUndo()
            clearSpeculativeReplyState()
        }
        refreshStatusBanner(if (manualIncognito) "Incognito ON — history & learning paused" else "Incognito OFF")
    }

    override fun onToggleWhiteBgForApp() {
        val pkg = currentInputEditorInfo?.packageName
        val backdropMode = imePreferences.getGlassBackdropMode()
        val currentlyWhiteBg = WhiteBackgroundDetector.resolve(this, currentInputEditorInfo, backdropMode, imePreferences)
        val next = !currentlyWhiteBg
        imePreferences.setAppWhiteBgOverride(pkg, next)
        applyVisualPreferences(currentInputEditorInfo)
        refreshStatusBanner(if (next) "Smoked contrast ON for this app" else "Clear crystal glass for this app")
    }

    override fun onSetOneHandedMode(mode: OneHandedMode) {
        imePreferences.setOneHandedMode(mode)
        applyVisualPreferences(currentInputEditorInfo)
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
        if (type == HistoryEntryType.CLIPBOARD) {
            loadRecentScreenshotsAsync()
        }
        storageExecutor.execute {
            val items = historyRepository.list(type, limit = 16)
            mainHandler.post {
                keyboardView?.updateHistoryItems(type, items, renderNow = false)
                keyboardView?.refreshLayout()
            }
        }
    }

    override fun onRequestScreenshotPermission() {
        runCatching {
            val intent = Intent().apply {
                component = ComponentName(packageName, "com.localkey.app.MediaPermissionActivity")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        }
    }

    override fun onBindScreenshotThumbnail(shot: RecentScreenshot, imageView: ImageView) {
        storageExecutor.execute {
            val bmp = RecentScreenshotRepository.loadThumbnail(this, shot)
            mainHandler.post {
                if (bmp != null && !bmp.isRecycled && imageView.isAttachedToWindow && imageView.tag == shot.id) {
                    imageView.setImageBitmap(bmp)
                }
            }
        }
    }

    override fun onPasteScreenshot(shot: RecentScreenshot) {
        storageExecutor.execute {
            val shareUri = RecentScreenshotRepository.prepareShareUri(this, shot)
            mainHandler.post {
                if (shareUri == null) {
                    refreshStatusBanner("Couldn't read screenshot")
                    return@post
                }
                val editorInfo = currentInputEditorInfo
                val ic = currentInputConnection
                if (ic != null && editorInfo != null && RecentScreenshotRepository.supportsImageMime(editorInfo, shot.mimeType)) {
                    val desc = ClipDescription(
                        shot.displayName.ifBlank { "Screenshot" },
                        arrayOf(shot.mimeType)
                    )
                    val contentInfo = InputContentInfoCompat(shareUri, desc, null)
                    val committed = runCatching {
                        InputConnectionCompat.commitContent(
                            ic,
                            editorInfo,
                            contentInfo,
                            InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
                            null
                        )
                    }.getOrDefault(false)
                    if (committed) {
                        refreshStatusBanner("Inserted screenshot")
                        return@post
                    }
                }
                runCatching {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newUri(contentResolver, "Screenshot", shareUri))
                }
                refreshStatusBanner("Copied screenshot — field doesn't accept direct image paste")
            }
        }
    }

    private fun loadRecentScreenshotsAsync() {
        val sensitive = isSensitiveContext()
        if (sensitive) {
            keyboardView?.updateRecentScreenshots(
                ScreenshotAccessState.HIDDEN_SENSITIVE,
                emptyList(),
                renderNow = true
            )
            return
        }
        if (!RecentScreenshotRepository.hasMediaPermission(this)) {
            keyboardView?.updateRecentScreenshots(
                ScreenshotAccessState.NEEDS_PERMISSION,
                emptyList(),
                renderNow = true
            )
            return
        }
        storageExecutor.execute {
            val shots = RecentScreenshotRepository.queryRecentScreenshots(this, limit = 10)
            mainHandler.post {
                val state = if (isSensitiveContext()) {
                    ScreenshotAccessState.HIDDEN_SENSITIVE
                } else {
                    ScreenshotAccessState.GRANTED
                }
                keyboardView?.updateRecentScreenshots(
                    state,
                    if (state == ScreenshotAccessState.GRANTED) shots else emptyList(),
                    renderNow = true
                )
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
                    spellEngine.replacePersonalNgrams(snapshot.unigrams, snapshot.bigrams)
                    lastLoadedNgramRevision = imePreferences.getNgramRevision()
                    personalNgramsDirty = false
                }
                dictionariesLoaded = true
                mainHandler.post { refreshSuggestionsAsync() }
            }
        }
    }

    private fun recordLearnedWord(previousWord: String?, word: String, allowLearning: Boolean) {
        if (!allowLearning) return
        spellEngine.recordCommittedWord(previousWord, word, allowLearning = true)
        if (word.trim().length >= 2) {
            personalNgramsDirty = true
        }
    }

    private fun savePersonalNgramsAndPruneAsync() {
        storageExecutor.execute {
            if (personalNgramsDirty && historyRepository.settings.isNgramLearningEnabled()) {
                val (unigrams, bigrams) = spellEngine.exportPersonalNgrams()
                if (unigrams.isNotEmpty() || bigrams.isNotEmpty()) {
                    ngramPersistence.save(NgramSnapshot(unigrams, bigrams))
                    personalNgramsDirty = false
                }
            }
            historyRepository.pruneExpired()
        }
    }

    private fun handleSwipeCompleted(
        points: List<GesturePathDecoder.PathPoint>,
        charCenters: Map<Char, Pair<Float, Float>>,
        keyWidthPx: Float
    ) {
        if (keyboardView?.isInlineSearchActive() == true || !dictionariesLoaded) return
        val inAiPrompt = keyboardView?.isAiPromptInputActive() == true
        val icSnapshot = if (inAiPrompt) null else currentInputConnection ?: return
        val before = if (inAiPrompt) {
            aiPromptInput.substring(0, aiPromptCursor.coerceIn(0, aiPromptInput.length))
        } else {
            icSnapshot?.getTextBeforeCursor(128, 0)?.toString().orEmpty()
        }
        val shiftSnapshot = controller.shiftState
        val wordCtx = KeyboardInputController.extractWordContext(before)
        val prevWordForBigram = if (wordCtx.currentWord.isNotEmpty()) wordCtx.currentWord else wordCtx.previousWord
        val trailingChar = before.lastOrNull()
        val needsLeadingSpace = trailingChar != null &&
            (trailingChar.isLetterOrDigit() || trailingChar in charArrayOf('.', ',', '!', '?', ':', ';', ')', ']', '"', '\''))

        spellExecutor.execute {
            val decoded = GesturePathDecoder.decode(
                points = points,
                charKeyCenters = charCenters,
                keyWidthPx = keyWidthPx,
                spellEngine = spellEngine,
                previousWord = prevWordForBigram,
                limit = 3
            )
            if (decoded.isEmpty()) return@execute

            val cased = decoded.map { cand ->
                val text = when (shiftSnapshot) {
                    ShiftState.CAPS_LOCK -> cand.text.uppercase()
                    ShiftState.SINGLE -> cand.text.replaceFirstChar { it.titlecase() }
                    ShiftState.OFF -> cand.text
                }
                cand.copy(text = text)
            }
            val primary = cased.first().text
            val committed = if (needsLeadingSpace) " $primary" else primary

            mainHandler.post {
                if (keyboardView?.isAiPromptInputActive() == true) {
                    appendAiPromptText(committed)
                    controller.onCharacterCommitted()
                    if (controller.currentPage == KeyboardPage.QWERTY) {
                        keyboardView?.syncShiftVisuals()
                    }
                    return@post
                }
                val ic = currentInputConnection ?: return@post
                ic.commitText(committed, 1)
                controller.onCharacterCommitted()
                controller.recordAutoCorrect("", committed)
                recentCharTaps.clear()
                if (controller.currentPage == KeyboardPage.QWERTY) {
                    keyboardView?.syncShiftVisuals()
                }
                val allowLearning = !isSensitiveContext()
                recordLearnedWord(prevWordForBigram, primary, allowLearning = allowLearning)
                val charBoosts = spellEngine.nextCharLikelihoods("", primary)
                keyboardView?.updateNextCharBoosts(charBoosts)
                keyboardView?.updateSuggestions(
                    if (allowLearning) cased else emptyList(),
                    typingActive = true
                )
            }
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
        val slashQuery = KeyboardInputController.extractSlashQuery(before)
        if (slashQuery != null) {
            val matches = EncryptedSnippetStore.matchPrefix(cachedSnippets, slashQuery, limit = 3)
            if (matches.isNotEmpty()) {
                val cands = matches.map { snip ->
                    SuggestionCandidate(
                        text = snip.expansion,
                        editDistance = 0,
                        score = 100.0,
                        isCorrection = true
                    )
                }
                keyboardView?.updateSuggestions(cands, typingActive = true)
                return
            }
        }
        val wordCtx = KeyboardInputController.extractWordContext(before)
        val typingActive = before.isNotEmpty()
        spellExecutor.execute {
            val candidates = spellEngine.suggest(
                currentWord = wordCtx.currentWord,
                previousWord = wordCtx.previousWord,
                limit = 3
            )
            val charBoosts = spellEngine.nextCharLikelihoods(wordCtx.currentWord, wordCtx.previousWord)
            mainHandler.post {
                keyboardView?.updateNextCharBoosts(charBoosts)
                keyboardView?.updateSuggestions(candidates, typingActive = typingActive)
            }
        }
    }

    private fun bindAiService() {
        val intent = Intent().apply {
            component = ComponentName(packageName, "com.localkey.ai.LocalAiService")
        }
        isBound = runCatching {
            bindService(
                intent,
                aiConnection,
                Context.BIND_AUTO_CREATE or Context.BIND_INCLUDE_CAPABILITIES
            )
        }.getOrDefault(false)
    }

    private fun isSensitiveContext(): Boolean =
        InputSecurityGuard.isSensitiveInput(currentInputEditorInfo, manualIncognito)

    private fun applyFloatingWindowBounds(win: Window?) {
        val targetWin = win ?: return
        runCatching {
            val lp = targetWin.attributes ?: return
            if (floatingWindowActive && floatingWindowWidth > 0) {
                lp.width = floatingWindowWidth
                lp.height = WindowManager.LayoutParams.WRAP_CONTENT
                lp.gravity = Gravity.BOTTOM or Gravity.START
                lp.x = floatingWindowX
                lp.y = floatingWindowY
            } else {
                lp.width = WindowManager.LayoutParams.MATCH_PARENT
                lp.height = WindowManager.LayoutParams.WRAP_CONTENT
                lp.gravity = Gravity.BOTTOM
                lp.x = 0
                lp.y = 0
            }
            targetWin.attributes = lp
        }
    }

    private fun applyVisualPreferences(
        editorInfo: EditorInfo?,
        forceBlurReapply: Boolean = false
    ) {
        val theme = imePreferences.getTheme()
        val backdropMode = imePreferences.getGlassBackdropMode()
        val backdropOpacity = imePreferences.getGlassBackdropOpacity()
        val backdropRevision = imePreferences.getGlassBackdropRevision()
        val blurEnabled = imePreferences.isGlassBlurEnabled()
        val isGlass = theme == KeyboardTheme.LIQUID_GLASS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val wm = getSystemService(WINDOW_SERVICE) as? WindowManager
                if (wm != null) {
                    crossWindowBlurEnabled = wm.isCrossWindowBlurEnabled
                }
            }
        }
        val whiteBgContrast = if (isGlass) {
            WhiteBackgroundDetector.resolve(this, editorInfo, backdropMode, imePreferences)
        } else {
            false
        }
        val palette = KeyboardThemePalette.forTheme(theme, this, whiteBgContrast = whiteBgContrast)
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        imeRootContainer?.setLandscapeMode(isLandscape)
        imeRootContainer?.setGlassThemeActive(
            enabled = palette.isGlassTheme,
            backdropMode = backdropMode,
            backdropOpacity = backdropOpacity,
            backdropRevision = backdropRevision,
            blurEnabled = blurEnabled,
            whiteBgContrast = whiteBgContrast,
            systemBlurActive = crossWindowBlurEnabled
        )
        runCatching {
            val imeWindow = window?.window
            applyFloatingWindowBounds(imeWindow)
            fun dpPx(dp: Float): Float =
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)
            val cornerDp = if (isLandscape) 26f else 34f
            val windowId = imeWindow?.let { System.identityHashCode(it) } ?: 0
            val bgSignature = "${palette.isGlassTheme}:$cornerDp:$floatingWindowActive"
            val bgChanged = windowId != lastBlurWindowIdentity || bgSignature != lastWindowBgSignature
            if (imeWindow != null && bgChanged) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    // Reset before replacing decorView background so PhoneWindow does not keep stale
                    // mBackgroundBlurRadius state while discarding its wrapped BackgroundBlurDrawable.
                    imeWindow.setBackgroundBlurRadius(0)
                }
                if (palette.isGlassTheme) {
                    val topR = dpPx(cornerDp)
                    val bottomR = if (isLandscape) topR else 0f
                    // PhoneWindow/DecorView reads scalar getCornerRadius() / Outline radius rather
                    // than mixed cornerRadii arrays, so expose topR uniformly on the drawable
                    // and apply asymmetric bottom radii directly to BackgroundBlurDrawable below.
                    val blurShape = object : GradientDrawable() {
                        override fun getOutline(outline: Outline) {
                            val b = bounds
                            val extraBottom = if (bottomR < topR) topR.roundToInt() else 0
                            outline.setRoundRect(b.left, b.top, b.right, b.bottom + extraBottom, topR)
                        }
                    }.apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = topR
                        setColor(0x02000000)
                    }
                    imeWindow.setBackgroundDrawable(blurShape)
                } else {
                    imeWindow.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                }
                lastBlurWindowIdentity = windowId
                lastWindowBgSignature = bgSignature
            }
            @Suppress("DEPRECATION")
            imeWindow?.navigationBarColor = if (isLandscape || palette.isGlassTheme) {
                Color.TRANSPARENT
            } else {
                palette.background
            }
            if (imeWindow != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                imeWindow.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                val wantsLiveWindowBlur = palette.isGlassTheme && blurEnabled &&
                    (backdropMode == GlassBackdropMode.LIVE_APP_BLUR || backdropOpacity < 0.92f)
                if (wantsLiveWindowBlur) {
                    val blurDp = if (backdropMode == GlassBackdropMode.LIVE_APP_BLUR) 26f else 16f
                    val radiusPx = dpPx(blurDp).toInt().coerceAtLeast(1)
                    if (forceBlurReapply || bgChanged) {
                        imeWindow.setBackgroundBlurRadius(0)
                    }
                    imeWindow.setBackgroundBlurRadius(radiusPx)
                    val topR = dpPx(cornerDp)
                    val bottomR = if (isLandscape) topR else 0f
                    applyWindowBlurCornerRadii(imeWindow.decorView, topR, bottomR)
                    imeWindow.decorView.post {
                        applyWindowBlurCornerRadii(imeWindow.decorView, topR, bottomR)
                    }
                } else {
                    imeWindow.setBackgroundBlurRadius(0)
                }
                imeWindow.decorView.invalidate()
            }
        }
        keyboardView?.applyConfig(
            theme = theme,
            numberRowEnabled = imePreferences.isNumberRowEnabled(),
            heightPreset = imePreferences.getHeightPreset(),
            oneHandedMode = imePreferences.getOneHandedMode(),
            action = EnterAction.fromEditorInfo(editorInfo),
            recents = imePreferences.getRecentEmojis(),
            whiteBgContrast = whiteBgContrast
        )
        imeRootContainer?.invalidate()
    }

    private fun applyWindowBlurCornerRadii(decorView: View, topR: Float, bottomR: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        fun findBlurDrawable(drawable: Drawable?): Drawable? = when {
            drawable == null -> null
            drawable.javaClass.simpleName == "BackgroundBlurDrawable" -> drawable
            drawable is LayerDrawable -> (0 until drawable.numberOfLayers)
                .firstNotNullOfOrNull { idx -> findBlurDrawable(drawable.getDrawable(idx)) }
            else -> null
        }
        val blurDrawable = findBlurDrawable(decorView.background) ?: return
        runCatching {
            val setter = blurDrawable.javaClass.getMethod(
                "setCornerRadius",
                Float::class.javaPrimitiveType,
                Float::class.javaPrimitiveType,
                Float::class.javaPrimitiveType,
                Float::class.javaPrimitiveType
            )
            setter.invoke(blurDrawable, topR, topR, bottomR, bottomR)
        }
    }

    private fun refreshStatusBanner(overrideMessage: String? = null) {
        val profile = runCatching { aiService?.activeLlmProfile }.getOrNull() ?: LlmProfile.FAST_1_2B.id
        val llmLabel = if (profile == LlmProfile.QUALITY_1_7B.id) "1.7B" else "1.2B"
        val sensitive = isSensitiveContext()
        val transient = overrideMessage ?: if (sensitive) {
            "Incognito / Sensitive field — learning & AI paused"
        } else {
            null
        }
        keyboardView?.updateTtsPrefs(
            voiceId = ttsPreferences.getSelectedVoiceId(),
            speedLabel = TtsPreferences.formatSpeed(ttsPreferences.getSpeechSpeed())
        )
        keyboardView?.updateStatus(llmLabel, manualIncognito, transient)
    }
}
