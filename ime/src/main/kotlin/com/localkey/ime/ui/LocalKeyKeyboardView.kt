package com.localkey.ime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.localkey.ime.ai.PendingAiEdit
import com.localkey.ime.ai.TextDiffUtil
import com.localkey.ime.layout.EmojiCategory
import com.localkey.ime.layout.KeyRole
import com.localkey.ime.layout.KeySpec
import com.localkey.ime.layout.KeyboardInputController
import com.localkey.ime.layout.KeyboardLayouts
import com.localkey.ime.layout.KeyboardPage
import com.localkey.ime.layout.ShiftState
import com.localkey.ime.spell.SuggestionCandidate
import com.localkey.storage.history.DecodedHistoryItem
import com.localkey.storage.history.HistoryEntryType
import kotlin.math.abs

interface KeyboardCallbacks {
    fun onCommitChar(text: String)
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
    fun onOpenHistory(type: HistoryEntryType)
    fun onToggleHistoryPin(id: String, type: HistoryEntryType)
    fun onDeleteHistoryItem(id: String, type: HistoryEntryType)
    fun onClearHistoryType(type: HistoryEntryType)
}

/**
 * Low-latency Android View keyboard rendering QWERTY, Symbols (1 & 2), Emoji sheet,
 * long-press alternates popup, spacebar cursor drag, backspace repeat/word-swipe,
 * and dual Suggestion Strip / AI Toolbar.
 */
