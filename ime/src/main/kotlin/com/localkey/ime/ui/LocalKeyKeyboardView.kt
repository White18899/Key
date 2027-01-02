package com.localkey.ime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.localkey.ime.R
import com.localkey.ime.ai.AiPreviewMode
import com.localkey.ime.ai.AiPreviewState
import com.localkey.ime.clipboard.ClipboardAnalyzer
import com.localkey.ime.clipboard.RecentScreenshot
import com.localkey.ime.clipboard.ScreenshotAccessState
import com.localkey.ime.layout.AdaptiveHitboxTracker
import com.localkey.ime.layout.EmojiCatalog
import com.localkey.ime.layout.EnterAction
import com.localkey.ime.layout.GesturePathDecoder
import com.localkey.ime.layout.KeyRowSpec
import com.localkey.ime.layout.KeyboardInputController
import com.localkey.ime.layout.KeyboardLayouts
import com.localkey.ime.layout.KeyboardPage
import com.localkey.ime.spell.SuggestionCandidate
import com.localkey.storage.history.DecodedHistoryItem
import com.localkey.storage.history.HistoryEntryType
import com.localkey.storage.ime.KeyboardHeightPreset
import com.localkey.storage.ime.KeyboardTheme
import com.localkey.storage.ime.OneHandedMode

interface KeyboardCallbacks {
    fun onCommitChar(text: String)
    fun onCommitEmoji(emoji: String)
    fun onBackspace()
    fun onBackspaceWord()
    fun onSpaceTap()
    fun onMoveCursor(steps: Int)
    fun onEnter()
    fun onShiftTap()
    fun onSwitchPage(page: KeyboardPage)
    fun onSuggestionPicked(candidate: SuggestionCandidate)
    fun onToggleLlmProfile()
    fun onOpenAiPreview(mode: AiPreviewMode)
    fun onRetryAiPreview()
    fun onUpdateAiPrompt(prompt: String, cursor: Int = prompt.length)
    fun onMoveAiPromptCursor(cursor: Int)
    fun onSubmitAiPrompt(queryOverride: String? = null)
    fun onFocusAiPrompt(focused: Boolean)
    fun onUseClipboardInAiPrompt()
    fun onCopyAiOutput(text: String)
    fun onApplyAiReply(replyText: String)
    fun onActionFixGrammar()
    fun onActionSuggestReplies()
    fun onSelectReplyStance(stanceId: String)
    fun onReplyToClip(clipText: String)
    fun onQuickPasteClip(clipText: String)
    fun onDismissFreshReplyClip()
    fun onActionRewriteTone(tone: String)
    fun onActionApplyAiEdit()
    fun onActionUndoAiEdit()
    fun onActionDiscardAiEdit()
    fun onActionMic()
    fun onActionStopMic()
    fun onActionCancelMic()
    fun onToggleSttMode()
    fun onActionSpeak()
    fun onSpeakText(text: String)
    fun onSelectTtsVoice(voiceId: String, replayCurrent: Boolean = true)
    fun onCycleTtsSpeed(replayCurrent: Boolean = true)
    fun onActionStopSpeak()
    fun onToggleIncognito()
    fun onToggleWhiteBgForApp() {}
    fun onSetOneHandedMode(mode: OneHandedMode)
    fun onOpenSettings()
    fun onOpenHistory(type: HistoryEntryType)
    fun onAnalyzeClipWithAi(clipText: String)
    fun onToggleHistoryPin(id: String, type: HistoryEntryType)
    fun onDeleteHistoryItem(id: String, type: HistoryEntryType)
    fun onClearHistoryType(type: HistoryEntryType)
    fun onRequestScreenshotPermission() {}
    fun onPasteScreenshot(shot: RecentScreenshot) {}
    fun onBindScreenshotThumbnail(shot: RecentScreenshot, imageView: ImageView) {}
}

/**
 * Flagship edge-to-edge keyboard view:
 *  - WindowInsets bottom chin preventing gesture bar & switcher/dismiss overlap
 *  - Unified 44dp top bar (idle tool icons <-> 3 clean typographic suggestions <-> AI strip)
 *  - Optional 5th Number Row, uniform 1u letter alignment, sans-serif-medium, vector icons
 *  - Key press preview bubble + long-press alternate popup + 120 Hz Emoji sheet with search
 */
