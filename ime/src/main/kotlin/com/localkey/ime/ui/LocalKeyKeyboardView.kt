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
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.localkey.ime.R
import com.localkey.ime.ai.PendingAiEdit
import com.localkey.ime.ai.TextDiffUtil
import com.localkey.ime.layout.EmojiCatalog
import com.localkey.ime.layout.EnterAction
import com.localkey.ime.layout.KeyRole
import com.localkey.ime.layout.KeyRowSpec
import com.localkey.ime.layout.KeySpec
import com.localkey.ime.layout.KeyboardInputController
import com.localkey.ime.layout.KeyboardLayouts
import com.localkey.ime.layout.KeyboardPage
import com.localkey.ime.layout.ShiftState
import com.localkey.ime.spell.SuggestionCandidate
import com.localkey.storage.history.DecodedHistoryItem
import com.localkey.storage.history.HistoryEntryType
import com.localkey.storage.ime.KeyboardTheme
import kotlin.math.abs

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
    fun onActionFixGrammar()
    fun onActionSuggestReplies()
    fun onActionRewriteTone(tone: String)
    fun onActionApplyAiEdit()
    fun onActionUndoAiEdit()
    fun onActionDiscardAiEdit()
    fun onActionMic()
    fun onActionStopMic()
    fun onActionCancelMic()
    fun onToggleSttMode()
    fun onActionSpeak()
    fun onToggleIncognito()
    fun onOpenSettings()
    fun onOpenHistory(type: HistoryEntryType)
    fun onToggleHistoryPin(id: String, type: HistoryEntryType)
    fun onDeleteHistoryItem(id: String, type: HistoryEntryType)
    fun onClearHistoryType(type: HistoryEntryType)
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
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val keyTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    private var palette = KeyboardThemePalette.forTheme(KeyboardTheme.MATERIAL_OBSIDIAN)
    private var showNumberRow = true
    private var enterAction = EnterAction.RETURN
    private var recentEmojis: List<String> = emptyList()

    private val transientBanner: LinearLayout
    private val transientBannerText: TextView
    private val topStripContainer: LinearLayout
    private val emojiSearchBar: LinearLayout
    private val keyboardBody: FrameLayout

    private var showAiDrawer = false
    private var showTonePicker = false
    private var hasTypedInField = false
    private var emojiSearchMode = false
    private var emojiSearchQuery = ""
    private var pendingAiEdit: PendingAiEdit? = null
    private var lastAppliedAiEdit: PendingAiEdit? = null
    private var activeEmojiCategoryId = "smileys"
    private var activeHistoryType: HistoryEntryType = HistoryEntryType.CLIPBOARD
    private var historyItems: List<DecodedHistoryItem> = emptyList()
    private var sttModeLabel: String = "Zipformer Live"
    private var sttListening: Boolean = false
    private var sttSpeaking: Boolean = false
    private var sttTranscriptPreview: String = ""
    private var sttLevelBar: ProgressBar? = null
    private var sttStatusText: TextView? = null
    private var sttTranscriptText: TextView? = null
    private var currentSuggestions: List<SuggestionCandidate> = emptyList()
    private var activeLlmLabel: String = "0.6B"
    private var isIncognito: Boolean = false
    private var alternatesPopup: PopupWindow? = null
    private var keyPreviewPopup: PopupWindow? = null

    init {
        orientation = VERTICAL
        setBackgroundColor(palette.background)
        applyBottomInsetPadding(minBottomPx = dp(24))

        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            applyBottomInsetPadding(maxOf(navBottom + dp(6), dp(24)))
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

        emojiSearchBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(palette.topBarBg)
            setPadding(dp(8), dp(2), dp(8), dp(4))
            visibility = View.GONE
        }
        addView(emojiSearchBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(42)))

        keyboardBody = FrameLayout(context).apply {
            setPadding(dp(3), dp(4), dp(3), dp(2))
        }
        addView(keyboardBody, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        renderTopStrip()
        renderKeyboardBody()
    }

    fun applyConfig(
        theme: KeyboardTheme,
        numberRowEnabled: Boolean,
        action: EnterAction,
        recents: List<String>
    ) {
        palette = KeyboardThemePalette.forTheme(theme)
        showNumberRow = numberRowEnabled
        enterAction = action
        recentEmojis = recents
        setBackgroundColor(palette.background)
        topStripContainer.setBackgroundColor(palette.topBarBg)
        transientBanner.setBackgroundColor(palette.topBarBg)
        emojiSearchBar.setBackgroundColor(palette.topBarBg)
        renderTopStrip()
        renderKeyboardBody()
    }

    fun updateStatus(llmLabel: String, incognito: Boolean, transientMessage: String? = null) {
        activeLlmLabel = llmLabel
        isIncognito = incognito
        if (!transientMessage.isNullOrBlank()) {
            showTransientBanner(transientMessage)
        }
        renderTopStrip()
    }

    fun showTransientBanner(message: String, autoHideMs: Long = 3500L) {
        handler.removeCallbacks(hideBannerRunnable)
        transientBannerText.text = message
        transientBanner.visibility = View.VISIBLE
        if (autoHideMs > 0L) {
            handler.postDelayed(hideBannerRunnable, autoHideMs)
        }
    }

    fun hideTransientBanner() {
        handler.removeCallbacks(hideBannerRunnable)
        transientBanner.visibility = View.GONE
    }

    private val hideBannerRunnable = Runnable { transientBanner.visibility = View.GONE }

    fun updateSuggestions(suggestions: List<SuggestionCandidate>, typingActive: Boolean) {
        currentSuggestions = suggestions
        hasTypedInField = typingActive
        if (!showAiDrawer && pendingAiEdit == null && lastAppliedAiEdit == null) {
            renderTopStrip()
        }
    }

    fun showSuggestionStrip() {
        showAiDrawer = false
        renderTopStrip()
    }

    fun showAiPreview(edit: PendingAiEdit) {
        pendingAiEdit = edit
        lastAppliedAiEdit = null
        showTonePicker = false
        showTransientBanner("${edit.label}: ${TextDiffUtil.summarizeWordDiff(edit.originalText, edit.proposedText)}", autoHideMs = 0L)
        renderTopStrip()
    }

    fun showUndoAiOption(applied: PendingAiEdit) {
        pendingAiEdit = null
        lastAppliedAiEdit = applied
        showTransientBanner("Applied ${applied.label}", autoHideMs = 4000L)
        renderTopStrip()
    }

    fun clearAiPreview() {
        pendingAiEdit = null
        lastAppliedAiEdit = null
        showTonePicker = false
        hideTransientBanner()
        renderTopStrip()
    }

    fun refreshLayout() {
        dismissPopups()
        renderTopStrip()
        renderKeyboardBody()
    }

    fun updateHistoryItems(type: HistoryEntryType, items: List<DecodedHistoryItem>) {
        activeHistoryType = type
        historyItems = items
        if (controller.currentPage == KeyboardPage.CLIPBOARD) {
            renderKeyboardBody()
        }
    }

    fun updateVoiceState(modeLabel: String, isListening: Boolean, isSpeaking: Boolean, partialText: String) {
        sttModeLabel = modeLabel
        sttListening = isListening
        sttSpeaking = isSpeaking
        sttTranscriptPreview = partialText
        if (controller.currentPage == KeyboardPage.VOICE) {
            sttStatusText?.text = when {
                isSpeaking -> "Speaking ($modeLabel)..."
                isListening -> "Listening ($modeLabel)..."
                else -> "Tap Start to dictate ($modeLabel)"
            }
            sttTranscriptText?.text = partialText.ifEmpty { "Speak naturally — auto-stops after 2s silence" }
        }
    }

    fun updateVoiceAudioLevel(rms: Float) {
        sttLevelBar?.progress = (rms * 400f).toInt().coerceIn(4, 100)
    }

    fun isEmojiSearchActive(): Boolean = emojiSearchMode

    fun handleEmojiSearchChar(ch: String) {
        emojiSearchQuery += ch
        renderEmojiSearchBar()
    }

    fun handleEmojiSearchBackspace() {
        if (emojiSearchQuery.isNotEmpty()) {
            emojiSearchQuery = emojiSearchQuery.dropLast(1)
            renderEmojiSearchBar()
        } else {
            exitEmojiSearch()
        }
    }

    private fun enterEmojiSearch() {
        emojiSearchMode = true
        emojiSearchQuery = ""
        controller.setPage(KeyboardPage.QWERTY)
        renderEmojiSearchBar()
        renderKeyboardBody()
    }

    fun exitEmojiSearch() {
        emojiSearchMode = false
        emojiSearchQuery = ""
        emojiSearchBar.visibility = View.GONE
    }

    private fun renderEmojiSearchBar() {
        emojiSearchBar.removeAllViews()
        emojiSearchBar.visibility = View.VISIBLE

        val closeBtn = iconButton(R.drawable.ic_close, active = false) {
            exitEmojiSearch()
            callbacks.onSwitchPage(KeyboardPage.EMOJI)
        }
        emojiSearchBar.addView(closeBtn, LayoutParams(dp(34), dp(34)).apply { setMargins(0, 0, dp(4), 0) })

        val queryChip = TextView(context).apply {
            text = if (emojiSearchQuery.isEmpty()) "Type to search..." else emojiSearchQuery
            setTextColor(if (emojiSearchQuery.isEmpty()) palette.mutedTextColor else palette.textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = keyTypeface
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(8), 0)
            background = roundedDrawable(palette.modKeyBg, dp(8).toFloat())
        }
        emojiSearchBar.addView(queryChip, LayoutParams(dp(110), dp(32)).apply { setMargins(0, 0, dp(6), 0) })

        val matches = if (emojiSearchQuery.isBlank()) {
            recentEmojis.ifEmpty { listOf("🔥", "😂", "❤️", "👍", "✨", "🚀") }
        } else {
            EmojiCatalog.search(emojiSearchQuery, limit = 24)
        }
        val strip = EmojiSheetView.createHorizontalSearchStrip(context, palette, matches) { emoji ->
            callbacks.onCommitEmoji(emoji)
            exitEmojiSearch()
        }
        emojiSearchBar.addView(strip, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
    }

    private fun renderTopStrip() {
        topStripContainer.removeAllViews()

        val preview = pendingAiEdit
        if (preview != null) {
            val summaryChip = pillButton(preview.proposedText.take(28), accent = false) {
                callbacks.onActionApplyAiEdit()
            }
            topStripContainer.addView(summaryChip, LayoutParams(0, dp(34), 2.2f).apply { setMargins(dp(2), 0, dp(2), 0) })
            topStripContainer.addView(
                pillButton("Apply", accent = true) { callbacks.onActionApplyAiEdit() },
                LayoutParams(0, dp(34), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
            )
            topStripContainer.addView(
                pillButton("Discard", accent = false) { callbacks.onActionDiscardAiEdit() },
                LayoutParams(0, dp(34), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
            )
            return
        }

        val appliedUndo = lastAppliedAiEdit
        if (appliedUndo != null) {
            topStripContainer.addView(
                pillButton("Undo ${appliedUndo.label}", accent = true) { callbacks.onActionUndoAiEdit() },
                LayoutParams(0, dp(34), 1.5f).apply { setMargins(dp(2), 0, dp(2), 0) }
            )
            topStripContainer.addView(
                pillButton("Done", accent = false) {
                    lastAppliedAiEdit = null
                    hideTransientBanner()
                    renderTopStrip()
                },
                LayoutParams(0, dp(34), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
            )
            return
        }

        if (showTonePicker) {
            topStripContainer.addView(
                pillButton("Back", accent = false) {
                    showTonePicker = false
                    renderTopStrip()
                },
                LayoutParams(dp(48), dp(34)).apply { setMargins(dp(2), 0, dp(2), 0) }
            )
            listOf("concise", "formal", "casual", "polite").forEach { tone ->
                topStripContainer.addView(
                    pillButton(tone.replaceFirstChar { it.uppercase() }, accent = false) {
                        showTonePicker = false
                        callbacks.onActionRewriteTone(tone)
                    },
                    LayoutParams(0, dp(34), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
                )
            }
            return
        }

        if (showAiDrawer) {
            topStripContainer.addView(
                iconButton(R.drawable.ic_close, active = false) {
                    showAiDrawer = false
                    renderTopStrip()
                },
                LayoutParams(dp(36), dp(34)).apply { setMargins(dp(2), 0, dp(2), 0) }
            )
            val actions = listOf(
                Triple(activeLlmLabel, false) { callbacks.onToggleLlmProfile() },
                Triple("Fix", false) { callbacks.onActionFixGrammar() },
                Triple("Reply", false) { callbacks.onActionSuggestReplies() },
                Triple("Tone", false) {
                    showTonePicker = true
                    renderTopStrip()
                },
                Triple("Speak", false) { callbacks.onActionSpeak() },
                Triple("Priv", isIncognito) { callbacks.onToggleIncognito() }
            )
            actions.forEach { (label, active, action) ->
                topStripContainer.addView(
                    pillButton(label, accent = active, onClick = action),
                    LayoutParams(0, dp(34), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
                )
            }
            return
        }

        // Left AI trigger
        topStripContainer.addView(
            iconButton(R.drawable.ic_sparkle, active = false) {
                showAiDrawer = true
                renderTopStrip()
            },
            LayoutParams(dp(38), dp(34)).apply { setMargins(0, 0, dp(2), 0) }
        )

        if (hasTypedInField && currentSuggestions.isNotEmpty()) {
            // Sleek borderless typographic suggestion strip
            currentSuggestions.forEachIndexed { index, candidate ->
                if (index > 0) {
                    val divider = View(context).apply { setBackgroundColor(palette.dividerColor) }
                    topStripContainer.addView(divider, LayoutParams(dp(1), dp(18)))
                }
                val isPrimary = index == 0 && candidate.isCorrection
                val chip = TextView(context).apply {
                    text = candidate.text
                    setTextColor(if (isPrimary) palette.accentBg else palette.textColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    typeface = if (isPrimary) Typeface.DEFAULT_BOLD else keyTypeface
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
        } else {
            // Clean evenly-spaced idle tools (zero debug clutter)
            val tools = listOf(
                Triple(R.drawable.ic_clipboard, controller.currentPage == KeyboardPage.CLIPBOARD) {
                    if (controller.currentPage == KeyboardPage.CLIPBOARD) {
                        callbacks.onSwitchPage(KeyboardPage.QWERTY)
                    } else {
                        callbacks.onOpenHistory(activeHistoryType)
                    }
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
                wrapper.addView(btn, FrameLayout.LayoutParams(dp(38), dp(34), Gravity.CENTER))
                topStripContainer.addView(wrapper, LayoutParams(0, dp(34), 1f))
            }
        }

        // Right-pinned Mic button (Gboard style)
        topStripContainer.addView(
            iconButton(R.drawable.ic_mic, active = controller.currentPage == KeyboardPage.VOICE) {
                callbacks.onActionMic()
            },
            LayoutParams(dp(38), dp(34)).apply { setMargins(dp(2), 0, 0, 0) }
        )
    }

    private fun renderKeyboardBody() {
        keyboardBody.removeAllViews()
        when (controller.currentPage) {
            KeyboardPage.QWERTY -> keyboardBody.addView(
                buildRowsView(KeyboardLayouts.qwertyRows(showNumberRow), isQwerty = true)
            )
            KeyboardPage.SYMBOLS_1 -> keyboardBody.addView(
                buildRowsView(KeyboardLayouts.symbols1Rows, isQwerty = false)
            )
            KeyboardPage.SYMBOLS_2 -> keyboardBody.addView(
                buildRowsView(KeyboardLayouts.symbols2Rows, isQwerty = false)
            )
            KeyboardPage.EMOJI -> {
                exitEmojiSearch()
                keyboardBody.addView(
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
                        onOpenSearch = { enterEmojiSearch() },
                        onBackspace = { callbacks.onBackspace() }
                    )
                )
            }
            KeyboardPage.CLIPBOARD -> keyboardBody.addView(buildClipboardSheet())
            KeyboardPage.VOICE -> keyboardBody.addView(buildVoiceSheet())
        }
    }

    private fun buildRowsView(rows: List<KeyRowSpec>, isQwerty: Boolean): LinearLayout {
        val column = LinearLayout(context).apply { orientation = VERTICAL }
        val keyHeightDp = if (rows.size >= 5) 43 else 49

        rows.forEachIndexed { rowIndex, rowSpec ->
            val rowLayout = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, dp(3), 0, dp(3))
            }
            if (rowSpec.horizontalInsetWeight > 0f) {
                rowLayout.addView(Space(context), LayoutParams(0, 1, rowSpec.horizontalInsetWeight))
            }

            val isNumberRow = rows.size >= 5 && rowIndex == 0
            val heightDp = if (isNumberRow) 38 else keyHeightDp

            rowSpec.keys.forEach { key ->
                val keyView = buildKeyView(key, isQwerty, isNumberRow)
                rowLayout.addView(
                    keyView,
                    LayoutParams(0, dp(heightDp), key.weight).apply {
                        setMargins(dp(3), 0, dp(3), 0)
                    }
                )
            }

            if (rowSpec.horizontalInsetWeight > 0f) {
                rowLayout.addView(Space(context), LayoutParams(0, 1, rowSpec.horizontalInsetWeight))
            }
            column.addView(rowLayout)
        }
        return column
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildKeyView(key: KeySpec, isQwerty: Boolean, isNumberRow: Boolean): View {
        val container = FrameLayout(context)
        val isModifier = key.role != KeyRole.CHAR && key.role != KeyRole.SPACE &&
            key.role != KeyRole.COMMA && key.role != KeyRole.PERIOD
        val isEnter = key.role == KeyRole.ENTER
        val isShiftActive = key.role == KeyRole.SHIFT && controller.shiftState != ShiftState.OFF

        container.background = palette.keyDrawable(
            isModifier = isModifier,
            isAccent = isEnter || (key.role == KeyRole.SHIFT && controller.shiftState == ShiftState.CAPS_LOCK),
            radiusPx = dp(8).toFloat(),
            lipPx = dp(2),
            pillCorners = isEnter
        )

        if (isShiftActive && controller.shiftState == ShiftState.SINGLE) {
            container.background = palette.keyDrawable(
                isModifier = true,
                isAccent = false,
                radiusPx = dp(8).toFloat(),
                lipPx = dp(2)
            )
        }

        val iconRes = when (key.role) {
            KeyRole.SHIFT -> if (controller.shiftState == ShiftState.CAPS_LOCK) R.drawable.ic_shift_locked else R.drawable.ic_shift
            KeyRole.DELETE -> R.drawable.ic_backspace
            KeyRole.MODE_EMOJI -> R.drawable.ic_emoji
            KeyRole.ENTER -> when (enterAction) {
                EnterAction.SEND -> R.drawable.ic_enter_send
                EnterAction.SEARCH -> R.drawable.ic_search
                EnterAction.DONE -> R.drawable.ic_enter_done
                EnterAction.NEXT -> R.drawable.ic_enter_next
                EnterAction.RETURN -> R.drawable.ic_enter_return
            }
            else -> null
        }

        val displayLabel = when {
            isQwerty && key.role == KeyRole.CHAR ->
                if (controller.shiftState.isUpper()) key.label.uppercase() else key.label
            else -> key.label
        }

        if (iconRes != null) {
            val icon = ImageView(context).apply {
                setImageResource(iconRes)
                setColorFilter(palette.textColor)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
            }
            container.addView(icon, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
        } else {
            val labelView = TextView(context).apply {
                text = displayLabel
                setTextColor(if (key.role == KeyRole.SPACE) palette.mutedTextColor else palette.textColor)
                typeface = keyTypeface
                gravity = Gravity.CENTER
                val sp = when {
                    key.role == KeyRole.SPACE -> 12f
                    isNumberRow -> 16f
                    isModifier -> 13f
                    controller.shiftState.isUpper() -> 18f
                    else -> 20f
                }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            }
            container.addView(
                labelView,
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            )
        }

        if (key.hint != null) {
            val hintView = TextView(context).apply {
                text = key.hint
                setTextColor(palette.mutedTextColor)
                alpha = 0.72f
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                setPadding(0, dp(2), dp(4), 0)
            }
            container.addView(
                hintView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.END
                )
            )
        }

        when (key.role) {
            KeyRole.SPACE -> attachSpacebarTouch(container)
            KeyRole.DELETE -> attachDeleteTouch(container)
            else -> attachStandardKeyTouch(container, key, displayLabel)
        }
        return container
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachStandardKeyTouch(view: View, key: KeySpec, displayLabel: String) {
        var longPressTriggered = false
        val longPressRunnable = Runnable {
            dismissKeyPreview()
            if (key.alternates.isNotEmpty()) {
                longPressTriggered = true
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                showAlternatesPopup(view, key.alternates)
            }
        }

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    longPressTriggered = false
                    v.isPressed = true
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    if (key.role == KeyRole.CHAR) {
                        showKeyPreview(v, displayLabel)
                    }
                    if (key.alternates.isNotEmpty()) {
                        handler.postDelayed(longPressRunnable, 320L)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPressRunnable)
                    v.isPressed = false
                    dismissKeyPreview()
                    if (!longPressTriggered) {
                        dismissAlternatesPopup()
                        dispatchKeyAction(key, displayLabel)
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPressRunnable)
                    v.isPressed = false
                    dismissKeyPreview()
                    true
                }
                else -> false
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachSpacebarTouch(view: View) {
        var lastX = 0f
        var dragging = false
        val stepPx = dp(12).toFloat()

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastX = event.x
                    dragging = false
                    controller.resetCursorSwipe()
                    v.isPressed = true
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - lastX
                    if (!dragging && abs(dx) > touchSlop) {
                        dragging = true
                    }
                    if (dragging) {
                        val steps = controller.accumulateCursorSteps(dx, stepPx)
                        if (steps != 0) callbacks.onMoveCursor(steps)
                        lastX = event.x
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    if (!dragging) callbacks.onSpaceTap()
                    controller.resetCursorSwipe()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    controller.resetCursorSwipe()
                    true
                }
                else -> false
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDeleteTouch(view: View) {
        var startX = 0f
        var swipedWord = false
        var repeating = false

        val repeatRunnable = object : Runnable {
            override fun run() {
                if (!swipedWord) {
                    repeating = true
                    callbacks.onBackspace()
                    handler.postDelayed(this, 55L)
                }
            }
        }

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.x
                    swipedWord = false
                    repeating = false
                    v.isPressed = true
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    handler.postDelayed(repeatRunnable, 360L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!swipedWord && (startX - event.x) > dp(34)) {
                        swipedWord = true
                        handler.removeCallbacks(repeatRunnable)
                        v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        callbacks.onBackspaceWord()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(repeatRunnable)
                    v.isPressed = false
                    if (!swipedWord && !repeating) callbacks.onBackspace()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(repeatRunnable)
                    v.isPressed = false
                    true
                }
                else -> false
            }
        }
    }

    private fun dispatchKeyAction(key: KeySpec, displayLabel: String) {
        when (key.role) {
            KeyRole.CHAR, KeyRole.COMMA, KeyRole.PERIOD -> callbacks.onCommitChar(displayLabel)
            KeyRole.SHIFT -> callbacks.onShiftTap()
            KeyRole.MODE_SYMBOLS -> callbacks.onSwitchPage(KeyboardPage.SYMBOLS_1)
            KeyRole.MODE_SYMBOLS_ALT -> callbacks.onSwitchPage(KeyboardPage.SYMBOLS_2)
            KeyRole.MODE_ABC -> callbacks.onSwitchPage(KeyboardPage.QWERTY)
            KeyRole.MODE_EMOJI -> callbacks.onSwitchPage(KeyboardPage.EMOJI)
            KeyRole.ENTER -> callbacks.onEnter()
            KeyRole.SPACE -> callbacks.onSpaceTap()
            KeyRole.DELETE -> callbacks.onBackspace()
        }
    }

    private fun showKeyPreview(anchor: View, glyph: String) {
        dismissKeyPreview()
        val bubble = TextView(context).apply {
            text = glyph
            setTextColor(palette.textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            background = roundedDrawable(palette.popupBg, dp(10).toFloat())
        }
        val width = maxOf(anchor.width, dp(42))
        val height = dp(52)
        val popup = PopupWindow(bubble, width, height, false).apply {
            elevation = dp(6).toFloat()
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
            background = roundedDrawable(palette.popupBg, dp(10).toFloat())
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        alternates.forEach { alt ->
            val tv = TextView(context).apply {
                text = alt
                setTextColor(palette.textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = keyTypeface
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

    private fun buildClipboardSheet(): LinearLayout {
        val root = LinearLayout(context).apply { orientation = VERTICAL }
        val tabs = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(6))
        }
        tabs.addView(
            pillButton("ABC", accent = false) { callbacks.onSwitchPage(KeyboardPage.QWERTY) },
            LayoutParams(dp(50), dp(34)).apply { setMargins(dp(2), 0, dp(3), 0) }
        )
        listOf(
            HistoryEntryType.CLIPBOARD to "Clip",
            HistoryEntryType.VTT to "Voice",
            HistoryEntryType.AI_EDIT to "AI",
            HistoryEntryType.TYPED to "Draft"
        ).forEach { (type, label) ->
            tabs.addView(
                pillButton(label, accent = type == activeHistoryType) { callbacks.onOpenHistory(type) },
                LayoutParams(0, dp(34), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
            )
        }
        tabs.addView(
            pillButton("Clear", accent = false) { callbacks.onClearHistoryType(activeHistoryType) },
            LayoutParams(dp(48), dp(34)).apply { setMargins(dp(3), 0, dp(2), 0) }
        )
        root.addView(tabs)

        val listContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(4))
        }
        if (historyItems.isEmpty()) {
            listContainer.addView(
                TextView(context).apply {
                    text = "No ${activeHistoryType.name.lowercase()} items stored locally."
                    setTextColor(palette.mutedTextColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    gravity = Gravity.CENTER
                    setPadding(dp(12), dp(42), dp(12), dp(42))
                }
            )
        } else {
            historyItems.forEach { item ->
                val row = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = roundedDrawable(palette.keyBg, dp(8).toFloat())
                    setPadding(dp(10), dp(7), dp(6), dp(7))
                }
                row.addView(
                    TextView(context).apply {
                        text = "${item.text}  (${item.compressedBytes}B)"
                        setTextColor(palette.textColor)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        maxLines = 2
                        setOnClickListener {
                            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            callbacks.onCommitChar(item.text)
                        }
                    },
                    LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
                )
                row.addView(
                    pillButton(if (item.isPinned) "Pinned" else "Pin", accent = item.isPinned) {
                        callbacks.onToggleHistoryPin(item.id, item.entryType)
                    },
                    LayoutParams(dp(54), dp(30)).apply { setMargins(dp(4), 0, dp(2), 0) }
                )
                row.addView(
                    pillButton("✕", accent = false) {
                        callbacks.onDeleteHistoryItem(item.id, item.entryType)
                    },
                    LayoutParams(dp(32), dp(30)).apply { setMargins(dp(2), 0, 0, 0) }
                )
                listContainer.addView(
                    row,
                    LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                        setMargins(0, dp(3), 0, dp(3))
                    }
                )
            }
        }
        val scroll = ScrollView(context).apply { addView(listContainer) }
        root.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, dp(192)))
        return root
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
        actions.addView(
            pillButton(if (sttListening) "Stop & Insert" else "Start Mic", accent = true) {
                if (sttListening) callbacks.onActionStopMic() else callbacks.onActionMic()
            },
            LayoutParams(0, dp(42), 1.4f).apply { setMargins(dp(4), 0, dp(4), 0) }
        )
        root.addView(actions)
        return root
    }

    private fun iconButton(resId: Int, active: Boolean, onClick: () -> Unit): ImageView =
        ImageView(context).apply {
            setImageResource(resId)
            setColorFilter(if (active) Color.WHITE else palette.mutedTextColor)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(7), dp(7), dp(7), dp(7))
            background = if (active) {
                roundedDrawable(palette.accentBg, dp(8).toFloat())
            } else {
                roundedDrawable(Color.TRANSPARENT, dp(8).toFloat())
            }
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        }

    private fun pillButton(label: String, accent: Boolean, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            setTextColor(palette.textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            maxLines = 1
            background = roundedDrawable(if (accent) palette.accentBg else palette.modKeyBg, dp(8).toFloat())
            setPadding(dp(6), 0, dp(6), 0)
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

    private fun applyBottomInsetPadding(minBottomPx: Int) {
        setPadding(dp(4), dp(2), dp(4), minBottomPx)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