@SuppressLint("ViewConstructor")
class LocalKeyKeyboardView(
    context: Context,
    private val controller: KeyboardInputController,
    private val callbacks: KeyboardCallbacks
) : LinearLayout(context) {

    private val handler = Handler(Looper.getMainLooper())
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    private val topStripContainer: LinearLayout
    private val statusLine: TextView
    private val keyboardBody: FrameLayout

    private var showAiToolbar = false
    private var showTonePicker = false
    private var pendingAiEdit: PendingAiEdit? = null
    private var lastAppliedAiEdit: PendingAiEdit? = null
    private var activeEmojiCategoryId = KeyboardLayouts.emojiCategories.first().id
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
    private var activePopup: PopupWindow? = null

    init {
        orientation = VERTICAL
        setBackgroundColor(COLOR_BG)
        setPadding(dp(4), dp(4), dp(4), dp(8))

        statusLine = TextView(context).apply {
            setTextColor(COLOR_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(dp(8), dp(2), dp(8), dp(2))
            maxLines = 1
            text = "LocalKey Offline AI Ready"
        }
        addView(statusLine)

        topStripContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(2), dp(4))
        }
        addView(topStripContainer, LayoutParams(LayoutParams.MATCH_PARENT, dp(40)))

        keyboardBody = FrameLayout(context)
        addView(keyboardBody, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        renderTopStrip()
        renderKeyboardBody()
    }

    fun updateStatus(message: String, llmLabel: String, incognito: Boolean) {
        activeLlmLabel = llmLabel
        isIncognito = incognito
        statusLine.text = message
        if (showAiToolbar) {
            renderTopStrip()
        }
    }

    fun updateSuggestions(suggestions: List<SuggestionCandidate>) {
        currentSuggestions = suggestions
        if (!showAiToolbar) {
            renderTopStrip()
        }
    }

    fun showAiStrip() {
        if (!showAiToolbar) {
            showAiToolbar = true
            renderTopStrip()
        }
    }

    fun showSuggestionStrip() {
        if (showAiToolbar) {
            showAiToolbar = false
            renderTopStrip()
        }
    }

    fun refreshLayout() {
        dismissAlternatesPopup()
        renderTopStrip()
        renderKeyboardBody()
    }

    fun showAiPreview(edit: PendingAiEdit) {
        pendingAiEdit = edit
        lastAppliedAiEdit = null
        showTonePicker = false
        statusLine.text = "${edit.label}: ${TextDiffUtil.summarizeWordDiff(edit.originalText, edit.proposedText)}"
        renderTopStrip()
    }

    fun showUndoAiOption(applied: PendingAiEdit) {
        pendingAiEdit = null
        lastAppliedAiEdit = applied
        statusLine.text = "Applied ${applied.label} — tap Undo to revert"
        renderTopStrip()
    }

    fun clearAiPreview() {
        pendingAiEdit = null
        lastAppliedAiEdit = null
        showTonePicker = false
        renderTopStrip()
    }

    fun updateHistoryItems(type: HistoryEntryType, items: List<DecodedHistoryItem>) {
        activeHistoryType = type
        historyItems = items
        if (controller.currentPage == KeyboardPage.CLIPBOARD) {
            renderKeyboardBody()
        }
    }

    fun updateVoiceState(
        modeLabel: String,
        isListening: Boolean,
        isSpeaking: Boolean,
        partialText: String
    ) {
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
            sttTranscriptText?.text = if (partialText.isNotEmpty()) partialText else "Speak naturally — auto-stops after 2s silence"
        }
    }

    fun updateVoiceAudioLevel(rms: Float) {
        val scaled = (rms * 400f).toInt().coerceIn(4, 100)
        sttLevelBar?.progress = scaled
    }

    private fun renderTopStrip() {
        topStripContainer.removeAllViews()

        val modeSwitch = pillButton(if (showAiToolbar) "Abc" else "AI", accent = showAiToolbar) {
            showAiToolbar = !showAiToolbar
            renderTopStrip()
        }
        topStripContainer.addView(
            modeSwitch,
            LayoutParams(dp(40), dp(34)).apply { setMargins(dp(2), 0, dp(2), 0) }
        )

        val clipBtn = pillButton("Clip", accent = controller.currentPage == KeyboardPage.CLIPBOARD) {
            if (controller.currentPage == KeyboardPage.CLIPBOARD) {
                callbacks.onSwitchPage(KeyboardPage.QWERTY)
            } else {
                callbacks.onOpenHistory(activeHistoryType)
            }
        }
        topStripContainer.addView(
            clipBtn,
            LayoutParams(dp(42), dp(34)).apply { setMargins(dp(2), 0, dp(4), 0) }
        )

        val preview = pendingAiEdit
        if (preview != null) {
            val summaryChip = pillButton(preview.proposedText.take(28), accent = false) {
                callbacks.onActionApplyAiEdit()
            }
            topStripContainer.addView(
                summaryChip,
                LayoutParams(0, dp(34), 2.2f).apply { setMargins(dp(2), 0, dp(2), 0) }
            )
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
                pillButton("Undo ${appliedUndo.label}", accent = true) {
                    callbacks.onActionUndoAiEdit()
                },
                LayoutParams(0, dp(34), 1.5f).apply { setMargins(dp(2), 0, dp(2), 0) }
            )
            topStripContainer.addView(
                pillButton("Done", accent = false) {
                    lastAppliedAiEdit = null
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
                LayoutParams(dp(46), dp(34)).apply { setMargins(dp(2), 0, dp(2), 0) }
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

        if (showAiToolbar) {
            val actions = listOf(
                Triple(activeLlmLabel, false) { callbacks.onToggleLlmProfile() },
                Triple("Fix", false) { callbacks.onActionFixGrammar() },
                Triple("Reply", false) { callbacks.onActionSuggestReplies() },
                Triple("Tone", false) {
                    showTonePicker = true
                    renderTopStrip()
                },
                Triple("Mic", false) { callbacks.onActionMic() },
                Triple("TTS", false) { callbacks.onActionSpeak() },
                Triple("Priv", isIncognito) { callbacks.onToggleIncognito() }
            )
            actions.forEach { (label, active, action) ->
                topStripContainer.addView(
                    pillButton(label, accent = active, onClick = action),
                    LayoutParams(0, dp(34), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
                )
            }
        } else {
            val chips = if (currentSuggestions.isEmpty()) {
                listOf("the", "I", "thanks").map {
                    SuggestionCandidate(it, 0, 1.0, isCorrection = false)
                }
            } else {
                currentSuggestions
            }

            chips.forEachIndexed { index, candidate ->
                val isPrimaryCorrection = index == 0 && candidate.isCorrection
                val chip = pillButton(candidate.text, accent = isPrimaryCorrection) {
                    callbacks.onSuggestionPicked(candidate)
                }
                topStripContainer.addView(
                    chip,
                    LayoutParams(0, dp(34), 1f).apply { setMargins(dp(3), 0, dp(3), 0) }
                )
            }
        }
    }

    private fun renderKeyboardBody() {
        keyboardBody.removeAllViews()
        when (controller.currentPage) {
            KeyboardPage.QWERTY -> keyboardBody.addView(buildRowsView(KeyboardLayouts.qwertyRows, isQwerty = true))
            KeyboardPage.SYMBOLS_1 -> keyboardBody.addView(buildRowsView(KeyboardLayouts.symbols1Rows, isQwerty = false))
            KeyboardPage.SYMBOLS_2 -> keyboardBody.addView(buildRowsView(KeyboardLayouts.symbols2Rows, isQwerty = false))
            KeyboardPage.EMOJI -> keyboardBody.addView(buildEmojiSheet())
            KeyboardPage.CLIPBOARD -> keyboardBody.addView(buildClipboardSheet())
            KeyboardPage.VOICE -> keyboardBody.addView(buildVoiceSheet())
        }
    }

    private fun buildRowsView(rows: List<List<KeySpec>>, isQwerty: Boolean): LinearLayout {
        val column = LinearLayout(context).apply {
            orientation = VERTICAL
        }
        rows.forEach { row ->
            val rowLayout = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, dp(3), 0, dp(3))
            }
            row.forEach { key ->
                val keyView = buildKeyView(key, isQwerty)
                rowLayout.addView(
                    keyView,
                    LayoutParams(0, dp(48), key.weight).apply {
                        setMargins(dp(2), 0, dp(2), 0)
                    }
                )
            }
            column.addView(rowLayout)
        }
        return column
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildKeyView(key: KeySpec, isQwerty: Boolean): View {
        val container = FrameLayout(context)
        val isModifier = key.role != KeyRole.CHAR && key.role != KeyRole.SPACE &&
            key.role != KeyRole.COMMA && key.role != KeyRole.PERIOD

        val bgColor = when {
            key.role == KeyRole.ENTER -> COLOR_ACCENT
            key.role == KeyRole.SHIFT && controller.shiftState == ShiftState.CAPS_LOCK -> COLOR_ACCENT
            key.role == KeyRole.SHIFT && controller.shiftState == ShiftState.SINGLE -> Color.parseColor("#3B4459")
            isModifier -> COLOR_KEY_MOD
            else -> COLOR_KEY
        }
        container.background = roundedDrawable(bgColor, dp(7).toFloat())

        val displayLabel = when {
            isQwerty && key.role == KeyRole.CHAR ->
                if (controller.shiftState.isUpper()) key.label.uppercase() else key.label
            key.role == KeyRole.SHIFT && controller.shiftState == ShiftState.CAPS_LOCK -> "⇪"
            else -> key.label
        }

        val labelView = TextView(context).apply {
            text = displayLabel
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (key.role == KeyRole.SPACE) 13f else 17f)
            typeface = if (isModifier) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            gravity = Gravity.CENTER
        }
        container.addView(
            labelView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )

        if (key.hint != null) {
            val hintView = TextView(context).apply {
                text = key.hint
                setTextColor(COLOR_MUTED)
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
                    if (key.alternates.isNotEmpty()) {
                        handler.postDelayed(longPressRunnable, 340L)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPressRunnable)
                    v.isPressed = false
                    if (!longPressTriggered) {
                        dismissAlternatesPopup()
                        dispatchKeyAction(key, displayLabel)
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPressRunnable)
                    v.isPressed = false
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
                        if (steps != 0) {
                            callbacks.onMoveCursor(steps)
                        }
                        lastX = event.x
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    if (!dragging) {
                        callbacks.onSpaceTap()
                    }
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
                    if (!swipedWord && !repeating) {
                        callbacks.onBackspace()
                    }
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

    private fun showAlternatesPopup(anchor: View, alternates: List<String>) {
        dismissAlternatesPopup()
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            background = roundedDrawable(Color.parseColor("#343B4B"), dp(10).toFloat())
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }

        alternates.forEach { alt ->
            val tv = TextView(context).apply {
                text = alt
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(6), dp(10), dp(6))
                setOnClickListener {
                    callbacks.onCommitChar(alt)
                    dismissAlternatesPopup()
                }
            }
            row.addView(tv)
        }

        val popup = PopupWindow(
            row,
            LayoutParams.WRAP_CONTENT,
            LayoutParams.WRAP_CONTENT,
            false
        ).apply {
            isOutsideTouchable = true
            elevation = dp(8).toFloat()
        }
        row.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
        popup.showAsDropDown(anchor, 0, -(anchor.height + row.measuredHeight + dp(6)))
        activePopup = popup
    }

    private fun dismissAlternatesPopup() {
        activePopup?.dismiss()
        activePopup = null
    }

    private fun buildEmojiSheet(): LinearLayout {
        val root = LinearLayout(context).apply {
            orientation = VERTICAL
        }

        val tabs = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(4))
        }
        tabs.addView(
            pillButton("ABC", accent = false) { callbacks.onSwitchPage(KeyboardPage.QWERTY) },
            LayoutParams(dp(56), dp(34)).apply { setMargins(dp(2), 0, dp(4), 0) }
        )

        KeyboardLayouts.emojiCategories.forEach { category ->
            val selected = category.id == activeEmojiCategoryId
            tabs.addView(
                pillButton(category.label, accent = selected) {
                    activeEmojiCategoryId = category.id
                    renderKeyboardBody()
                },
                LayoutParams(0, dp(34), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
            )
        }

        tabs.addView(
            pillButton("⌫", accent = false) { callbacks.onBackspace() },
            LayoutParams(dp(48), dp(34)).apply { setMargins(dp(4), 0, dp(2), 0) }
        )
        root.addView(tabs)

        val activeCategory: EmojiCategory = KeyboardLayouts.emojiCategories
            .firstOrNull { it.id == activeEmojiCategoryId }
            ?: KeyboardLayouts.emojiCategories.first()

        val grid = GridLayout(context).apply {
            columnCount = 8
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        activeCategory.emojis.forEach { emoji ->
            val cell = TextView(context).apply {
                text = emoji
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(8), dp(4), dp(8))
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    callbacks.onCommitChar(emoji)
                }
            }
            val params = GridLayout.LayoutParams().apply {
                width = 0
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            }
            grid.addView(cell, params)
        }

        val scroll = ScrollView(context).apply {
            addView(grid)
        }
        root.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, dp(170)))
        return root
    }

    private fun buildClipboardSheet(): LinearLayout {
        val root = LinearLayout(context).apply {
            orientation = VERTICAL
        }

        val tabs = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(4))
        }
        tabs.addView(
            pillButton("ABC", accent = false) { callbacks.onSwitchPage(KeyboardPage.QWERTY) },
            LayoutParams(dp(50), dp(34)).apply { setMargins(dp(2), 0, dp(3), 0) }
        )

        val typeTabs = listOf(
            HistoryEntryType.CLIPBOARD to "Clip",
            HistoryEntryType.VTT to "Voice",
            HistoryEntryType.AI_EDIT to "AI",
            HistoryEntryType.TYPED to "Draft"
        )
        typeTabs.forEach { (type, label) ->
            tabs.addView(
                pillButton(label, accent = type == activeHistoryType) {
                    callbacks.onOpenHistory(type)
                },
                LayoutParams(0, dp(34), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
            )
        }

        tabs.addView(
            pillButton("Clear", accent = false) {
                callbacks.onClearHistoryType(activeHistoryType)
            },
            LayoutParams(dp(48), dp(34)).apply { setMargins(dp(3), 0, dp(2), 0) }
        )
        root.addView(tabs)

        val listContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(2), dp(4), dp(2), dp(4))
        }

        if (historyItems.isEmpty()) {
            val emptyLabel = TextView(context).apply {
                text = "No ${activeHistoryType.name.lowercase()} items stored locally."
                setTextColor(COLOR_MUTED)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(36), dp(12), dp(36))
            }
            listContainer.addView(emptyLabel)
        } else {
            historyItems.forEach { item ->
                val row = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = roundedDrawable(COLOR_KEY, dp(8).toFloat())
                    setPadding(dp(8), dp(6), dp(6), dp(6))
                }
                val textView = TextView(context).apply {
                    text = "${item.text}  (${item.compressedBytes}B)"
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    maxLines = 2
                    setOnClickListener {
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        callbacks.onCommitChar(item.text)
                    }
                }
                row.addView(textView, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

                val pinBtn = pillButton(if (item.isPinned) "Pinned" else "Pin", accent = item.isPinned) {
                    callbacks.onToggleHistoryPin(item.id, item.entryType)
                }
                row.addView(pinBtn, LayoutParams(dp(54), dp(30)).apply { setMargins(dp(4), 0, dp(2), 0) })

                val delBtn = pillButton("✕", accent = false) {
                    callbacks.onDeleteHistoryItem(item.id, item.entryType)
                }
                row.addView(delBtn, LayoutParams(dp(34), dp(30)).apply { setMargins(dp(2), 0, 0, 0) })

                listContainer.addView(
                    row,
                    LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                        setMargins(0, dp(3), 0, dp(3))
                    }
                )
            }
        }

        val scroll = ScrollView(context).apply {
            addView(listContainer)
        }
        root.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, dp(170)))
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
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(8))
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
            setTextColor(COLOR_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
            maxLines = 3
            setPadding(dp(8), dp(8), dp(8), dp(14))
            text = if (sttTranscriptPreview.isNotEmpty()) {
                sttTranscriptPreview
            } else {
                "Speak naturally — auto-stops after 2s silence"
            }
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

    private fun pillButton(label: String, accent: Boolean, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            background = roundedDrawable(
                if (accent) COLOR_ACCENT else COLOR_KEY_MOD,
                dp(8).toFloat()
            )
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

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    companion object {
        private val COLOR_BG = Color.parseColor("#13161C")
        private val COLOR_KEY = Color.parseColor("#282D38")
        private val COLOR_KEY_MOD = Color.parseColor("#1E222B")
        private val COLOR_ACCENT = Color.parseColor("#3A6DF0")
        private val COLOR_MUTED = Color.parseColor("#9AA4B5")
    }
}