@SuppressLint("ViewConstructor")
class LocalKeyKeyboardView(
    context: Context,
    private val controller: KeyboardInputController,
    private val callbacks: KeyboardCallbacks
) : LinearLayout(context) {

    private val handler = Handler(Looper.getMainLooper())
    private val keyTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val keyCapTypeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private var activeGrid: MultiTouchKeyboardGrid? = null

    private var palette = KeyboardThemePalette.forTheme(KeyboardTheme.DYNAMIC_MATERIAL_YOU, context)
    private var showNumberRow = true
    private var heightPreset = KeyboardHeightPreset.TALL
    private var oneHandedMode = OneHandedMode.OFF
    private var enterAction = EnterAction.RETURN
    private var recentEmojis: List<String> = emptyList()

    val adaptiveTracker = AdaptiveHitboxTracker()
    var onCharTapPoint: ((Char, Float, Float) -> Unit)? = null
    var onSwipeCompleted: ((List<GesturePathDecoder.PathPoint>, Map<Char, Pair<Float, Float>>, Float) -> Unit)? = null

    private enum class ActiveSearchMode { NONE, EMOJI, CLIPBOARD }
    private enum class TopStripMode { AI_ACTIVE, AI_DRAWER, SUGGESTIONS, REPLY_CAPSULE, IDLE }

    private val transientBanner: LinearLayout
    private val transientBannerText: TextView
    private val topStripContainer: LinearLayout
    private val aiPreviewTabView: AiPreviewTabView
    private val ttsStatusTabView: TtsStatusTabView
    private val vttStatusTabView: VttStatusTabView
    private val inlineSearchBar: LinearLayout
    private val keyboardBody: FrameLayout
    private val dragHandleBar: LinearLayout
    private val dragHandlePill: View

    var onFloatingDragDelta: ((dx: Float, dy: Float) -> Unit)? = null
    var onFloatingRecenter: (() -> Unit)? = null

    private var isFloatingMode = false
    private var glassSourceGroup: ViewGroup? = null
    private var lastNavBottomInsetPx = 0
    private var showAiDrawer = false
    private var hasTypedInField = false
    private var activeSearchMode = ActiveSearchMode.NONE
    private var lastTopStripMode: TopStripMode? = null
    private var lastRenderedPage: KeyboardPage? = null
    private var lastRenderedHistoryType: HistoryEntryType? = null
    private var lastRenderedVoicePickerExpanded: Boolean = false
    private var cachedQwertyView: View? = null
    private var cachedQwertyGrid: MultiTouchKeyboardGrid? = null
    private var cachedQwertySignature: String? = null
    private var inlineSearchQuery = ""
    private var clipboardFilterQuery = ""
    private var freshReplyClipText: String? = null
    private var aiPreviewState = AiPreviewState()
    private var activeEmojiCategoryId = EmojiCatalog.ALL_ID
    private var activeHistoryType: HistoryEntryType = HistoryEntryType.CLIPBOARD
    private var historyItems: List<DecodedHistoryItem> = emptyList()
    private var screenshotAccessState: ScreenshotAccessState = ScreenshotAccessState.GRANTED
    private var recentScreenshots: List<RecentScreenshot> = emptyList()
    private var sttModeLabel: String = "TinyASR Live"
    private var sttListening: Boolean = false
    private var sttSpeaking: Boolean = false
    private var sttTranscriptPreview: String = ""
    private var sttLevelBar: ProgressBar? = null
    private var sttStatusText: TextView? = null
    private var sttTranscriptText: TextView? = null
    private var sttActionButton: TextView? = null
    private var currentSuggestions: List<SuggestionCandidate> = emptyList()
    private var activeLlmLabel: String = "1.2B"
    private var isIncognito: Boolean = false
    private var activeVoiceId: String = "af_heart"
    private var activeSpeedLabel: String = "1.0x"
    private var clipboardVoicePickerExpanded: Boolean = false
    private var holdToTalkActive: Boolean = false
    private var holdStartRunnable: Runnable? = null
    private var activeMicCircleView: ImageView? = null
    private var alternatesPopup: PopupWindow? = null
    private var keyPreviewPopup: PopupWindow? = null

    init {
        orientation = VERTICAL
        setBackgroundColor(palette.background)
        setPadding(dp(1), dp(2), dp(1), dp(48))

        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            lastNavBottomInsetPx = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            applyModeAppearance()
            insets
        }

        // Hidden by default — only shown briefly for active AI diffs/errors
        transientBanner = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(palette.topBarBg)
            setPadding(dp(12), dp(4), dp(8), dp(4))
            visibility = View.GONE
        }
        transientBannerText = TextView(context).apply {
            setTextColor(palette.mutedTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        transientBanner.addView(transientBannerText, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        val dismissBtn = ImageView(context).apply {
            setImageResource(R.drawable.ic_close)
            setColorFilter(palette.mutedTextColor)
            setPadding(dp(6), dp(4), dp(4), dp(4))
            setOnClickListener { hideTransientBanner() }
        }
        transientBanner.addView(dismissBtn, LayoutParams(dp(28), dp(24)))
        addView(transientBanner)

        topStripContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(palette.topBarBg)
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        addView(topStripContainer, LayoutParams(LayoutParams.MATCH_PARENT, dp(44)))

        aiPreviewTabView = AiPreviewTabView(context, callbacks)
        addView(aiPreviewTabView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        ttsStatusTabView = TtsStatusTabView(
            context = context,
            onSelectVoiceClick = { voiceId -> callbacks.onSelectTtsVoice(voiceId, replayCurrent = true) },
            onCycleSpeedClick = { callbacks.onCycleTtsSpeed(replayCurrent = true) },
            onStopClick = { callbacks.onActionStopSpeak() },
            onDismissClick = { hideTtsStatusTab() }
        )
        addView(ttsStatusTabView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        vttStatusTabView = VttStatusTabView(
            context = context,
            onToggleModeClick = { callbacks.onToggleSttMode() },
            onPrimaryActionClick = {
                if (sttListening) callbacks.onActionStopMic() else callbacks.onActionMic()
            },
            onCancelClick = { callbacks.onActionCancelMic() }
        )
        addView(vttStatusTabView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        inlineSearchBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(palette.topBarBg)
            setPadding(dp(8), dp(2), dp(8), dp(4))
            visibility = View.GONE
        }
        addView(inlineSearchBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(42)))

        keyboardBody = FrameLayout(context).apply {
            setPadding(dp(1), dp(3), dp(1), dp(2))
        }
        addView(keyboardBody, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        dragHandlePill = View(context)
        var lastRawX = 0f
        var lastRawY = 0f
        dragHandleBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(dp(12), dp(10), dp(12), dp(14))
            addView(dragHandlePill, LayoutParams(dp(44), dp(4)))
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - lastRawX
                        val dy = event.rawY - lastRawY
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                        onFloatingDragDelta?.invoke(dx, dy)
                        true
                    }
                    else -> false
                }
            }
        }
        addView(dragHandleBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(34)))

        applyModeAppearance()
        renderTopStrip()
        renderKeyboardBody()
    }

    fun setGlassSourceGroup(group: ViewGroup?) {
        val changed = glassSourceGroup !== group
        glassSourceGroup = group
        aiPreviewTabView.setGlassSourceGroup(group)
        ttsStatusTabView.setGlassSourceGroup(group)
        vttStatusTabView.setGlassSourceGroup(group)
        applyModeAppearance()
        renderTopStrip()
        if (changed) {
            renderKeyboardBody()
        }
    }

    fun setFloatingMode(enabled: Boolean) {
        if (isFloatingMode == enabled) return
        isFloatingMode = enabled
        aiPreviewTabView.setCompactMode(enabled)
        dismissPopups()
        applyModeAppearance()
        renderKeyboardBody()
    }

    private fun applyModeAppearance() {
        val glass = palette.isGlassTheme
        if (glass) {
            background = null
            clipToOutline = false
            elevation = 0f
            if (isFloatingMode) {
                val extraBottom = (lastNavBottomInsetPx - dp(18)).coerceAtLeast(dp(2))
                setPadding(dp(5), dp(4), dp(5), extraBottom)
                dragHandleBar.visibility = View.VISIBLE
                dragHandleBar.setBackgroundColor(Color.TRANSPARENT)
                dragHandlePill.background = roundedDrawable(palette.mutedTextColor, dp(3).toFloat())
                dragHandlePill.alpha = 0.65f
                (topStripContainer.layoutParams as? LayoutParams)?.height = dp(38)
            } else {
                setPadding(dp(7), dp(8), dp(7), maxOf(lastNavBottomInsetPx, dp(34)))
                dragHandleBar.visibility = View.GONE
                (topStripContainer.layoutParams as? LayoutParams)?.height = dp(44)
            }
            return
        }
        if (isFloatingMode) {
            val translucentCard = (palette.background and 0x00FFFFFF) or (0xD8 shl 24)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(translucentCard)
                setStroke(dp(1), palette.dividerColor)
                cornerRadius = dp(16).toFloat()
            }
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = true
            elevation = dp(12).toFloat()
            val extraBottom = (lastNavBottomInsetPx - dp(18)).coerceAtLeast(dp(2))
            setPadding(dp(4), dp(2), dp(4), extraBottom)
            dragHandleBar.visibility = View.VISIBLE
            dragHandleBar.setBackgroundColor(palette.background)
            dragHandlePill.background = roundedDrawable(palette.mutedTextColor, dp(3).toFloat())
            dragHandlePill.alpha = 0.55f
            (topStripContainer.layoutParams as? LayoutParams)?.height = dp(38)
        } else {
            clipToOutline = false
            elevation = 0f
            setBackgroundColor(palette.background)
            setPadding(dp(1), dp(2), dp(1), maxOf(lastNavBottomInsetPx + dp(12), dp(48)))
            dragHandleBar.visibility = View.GONE
            (topStripContainer.layoutParams as? LayoutParams)?.height = dp(44)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ViewCompat.requestApplyInsets(this)
    }

    fun applyConfig(
        theme: KeyboardTheme,
        numberRowEnabled: Boolean,
        heightPreset: KeyboardHeightPreset,
        oneHandedMode: OneHandedMode = OneHandedMode.OFF,
        action: EnterAction,
        recents: List<String>,
        whiteBgContrast: Boolean = false
    ) {
        palette = KeyboardThemePalette.forTheme(theme, context, whiteBgContrast = whiteBgContrast)
        showNumberRow = numberRowEnabled
        this.heightPreset = heightPreset
        this.oneHandedMode = oneHandedMode
        enterAction = action
        recentEmojis = recents
        val topTint = if (palette.isGlassTheme) Color.TRANSPARENT else palette.topBarBg
        topStripContainer.setBackgroundColor(topTint)
        transientBanner.setBackgroundColor(topTint)
        inlineSearchBar.setBackgroundColor(topTint)
        applyModeAppearance()
        renderTopStrip()
        aiPreviewTabView.render(aiPreviewState, palette, keyTypeface)
        ttsStatusTabView.applyPalette(palette, keyTypeface)
        vttStatusTabView.applyPalette(palette, keyTypeface)
        renderKeyboardBody()
    }

    fun updateRecentEmojis(recents: List<String>) {
        recentEmojis = recents
    }

    fun syncShiftVisuals() {
        activeGrid?.syncShiftVisuals()
    }

    fun updateStatus(llmLabel: String, incognito: Boolean, transientMessage: String? = null) {
        activeLlmLabel = llmLabel
        isIncognito = incognito
        if (aiPreviewState.isVisible && aiPreviewState.llmLabel != llmLabel) {
            aiPreviewState = aiPreviewState.copy(llmLabel = llmLabel)
            aiPreviewTabView.render(aiPreviewState, palette, keyTypeface)
        }
        if (!transientMessage.isNullOrBlank()) {
            showTransientBanner(transientMessage)
        }
        renderTopStrip()
    }

    fun updateNextCharBoosts(boosts: Map<Char, Float>) {
        adaptiveTracker.nextCharBoosts = boosts
    }

    fun calibrateCharSample(intendedChar: Char, tapX: Float, tapY: Float): Boolean {
        val deltaDp = activeGrid?.computeDeltaFromKeyCenterDp(intendedChar, tapX, tapY) ?: return false
        adaptiveTracker.recordCorrectionSample(intendedChar.toString(), deltaDp.first, deltaDp.second)
        return true
    }

    fun updateTtsPrefs(voiceId: String, speedLabel: String) {
        val changed = activeVoiceId != voiceId || activeSpeedLabel != speedLabel
        activeVoiceId = voiceId
        activeSpeedLabel = speedLabel
        ttsStatusTabView.syncVoiceAndSpeed(voiceId, speedLabel)
        if (changed && controller.currentPage == KeyboardPage.CLIPBOARD) {
            renderKeyboardBody()
        }
    }

    fun openTtsVoicePicker(voiceId: String, speedLabel: String, hint: String) {
        handler.removeCallbacks(hideTtsRunnable)
        activeVoiceId = voiceId
        activeSpeedLabel = speedLabel
        showAiDrawer = false
        hideTransientBanner()
        ttsStatusTabView.showVoicePicker(voiceId, speedLabel, hint)
        renderTopStrip()
    }

    fun updateTtsProgress(
        voiceId: String,
        speedLabel: String,
        phase: String,
        currentSegment: Int,
        totalSegments: Int,
        segmentText: String
    ) {
        handler.removeCallbacks(hideTtsRunnable)
        activeVoiceId = voiceId
        activeSpeedLabel = speedLabel
        showAiDrawer = false
        hideTransientBanner()
        ttsStatusTabView.showProgress(voiceId, speedLabel, phase, currentSegment, totalSegments, segmentText)
        renderTopStrip()
        if (phase == "finished") {
            handler.postDelayed(hideTtsRunnable, 1600L)
        }
    }

    fun hideTtsStatusTab() {
        handler.removeCallbacks(hideTtsRunnable)
        ttsStatusTabView.hide()
    }

    private val hideTtsRunnable = Runnable { ttsStatusTabView.hide() }

    fun showTransientBanner(message: String, autoHideMs: Long = 3500L) {
        handler.removeCallbacks(hideBannerRunnable)
        transientBannerText.text = message
        val w = width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        SmoothSheetAnimator.animatePanelVisibility(
            view = transientBanner,
            show = true,
            widthHintPx = w,
            slidePx = -dp(6).toFloat()
        )
        if (autoHideMs > 0L) {
            handler.postDelayed(hideBannerRunnable, autoHideMs)
        }
    }

    fun hideTransientBanner() {
        handler.removeCallbacks(hideBannerRunnable)
        val w = width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        SmoothSheetAnimator.animatePanelVisibility(
            view = transientBanner,
            show = false,
            widthHintPx = w,
            slidePx = -dp(6).toFloat()
        )
    }

    private val hideBannerRunnable = Runnable { hideTransientBanner() }

    fun updateSuggestions(suggestions: List<SuggestionCandidate>, typingActive: Boolean) {
        currentSuggestions = suggestions
        hasTypedInField = typingActive
        if (!showAiDrawer && !aiPreviewState.isVisible) {
            renderTopStrip()
        }
    }

    fun showSuggestionStrip() {
        showAiDrawer = false
        renderTopStrip()
    }

    fun setFreshReplyClip(clipText: String?) {
        val normalized = clipText?.trim()?.takeIf { it.isNotEmpty() }
        if (freshReplyClipText == normalized) return
        freshReplyClipText = normalized
        if (!showAiDrawer && !aiPreviewState.isVisible && !(hasTypedInField && currentSuggestions.isNotEmpty())) {
            renderTopStrip()
        }
    }

    fun showAiPreviewState(state: AiPreviewState) {
        aiPreviewState = state.copy(llmLabel = state.llmLabel.ifBlank { activeLlmLabel })
        showAiDrawer = false
        hideTransientBanner()
        aiPreviewTabView.render(aiPreviewState, palette, keyTypeface)
        renderTopStrip()
    }

    fun updateAiPreviewStream(rawText: String) {
        aiPreviewTabView.updateStreaming(rawText)
    }

    fun updateAiPromptPreview(
        prompt: String,
        cursor: Int = prompt.length,
        liveMathResult: String? = null
    ) {
        val safeCursor = cursor.coerceIn(0, prompt.length)
        aiPreviewState = aiPreviewState.copy(promptText = prompt, promptCursor = safeCursor)
        aiPreviewTabView.updatePromptPreview(prompt, safeCursor, liveMathResult)
    }

    fun isAiPromptInputActive(): Boolean =
        aiPreviewState.isVisible &&
            isPreviewAllowedOnPage() &&
            aiPreviewState.mode.isAssistantMode() &&
            aiPreviewState.isPromptFocused

    fun clearAiPreview() {
        aiPreviewState = AiPreviewState()
        aiPreviewTabView.render(aiPreviewState, palette, keyTypeface)
        hideTransientBanner()
        renderTopStrip()
    }

    fun refreshLayout() {
        dismissPopups()
        renderTopStrip()
        aiPreviewTabView.render(
            if (isPreviewAllowedOnPage()) aiPreviewState else AiPreviewState(),
            palette,
            keyTypeface
        )
        renderKeyboardBody()
    }

    private fun isPreviewAllowedOnPage(): Boolean =
        controller.currentPage == KeyboardPage.QWERTY ||
            controller.currentPage == KeyboardPage.SYMBOLS_1 ||
            controller.currentPage == KeyboardPage.SYMBOLS_2

    fun updateHistoryItems(
        type: HistoryEntryType,
        items: List<DecodedHistoryItem>,
        renderNow: Boolean = true
    ) {
        activeHistoryType = type
        historyItems = items
        if (renderNow && controller.currentPage == KeyboardPage.CLIPBOARD) {
            renderKeyboardBody()
        }
    }

    fun updateRecentScreenshots(
        accessState: ScreenshotAccessState,
        screenshots: List<RecentScreenshot>,
        renderNow: Boolean = true
    ) {
        val changed = screenshotAccessState != accessState ||
            recentScreenshots.map { it.id } != screenshots.map { it.id }
        screenshotAccessState = accessState
        recentScreenshots = screenshots
        if (changed && renderNow &&
            controller.currentPage == KeyboardPage.CLIPBOARD &&
            activeHistoryType == HistoryEntryType.CLIPBOARD
        ) {
            renderKeyboardBody()
        }
    }

    fun updateVoiceState(modeLabel: String, isListening: Boolean, isSpeaking: Boolean, partialText: String) {
        sttModeLabel = modeLabel
        sttListening = isListening
        sttSpeaking = isSpeaking
        sttTranscriptPreview = partialText
        if (vttStatusTabView.isVisibleNow() || isListening || isSpeaking || partialText.isNotBlank()) {
            showAiDrawer = false
            hideTransientBanner()
            vttStatusTabView.showState(modeLabel, isListening, isSpeaking, partialText)
            if (!holdToTalkActive) {
                renderTopStrip()
            } else {
                activeMicCircleView?.let { styleMicCircleView(it, active = true) }
            }
        }
        if (controller.currentPage == KeyboardPage.VOICE) {
            sttStatusText?.text = when {
                isSpeaking -> "Speaking ($modeLabel)..."
                isListening -> "Listening ($modeLabel)..."
                partialText.startsWith("Transcribing") -> "Transcribing ($modeLabel)..."
                else -> "Tap Start to dictate ($modeLabel)"
            }
            sttTranscriptText?.text = partialText.ifEmpty { "Speak naturally — auto-stops in 1s (or hold Mic & release)" }
            sttActionButton?.text = if (isListening) "Stop & Insert" else "Start Mic"
        }
    }

    fun hideVttStatusTab() {
        holdToTalkActive = false
        holdStartRunnable?.let { handler.removeCallbacks(it) }
        holdStartRunnable = null
        sttListening = false
        sttSpeaking = false
        sttTranscriptPreview = ""
        vttStatusTabView.hide()
        renderTopStrip()
    }

    fun isVttVisible(): Boolean = vttStatusTabView.isVisibleNow()

    fun updateVoiceAudioLevel(rms: Float) {
        vttStatusTabView.updateAudioLevel(rms)
        sttLevelBar?.progress = (rms * 1500f).toInt().coerceIn(4, 100)
    }

    fun isInlineSearchActive(): Boolean = activeSearchMode != ActiveSearchMode.NONE

    fun handleInlineSearchChar(ch: String) {
        if (activeSearchMode == ActiveSearchMode.NONE) return
        inlineSearchQuery += ch
        if (activeSearchMode == ActiveSearchMode.CLIPBOARD) {
            clipboardFilterQuery = inlineSearchQuery
        }
        renderInlineSearchBar()
    }

    fun handleInlineSearchBackspace() {
        if (inlineSearchQuery.isNotEmpty()) {
            inlineSearchQuery = inlineSearchQuery.dropLast(1)
            if (activeSearchMode == ActiveSearchMode.CLIPBOARD) {
                clipboardFilterQuery = inlineSearchQuery
            }
            renderInlineSearchBar()
        } else {
            val prevMode = activeSearchMode
            exitInlineSearch()
            if (prevMode == ActiveSearchMode.CLIPBOARD) {
                clipboardFilterQuery = ""
                callbacks.onSwitchPage(KeyboardPage.CLIPBOARD)
            } else if (prevMode == ActiveSearchMode.EMOJI) {
                callbacks.onSwitchPage(KeyboardPage.EMOJI)
            }
        }
    }

    private fun enterInlineSearch(mode: ActiveSearchMode) {
        activeSearchMode = mode
        inlineSearchQuery = if (mode == ActiveSearchMode.CLIPBOARD) clipboardFilterQuery else ""
        controller.setPage(KeyboardPage.QWERTY)
        renderInlineSearchBar()
        renderTopStrip()
        renderKeyboardBody()
    }

    fun exitInlineSearch() {
        activeSearchMode = ActiveSearchMode.NONE
        inlineSearchQuery = ""
        val w = width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        SmoothSheetAnimator.animatePanelVisibility(
            view = inlineSearchBar,
            show = false,
            widthHintPx = w,
            slidePx = -dp(6).toFloat(),
            onHidden = {
                if (activeSearchMode == ActiveSearchMode.NONE) {
                    inlineSearchBar.removeAllViews()
                }
            }
        )
    }

    private fun renderInlineSearchBar() {
        if (activeSearchMode == ActiveSearchMode.NONE) {
            exitInlineSearch()
            return
        }
        val wasOpen = SmoothSheetAnimator.isPanelVisible(inlineSearchBar)
        inlineSearchBar.removeAllViews()

        val closeBtn = iconButton(R.drawable.ic_close, active = false) {
            val prevMode = activeSearchMode
            exitInlineSearch()
            callbacks.onSwitchPage(
                if (prevMode == ActiveSearchMode.CLIPBOARD) KeyboardPage.CLIPBOARD else KeyboardPage.EMOJI
            )
        }
        inlineSearchBar.addView(closeBtn, LayoutParams(dp(34), dp(34)).apply { setMargins(0, 0, dp(4), 0) })

        val hintText = if (activeSearchMode == ActiveSearchMode.CLIPBOARD) "Search clips..." else "Search emojis..."
        val queryChip = TextView(context).apply {
            text = if (inlineSearchQuery.isEmpty()) hintText else inlineSearchQuery
            setTextColor(if (inlineSearchQuery.isEmpty()) palette.mutedTextColor else palette.textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = keyTypeface
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.START
            setPadding(dp(8), 0, dp(8), 0)
            background = roundedDrawable(palette.modKeyBg, dp(8).toFloat())
            setOnClickListener {
                if (activeSearchMode == ActiveSearchMode.CLIPBOARD) {
                    exitInlineSearch()
                    callbacks.onSwitchPage(KeyboardPage.CLIPBOARD)
                }
            }
        }
        inlineSearchBar.addView(queryChip, LayoutParams(dp(112), dp(32)).apply { setMargins(0, 0, dp(6), 0) })

        val strip = if (activeSearchMode == ActiveSearchMode.CLIPBOARD) {
            val matches = ClipboardAnalyzer.filterHistoryItems(historyItems, inlineSearchQuery)
            ClipboardSheetView.createHorizontalSearchStrip(context, palette, keyTypeface, matches) { clipText ->
                exitInlineSearch()
                callbacks.onCommitChar(clipText)
            }
        } else {
            val matches = if (inlineSearchQuery.isBlank()) {
                recentEmojis.ifEmpty { listOf("🔥", "😂", "❤️", "👍", "✨", "🚀") }
            } else {
                EmojiCatalog.search(inlineSearchQuery, limit = 64)
            }
            EmojiSheetView.createHorizontalSearchStrip(context, palette, matches) { emoji ->
                callbacks.onCommitEmoji(emoji)
                exitInlineSearch()
            }
        }
        inlineSearchBar.addView(strip, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        if (!wasOpen) {
            val w = width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
            SmoothSheetAnimator.animatePanelVisibility(
                view = inlineSearchBar,
                show = true,
                widthHintPx = w,
                slidePx = -dp(6).toFloat()
            )
        }
    }

    private fun renderTopStrip() {
        val nextMode = when {
            aiPreviewState.isVisible && isPreviewAllowedOnPage() -> TopStripMode.AI_ACTIVE
            showAiDrawer -> TopStripMode.AI_DRAWER
            hasTypedInField && currentSuggestions.isNotEmpty() -> TopStripMode.SUGGESTIONS
            freshReplyClipText?.takeIf { controller.currentPage != KeyboardPage.CLIPBOARD } != null ->
                TopStripMode.REPLY_CAPSULE
            else -> TopStripMode.IDLE
        }
        val prevMode = lastTopStripMode
        lastTopStripMode = nextMode
        topStripContainer.removeAllViews()
        if (prevMode != null && prevMode != nextMode) {
            SmoothSheetAnimator.fadeTopStrip(topStripContainer)
        }

        if (aiPreviewState.isVisible && isPreviewAllowedOnPage()) {
            topStripContainer.addView(
                iconButton(R.drawable.ic_close, active = false) {
                    callbacks.onActionDiscardAiEdit()
                },
                LayoutParams(dp(34), dp(34)).apply { setMargins(dp(2), 0, dp(3), 0) }
            )
            val isLiveBlurGlass = palette.isGlassTheme &&
                (glassSourceGroup as? LiquidGlassBackdropCanvas)?.getBackdropMode() ==
                    com.localkey.storage.ime.GlassBackdropMode.LIVE_APP_BLUR
            val quickTools = buildList {
                add(Triple("$activeLlmLabel ▾", false) { callbacks.onToggleLlmProfile() })
                add(Triple("Speak", false) { callbacks.onActionSpeak() })
                add(Triple("1H", oneHandedMode != OneHandedMode.OFF) {
                    val next = when (oneHandedMode) {
                        OneHandedMode.OFF -> OneHandedMode.RIGHT
                        OneHandedMode.RIGHT -> OneHandedMode.LEFT
                        OneHandedMode.LEFT -> OneHandedMode.OFF
                    }
                    callbacks.onSetOneHandedMode(next)
                })
                if (isLiveBlurGlass) {
                    add(Triple("Shade", palette.whiteBgContrast) { callbacks.onToggleWhiteBgForApp() })
                }
                add(Triple("Priv", isIncognito) { callbacks.onToggleIncognito() })
            }
            quickTools.forEach { (label, active, action) ->
                val pill = pillButton(label, accent = active, onClick = action)
                topStripContainer.addView(
                    pill,
                    LayoutParams(0, dp(32), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
                )
            }
            val micActive = vttStatusTabView.isVisibleNow() || controller.currentPage == KeyboardPage.VOICE
            topStripContainer.addView(
                micCircleButton(active = micActive) { callbacks.onActionMic() },
                LayoutParams(dp(34), dp(34)).apply { setMargins(dp(3), 0, dp(2), 0) }
            )
            return
        }

        if (showAiDrawer) {
            topStripContainer.addView(
                iconButton(R.drawable.ic_close, active = false) {
                    showAiDrawer = false
                    renderTopStrip()
                },
                LayoutParams(dp(34), dp(34)).apply { setMargins(dp(2), 0, dp(2), 0) }
            )
            val actions = listOf(
                Triple("Ask", false) { callbacks.onOpenAiPreview(AiPreviewMode.ASK) },
                Triple("Code", false) { callbacks.onOpenAiPreview(AiPreviewMode.CODE) },
                Triple("Math", false) { callbacks.onOpenAiPreview(AiPreviewMode.MATH) },
                Triple("Fix", false) { callbacks.onOpenAiPreview(AiPreviewMode.FIX) },
                Triple("Reply", false) { callbacks.onOpenAiPreview(AiPreviewMode.REPLY) },
                Triple("Speak", false) { callbacks.onActionSpeak() },
                Triple("1H", oneHandedMode != OneHandedMode.OFF) {
                    val next = when (oneHandedMode) {
                        OneHandedMode.OFF -> OneHandedMode.RIGHT
                        OneHandedMode.RIGHT -> OneHandedMode.LEFT
                        OneHandedMode.LEFT -> OneHandedMode.OFF
                    }
                    callbacks.onSetOneHandedMode(next)
                },
                Triple("Priv", isIncognito) { callbacks.onToggleIncognito() }
            )
            actions.forEach { (label, active, action) ->
                val pill = pillButton(label, accent = active, onClick = action)
                if (label == "Speak") {
                    pill.setOnLongClickListener {
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        openTtsVoicePicker(activeVoiceId, activeSpeedLabel, "Pick voice or speed")
                        true
                    }
                }
                topStripContainer.addView(
                    pill,
                    LayoutParams(0, dp(32), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
                )
            }
            return
        }

        // Left AI trigger: full "✦ AI" capsule when idle, compact "✦" circle when typing suggestions or showing quick reply
        val replyClipPrompt = freshReplyClipText?.takeIf { controller.currentPage != KeyboardPage.CLIPBOARD }
        val showExpandedAiPill = !(hasTypedInField && currentSuggestions.isNotEmpty()) && replyClipPrompt == null
        if (showExpandedAiPill) {
            topStripContainer.addView(
                aiTriggerCapsule {
                    callbacks.onOpenAiPreview(AiPreviewMode.ASK)
                },
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(32)).apply { setMargins(dp(4), 0, dp(6), 0) }
            )
        } else {
            topStripContainer.addView(
                iconButton(R.drawable.ic_sparkle, active = true) {
                    callbacks.onOpenAiPreview(AiPreviewMode.ASK)
                },
                LayoutParams(dp(34), dp(34)).apply { setMargins(dp(2), 0, dp(2), 0) }
            )
        }

        if (hasTypedInField && currentSuggestions.isNotEmpty()) {
            // Keep Clipboard 1 tap away even while typing suggestions are shown
            topStripContainer.addView(
                iconButton(R.drawable.ic_clipboard, active = controller.currentPage == KeyboardPage.CLIPBOARD) {
                    toggleClipboardSheet()
                },
                LayoutParams(dp(34), dp(34)).apply { setMargins(0, 0, dp(2), 0) }
            )

            // Sleek borderless typographic suggestion strip
            currentSuggestions.forEachIndexed { index, candidate ->
                if (index > 0) {
                    val divider = View(context).apply { setBackgroundColor(palette.dividerColor) }
                    topStripContainer.addView(divider, LayoutParams(dp(1), dp(18)))
                }
                val isPrimary = index == 0 && candidate.isCorrection
                val chip = TextView(context).apply {
                    text = candidate.text
                    setTextColor(if (isPrimary) palette.accentHighlight else palette.textColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    typeface = if (isPrimary) Typeface.DEFAULT_BOLD else keyTypeface
                    if (palette.isGlassTheme) {
                        val shadowColor = if (palette.whiteBgContrast) 0xA8000000.toInt() else 0x55000000
                        setShadowLayer(dp(2).toFloat(), 0f, dp(1).toFloat(), shadowColor)
                    }
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setOnClickListener {
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        callbacks.onSuggestionPicked(candidate)
                    }
                }
                topStripContainer.addView(chip, LayoutParams(0, dp(34), 1f))
            }
        } else if (replyClipPrompt != null) {
            topStripContainer.addView(
                iconButton(R.drawable.ic_clipboard, active = false) {
                    toggleClipboardSheet()
                },
                LayoutParams(dp(34), dp(34)).apply { setMargins(0, 0, dp(4), 0) }
            )
            topStripContainer.addView(
                buildQuickPasteCapsule(replyClipPrompt),
                LayoutParams(0, dp(32), 1f).apply { setMargins(0, 0, dp(4), 0) }
            )
        } else {
            // Clean evenly-spaced circular idle tools
            val tools = listOf(
                Triple(R.drawable.ic_clipboard, controller.currentPage == KeyboardPage.CLIPBOARD) {
                    toggleClipboardSheet()
                },
                Triple(R.drawable.ic_emoji, controller.currentPage == KeyboardPage.EMOJI) {
                    if (controller.currentPage == KeyboardPage.EMOJI) {
                        callbacks.onSwitchPage(KeyboardPage.QWERTY)
                    } else {
                        callbacks.onSwitchPage(KeyboardPage.EMOJI)
                    }
                },
                Triple(R.drawable.ic_incognito, isIncognito) { callbacks.onToggleIncognito() },
                Triple(R.drawable.ic_settings, false) { callbacks.onOpenSettings() }
            )
            tools.forEach { (iconRes, active, action) ->
                val wrapper = FrameLayout(context)
                val btn = iconButton(iconRes, active = active, onClick = action)
                wrapper.addView(btn, FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER))
                topStripContainer.addView(wrapper, LayoutParams(0, dp(34), 1f))
            }
        }

        // Right-pinned tonal circular Mic button
        val micActive = vttStatusTabView.isVisibleNow() || controller.currentPage == KeyboardPage.VOICE
        topStripContainer.addView(
            micCircleButton(active = micActive) {
                callbacks.onActionMic()
            },
            LayoutParams(dp(34), dp(34)).apply { setMargins(dp(4), 0, dp(4), 0) }
        )
    }

    private fun toggleClipboardSheet() {
        if (controller.currentPage == KeyboardPage.CLIPBOARD) {
            callbacks.onSwitchPage(KeyboardPage.QWERTY)
        } else {
            callbacks.onOpenHistory(activeHistoryType)
        }
    }

    private fun renderKeyboardBody() {
        val currentPage = controller.currentPage
        val prevPage = lastRenderedPage
        val isPageChange = prevPage != null && prevPage != currentPage
        val isClipboardSubChange = !isPageChange &&
            currentPage == KeyboardPage.CLIPBOARD &&
            prevPage == KeyboardPage.CLIPBOARD &&
            (lastRenderedHistoryType != activeHistoryType || lastRenderedVoicePickerExpanded != clipboardVoicePickerExpanded)

        lastRenderedPage = currentPage
        lastRenderedHistoryType = activeHistoryType
        lastRenderedVoicePickerExpanded = clipboardVoicePickerExpanded

        activeGrid = null
        val newContent: View = when (currentPage) {
            KeyboardPage.QWERTY -> getOrCreateQwertyContent()
            KeyboardPage.SYMBOLS_1 -> buildGridContent(KeyboardLayouts.symbols1Rows, isQwerty = false)
            KeyboardPage.SYMBOLS_2 -> buildGridContent(KeyboardLayouts.symbols2Rows, isQwerty = false)
            KeyboardPage.NUMPAD -> buildGridContent(KeyboardLayouts.numpadRows, isQwerty = false)
            KeyboardPage.EMOJI -> {
                exitInlineSearch()
                EmojiSheetView(
                    context = context,
                    palette = palette,
                    recentEmojis = recentEmojis,
                    activeCategoryId = activeEmojiCategoryId,
                    onSelectCategory = { catId ->
                        activeEmojiCategoryId = catId
                        renderKeyboardBody()
                    },
                    onEmojiClick = { emoji -> callbacks.onCommitEmoji(emoji) },
                    onBackToAbc = { callbacks.onSwitchPage(KeyboardPage.QWERTY) },
                    onOpenSearch = { enterInlineSearch(ActiveSearchMode.EMOJI) },
                    onBackspace = { callbacks.onBackspace() }
                )
            }
            KeyboardPage.CLIPBOARD -> {
                exitInlineSearch()
                ClipboardSheetView(
                    context = context,
                    palette = palette,
                    keyTypeface = keyTypeface,
                    activeHistoryType = activeHistoryType,
                    historyItems = historyItems,
                    searchQuery = clipboardFilterQuery,
                    selectedVoiceId = activeVoiceId,
                    speechSpeedLabel = activeSpeedLabel,
                    voicePickerExpanded = clipboardVoicePickerExpanded,
                    onToggleVoicePicker = {
                        clipboardVoicePickerExpanded = !clipboardVoicePickerExpanded
                        renderKeyboardBody()
                    },
                    onSelectVoice = { voiceId ->
                        clipboardVoicePickerExpanded = false
                        callbacks.onSelectTtsVoice(voiceId, replayCurrent = false)
                    },
                    onCycleSpeed = {
                        callbacks.onCycleTtsSpeed(replayCurrent = false)
                    },
                    onSwitchToAbc = {
                        clipboardVoicePickerExpanded = false
                        clipboardFilterQuery = ""
                        callbacks.onSwitchPage(KeyboardPage.QWERTY)
                    },
                    onSelectHistoryType = { type -> callbacks.onOpenHistory(type) },
                    onOpenSearch = { enterInlineSearch(ActiveSearchMode.CLIPBOARD) },
                    onClearSearchFilter = {
                        clipboardFilterQuery = ""
                        renderKeyboardBody()
                    },
                    onClearHistoryType = { type ->
                        clipboardFilterQuery = ""
                        callbacks.onClearHistoryType(type)
                    },
                    onPasteText = { text -> callbacks.onCommitChar(text) },
                    onSpeakClip = { text -> callbacks.onSpeakText(text) },
                    onAnalyzeClipWithAi = { text ->
                        clipboardFilterQuery = ""
                        callbacks.onAnalyzeClipWithAi(text)
                    },
                    onReplyClip = { text ->
                        clipboardFilterQuery = ""
                        callbacks.onReplyToClip(text)
                    },
                    onTogglePin = { id, type -> callbacks.onToggleHistoryPin(id, type) },
                    onDeleteItem = { id, type -> callbacks.onDeleteHistoryItem(id, type) },
                    screenshotAccessState = screenshotAccessState,
                    recentScreenshots = recentScreenshots,
                    onRequestScreenshotPermission = { callbacks.onRequestScreenshotPermission() },
                    onPasteScreenshot = { shot -> callbacks.onPasteScreenshot(shot) },
                    onBindScreenshotThumbnail = { shot, imageView ->
                        callbacks.onBindScreenshotThumbnail(shot, imageView)
                    },
                    glassBackdrop = glassSourceGroup as? LiquidGlassBackdropCanvas
                )
            }
            KeyboardPage.VOICE -> {
                exitInlineSearch()
                buildVoiceSheet()
            }
        }

        val expandingSheet = currentPage == KeyboardPage.EMOJI ||
            currentPage == KeyboardPage.CLIPBOARD ||
            currentPage == KeyboardPage.VOICE
        SmoothSheetAnimator.swapPage(
            container = keyboardBody,
            newContent = newContent,
            animatePageTransition = isPageChange,
            animateSubCrossfade = isClipboardSubChange,
            directionUp = expandingSheet,
            slidePx = dp(12).toFloat()
        )
    }

    private fun getOrCreateQwertyContent(): View {
        val signature = "${palette.hashCode()}:${palette.whiteBgContrast}:$showNumberRow:${heightPreset.name}:${oneHandedMode.name}:${enterAction.name}:$isFloatingMode:${System.identityHashCode(glassSourceGroup)}"
        val existingView = cachedQwertyView
        val existingGrid = cachedQwertyGrid
        if (existingView != null && existingGrid != null && cachedQwertySignature == signature) {
            existingView.animate().cancel()
            existingView.alpha = 1f
            existingView.translationY = 0f
            (existingView.parent as? ViewGroup)?.removeView(existingView)
            activeGrid = existingGrid
            existingGrid.syncShiftVisuals()
            return existingView
        }
        val built = buildGridContent(KeyboardLayouts.qwertyRows(showNumberRow), isQwerty = true)
        cachedQwertyView = built
        cachedQwertyGrid = activeGrid
        cachedQwertySignature = signature
        return built
    }

    private fun buildGridContent(rows: List<KeyRowSpec>, isQwerty: Boolean): View {
        val grid = MultiTouchKeyboardGrid(
            context = context,
            rows = rows,
            isQwerty = isQwerty,
            controller = controller,
            palette = palette,
            enterAction = enterAction,
            keyTypeface = keyCapTypeface,
            callbacks = callbacks,
            compactHeight = isFloatingMode,
            heightPreset = heightPreset,
            adaptiveTracker = adaptiveTracker,
            onCharTapPoint = onCharTapPoint,
            onSwipeCompleted = onSwipeCompleted,
            onShowKeyPreview = { anchor, glyph -> showKeyPreview(anchor, glyph) },
            onDismissKeyPreview = { dismissKeyPreview() },
            onShowAlternates = { anchor, alts -> showAlternatesPopup(anchor, alts) },
            onDismissAlternates = { dismissAlternatesPopup() },
            glassBackdrop = glassSourceGroup as? LiquidGlassBackdropCanvas
        )
        activeGrid = grid
        return if (!isFloatingMode && oneHandedMode != OneHandedMode.OFF) {
            val dockRow = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val rail = buildOneHandedSideRail()
            if (oneHandedMode == OneHandedMode.RIGHT) {
                dockRow.addView(rail, LayoutParams(0, LayoutParams.WRAP_CONTENT, 0.20f))
                dockRow.addView(grid, LayoutParams(0, LayoutParams.WRAP_CONTENT, 0.80f))
            } else {
                dockRow.addView(grid, LayoutParams(0, LayoutParams.WRAP_CONTENT, 0.80f))
                dockRow.addView(rail, LayoutParams(0, LayoutParams.WRAP_CONTENT, 0.20f))
            }
            dockRow
        } else {
            grid
        }
    }

    private fun buildOneHandedSideRail(): LinearLayout =
        LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(8), dp(4), dp(8))

            fun railBtn(label: String, onClick: () -> Unit): TextView = TextView(context).apply {
                text = label
                setTextColor(palette.textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = keyCapTypeface
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(palette.surfaceCardBg)
                    setStroke(dp(1), palette.dividerColor)
                }
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onClick()
                }
            }

            addView(
                railBtn("⛶") { callbacks.onSetOneHandedMode(OneHandedMode.OFF) },
                LayoutParams(dp(40), dp(40)).apply { setMargins(0, dp(4), 0, dp(10)) }
            )
            addView(
                railBtn("⇄") {
                    val flipped = if (oneHandedMode == OneHandedMode.LEFT) OneHandedMode.RIGHT else OneHandedMode.LEFT
                    callbacks.onSetOneHandedMode(flipped)
                },
                LayoutParams(dp(40), dp(40)).apply { setMargins(0, dp(4), 0, dp(4)) }
            )
        }

    private fun showKeyPreview(anchor: View, glyph: String) {
        dismissKeyPreview()
        val bubble = TextView(context).apply {
            text = glyph
            setTextColor(palette.textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            typeface = keyCapTypeface
            gravity = Gravity.CENTER
            background = if (palette.isGlassTheme) {
                palette.keyDrawable(
                    isModifier = false,
                    isAccent = false,
                    radiusPx = dp(18).toFloat(),
                    lipPx = dp(1),
                    isCardSurface = true
                )
            } else {
                roundedDrawable(palette.popupBg, dp(10).toFloat())
            }
        }
        val width = maxOf(anchor.width + if (palette.isGlassTheme) dp(6) else 0, dp(46))
        val height = dp(54)
        val popup = PopupWindow(bubble, width, height, false).apply {
            elevation = dp(8).toFloat()
            isTouchable = false
        }
        val xOff = (anchor.width - width) / 2
        val yOff = -(anchor.height + height + dp(4))
        runCatching { popup.showAsDropDown(anchor, xOff, yOff) }
        keyPreviewPopup = popup
    }

    private fun showAlternatesPopup(anchor: View, alternates: List<String>) {
        dismissAlternatesPopup()
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            background = if (palette.isGlassTheme) {
                palette.keyDrawable(
                    isModifier = false,
                    isAccent = false,
                    radiusPx = dp(18).toFloat(),
                    lipPx = dp(1),
                    pillCorners = true,
                    isCardSurface = true
                )
            } else {
                roundedDrawable(palette.popupBg, dp(10).toFloat())
            }
            setPadding(dp(8), dp(5), dp(8), dp(5))
        }
        alternates.forEach { alt ->
            val tv = TextView(context).apply {
                text = alt
                setTextColor(palette.textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = keyCapTypeface
                gravity = Gravity.CENTER
                setPadding(dp(11), dp(7), dp(11), dp(7))
                setOnClickListener {
                    callbacks.onCommitChar(alt)
                    dismissAlternatesPopup()
                }
            }
            row.addView(tv)
        }
        val popup = PopupWindow(row, LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, false).apply {
            isOutsideTouchable = true
            elevation = dp(8).toFloat()
        }
        row.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
        runCatching { popup.showAsDropDown(anchor, 0, -(anchor.height + row.measuredHeight + dp(6))) }
        alternatesPopup = popup
    }

    private fun dismissKeyPreview() {
        keyPreviewPopup?.dismiss()
        keyPreviewPopup = null
    }

    private fun dismissAlternatesPopup() {
        alternatesPopup?.dismiss()
        alternatesPopup = null
    }

    private fun dismissPopups() {
        dismissKeyPreview()
        dismissAlternatesPopup()
    }

    private fun buildVoiceSheet(): LinearLayout {
        val root = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(6))
        }
        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(
            pillButton("ABC", accent = false) { callbacks.onActionCancelMic() },
            LayoutParams(dp(54), dp(34)).apply { setMargins(0, 0, dp(6), 0) }
        )
        header.addView(
            pillButton(sttModeLabel, accent = true) { callbacks.onToggleSttMode() },
            LayoutParams(0, dp(34), 1f)
        )
        root.addView(header)

        val statusTv = TextView(context).apply {
            setTextColor(palette.textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(8))
            text = when {
                sttSpeaking -> "Speaking ($sttModeLabel)..."
                sttListening -> "Listening ($sttModeLabel)..."
                else -> "Ready ($sttModeLabel)"
            }
        }
        sttStatusText = statusTv
        root.addView(statusTv)

        val levelBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 6
            setPadding(dp(16), dp(4), dp(16), dp(8))
        }
        sttLevelBar = levelBar
        root.addView(levelBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(20)))

        val transcriptTv = TextView(context).apply {
            setTextColor(palette.mutedTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
            maxLines = 3
            setPadding(dp(8), dp(8), dp(8), dp(16))
            text = sttTranscriptPreview.ifEmpty { "Speak naturally — auto-stops after 2s silence" }
        }
        sttTranscriptText = transcriptTv
        root.addView(transcriptTv)

        val actions = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
        }
        actions.addView(
            pillButton("Cancel", accent = false) { callbacks.onActionCancelMic() },
            LayoutParams(0, dp(42), 1f).apply { setMargins(dp(4), 0, dp(4), 0) }
        )
        val actionBtn = pillButton(if (sttListening) "Stop & Insert" else "Start Mic", accent = true) {
            if (sttListening) callbacks.onActionStopMic() else callbacks.onActionMic()
        }
        sttActionButton = actionBtn
        actions.addView(
            actionBtn,
            LayoutParams(0, dp(42), 1.4f).apply { setMargins(dp(4), 0, dp(4), 0) }
        )
        root.addView(actions)
        return root
    }

    private fun aiTriggerCapsule(onClick: () -> Unit): View {
        val pill = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(10), 0, dp(11), 0)
            if (palette.isGlassTheme) {
                background = palette.keyDrawable(
                    isModifier = true,
                    isAccent = false,
                    radiusPx = dp(16).toFloat(),
                    lipPx = dp(1),
                    pillCorners = true
                )
                bindGlassOptics(glassSourceGroup as? LiquidGlassBackdropCanvas)
            } else {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(palette.accentContainerBg)
                    setStroke(
                        dp(1),
                        Color.argb(
                            115,
                            Color.red(palette.accentHighlight),
                            Color.green(palette.accentHighlight),
                            Color.blue(palette.accentHighlight)
                        )
                    )
                    cornerRadius = 999f
                }
            }
            addView(
                ImageView(context).apply {
                    setImageResource(R.drawable.ic_sparkle)
                    setColorFilter(palette.accentHighlight)
                    scaleType = ImageView.ScaleType.CENTER_INSIDE
                },
                LayoutParams(dp(15), dp(15)).apply { setMargins(0, 0, dp(4), 0) }
            )
            addView(
                TextView(context).apply {
                    text = "AI"
                    setTextColor(palette.accentHighlight)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = keyTypeface
                    includeFontPadding = false
                    if (palette.isGlassTheme) {
                        setShadowLayer(dp(2).toFloat(), 0f, dp(1).toFloat(), 0x99000000.toInt())
                    }
                }
            )
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        }
        return pill
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun micCircleButton(active: Boolean, onClick: () -> Unit): ImageView =
        ImageView(context).apply {
            setImageResource(R.drawable.ic_mic)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(8), dp(8), dp(8), dp(8))
            styleMicCircleView(this, active)
            activeMicCircleView = this

            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        holdStartRunnable?.let { handler.removeCallbacks(it) }
                        holdToTalkActive = false
                        v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80L).start()
                        if (!active && !sttListening) {
                            val runnable = Runnable {
                                holdToTalkActive = true
                                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                styleMicCircleView(this, active = true)
                                callbacks.onActionMic()
                            }
                            holdStartRunnable = runnable
                            handler.postDelayed(runnable, 240L)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(80L).start()
                        holdStartRunnable?.let { handler.removeCallbacks(it) }
                        holdStartRunnable = null
                        if (holdToTalkActive) {
                            holdToTalkActive = false
                            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            callbacks.onActionStopMic()
                            renderTopStrip()
                        } else {
                            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onClick()
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(80L).start()
                        holdStartRunnable?.let { handler.removeCallbacks(it) }
                        holdStartRunnable = null
                        if (holdToTalkActive) {
                            holdToTalkActive = false
                            callbacks.onActionStopMic()
                            renderTopStrip()
                        }
                        true
                    }
                    else -> false
                }
            }
        }

    private fun buildQuickPasteCapsule(clipText: String): View {
        val otpCode = ClipboardAnalyzer.extractOtpCode(clipText)
        val pasteValue = otpCode ?: clipText
        val displaySnippet = (otpCode ?: clipText.replace('\n', ' ').trim())
        val labelText = if (otpCode != null) "Paste OTP: $otpCode" else "Paste: \"$displaySnippet\""
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            if (palette.isGlassTheme) {
                background = palette.keyDrawable(
                    isModifier = true,
                    isAccent = false,
                    radiusPx = dp(16).toFloat(),
                    lipPx = dp(1),
                    pillCorners = true
                )
                bindGlassOptics(glassSourceGroup as? LiquidGlassBackdropCanvas)
            } else {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 999f
                    setColor(palette.accentContainerBg)
                    setStroke(
                        dp(1),
                        Color.argb(
                            170,
                            Color.red(palette.accentHighlight),
                            Color.green(palette.accentHighlight),
                            Color.blue(palette.accentHighlight)
                        )
                    )
                }
            }
            setPadding(dp(10), 0, dp(4), 0)
            val tapArea = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(
                    ImageView(context).apply {
                        setImageResource(R.drawable.ic_paste)
                        setColorFilter(palette.accentHighlight)
                        scaleType = ImageView.ScaleType.CENTER_INSIDE
                    },
                    LayoutParams(dp(14), dp(14)).apply { setMargins(0, 0, dp(6), 0) }
                )
                addView(
                    TextView(context).apply {
                        text = labelText
                        setTextColor(palette.accentHighlight)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        typeface = keyTypeface
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        gravity = Gravity.CENTER_VERTICAL
                        if (palette.isGlassTheme) {
                            val shadowColor = if (palette.whiteBgContrast) 0xA8000000.toInt() else 0x55000000
                            setShadowLayer(dp(2).toFloat(), 0f, dp(1).toFloat(), shadowColor)
                        }
                    },
                    LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
                )
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    callbacks.onQuickPasteClip(pasteValue)
                }
            }
            addView(tapArea, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            addView(
                ImageView(context).apply {
                    setImageResource(R.drawable.ic_close)
                    setColorFilter(palette.mutedTextColor)
                    scaleType = ImageView.ScaleType.CENTER_INSIDE
                    setPadding(dp(6), dp(6), dp(6), dp(6))
                    setOnClickListener {
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        callbacks.onDismissFreshReplyClip()
                    }
                },
                LayoutParams(dp(26), dp(26))
            )
        }
        return row
    }

    private fun styleMicCircleView(view: ImageView, active: Boolean) {
        if (palette.isGlassTheme) {
            view.setColorFilter(if (active) palette.accentOnColor else palette.textColor)
            view.background = palette.keyDrawable(
                isModifier = !active,
                isAccent = active,
                radiusPx = dp(17).toFloat(),
                lipPx = dp(1),
                pillCorners = true
            )
            view.bindGlassOptics(glassSourceGroup as? LiquidGlassBackdropCanvas)
            return
        }
        view.setColorFilter(if (active) palette.accentOnColor else palette.accentHighlight)
        view.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (active) palette.accentBg else palette.surfaceCardBg)
            if (!active) {
                setStroke(
                    dp(1),
                    Color.argb(
                        145,
                        Color.red(palette.dividerColor),
                        Color.green(palette.dividerColor),
                        Color.blue(palette.dividerColor)
                    )
                )
            }
        }
    }

    private fun iconButton(resId: Int, active: Boolean, onClick: () -> Unit): ImageView =
        ImageView(context).apply {
            setImageResource(resId)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(7), dp(7), dp(7), dp(7))
            if (palette.isGlassTheme) {
                setColorFilter(if (active) palette.accentOnColor else palette.textColor)
                background = palette.keyDrawable(
                    isModifier = !active,
                    isAccent = active,
                    radiusPx = dp(17).toFloat(),
                    lipPx = dp(1),
                    pillCorners = true
                )
                bindGlassOptics(glassSourceGroup as? LiquidGlassBackdropCanvas)
            } else {
                setColorFilter(if (active) palette.accentHighlight else palette.mutedTextColor)
                background = if (active) {
                    GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(palette.accentContainerBg)
                    }
                } else {
                    roundedDrawable(Color.TRANSPARENT, 999f)
                }
            }
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        }

    private fun pillButton(label: String, accent: Boolean, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            setTextColor(
                when {
                    accent && palette.isGlassTheme -> palette.accentOnColor
                    accent -> palette.accentHighlight
                    else -> palette.textColor
                }
            )
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (palette.isGlassTheme) 11f else 12f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            maxLines = 1
            background = if (palette.isGlassTheme) {
                palette.keyDrawable(
                    isModifier = !accent,
                    isAccent = accent,
                    radiusPx = dp(16).toFloat(),
                    lipPx = dp(1),
                    pillCorners = true
                )
            } else {
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 999f
                    setColor(if (accent) palette.accentContainerBg else palette.surfaceCardBg)
                    setStroke(
                        dp(1),
                        if (accent) palette.accentHighlight else palette.dividerColor
                    )
                }
            }
            if (palette.isGlassTheme) {
                bindGlassOptics(glassSourceGroup as? LiquidGlassBackdropCanvas)
            }
            setPadding(dp(if (palette.isGlassTheme) 3 else 6), 0, dp(if (palette.isGlassTheme) 3 else 6), 0)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        }

    private fun roundedDrawable(color: Int, radiusPx: Float): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(color)
            cornerRadius = radiusPx
        }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
