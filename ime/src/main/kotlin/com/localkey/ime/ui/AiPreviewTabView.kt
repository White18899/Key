package com.localkey.ime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.localkey.ime.R
import com.localkey.ime.ai.AiPreviewMode
import com.localkey.ime.ai.AiPreviewState
import com.localkey.ime.ai.AiPreviewStatus
import com.localkey.ime.ai.DiffSegmentType
import com.localkey.ime.ai.TextDiffUtil
import com.localkey.storage.ime.KeyboardTheme

/**
 * Redesigned Liquid Glass AI Command Sheet docked above the keyboard:
 * - High-contrast dark crystal surface with crisp monochrome vector icons (no emoji clutter)
 * - Unified scrollable mode bar: `Ask`, `Code`, `Math`, `Fix`, `Reply`, `Tone`
 * - Interactive inline prompt bar capturing keyboard typing directly for Ask/Code/Math
 * - Context-aware quick starter prompts, clipboard/voice fallbacks, monospace code output,
 *   one-tap Copy, Speak (Kokoro), and Insert.
 */
@SuppressLint("ViewConstructor")
class AiPreviewTabView(
    context: Context,
    private val callbacks: KeyboardCallbacks
) : LinearLayout(context) {

    private var palette = KeyboardThemePalette.forTheme(KeyboardTheme.DYNAMIC_MATERIAL_YOU, context)
    private var keyTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private var glassSourceGroup: ViewGroup? = null
    private var currentState = AiPreviewState()
    private var showDiffMarkup = true
    private var compactMode = false

    private val cardSlot = android.widget.FrameLayout(context)
    private val deckHost = ForegroundSizedFrameLayout(context, cardSlot).apply {
        clipChildren = true
        clipToPadding = false
    }
    private var streamingTextView: TextView? = null
    private var promptInputView: TextView? = null
    private var liveMathBadgeView: TextView? = null

    init {
        orientation = VERTICAL
        setPadding(dp(6), dp(2), dp(6), dp(5))
        visibility = View.GONE
        deckHost.addView(
            cardSlot,
            android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )
        addView(deckHost, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun setCompactMode(compact: Boolean) {
        if (compactMode == compact) return
        compactMode = compact
        if (currentState.isVisible) {
            render(currentState, palette, keyTypeface)
        }
    }

    fun setGlassSourceGroup(group: ViewGroup?) {
        glassSourceGroup = group
        if (currentState.isVisible) {
            render(currentState, palette, keyTypeface)
        }
    }

    fun updatePromptPreview(prompt: String, liveMathResult: String?) {
        currentState = currentState.copy(promptText = prompt)
        val pv = promptInputView
        if (pv != null) {
            if (prompt.isEmpty()) {
                pv.text = promptHintForMode(currentState.mode)
                pv.setTextColor(hintTextColor())
            } else {
                pv.text = if (currentState.isPromptFocused) "$prompt|" else prompt
                pv.setTextColor(primaryTextColor())
            }
        }
        val mathBadge = liveMathBadgeView
        if (mathBadge != null) {
            if (!liveMathResult.isNullOrBlank()) {
                mathBadge.visibility = View.VISIBLE
                mathBadge.text = "= $liveMathResult"
            } else {
                mathBadge.visibility = View.GONE
            }
        }
    }

    fun render(
        state: AiPreviewState,
        newPalette: KeyboardThemePalette,
        newTypeface: Typeface
    ) {
        val prevState = currentState
        currentState = state
        palette = newPalette
        keyTypeface = newTypeface

        val widthHint = (parent as? View)?.width?.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels

        if (!state.isVisible) {
            SmoothSheetAnimator.animatePanelVisibility(
                view = this,
                show = false,
                widthHintPx = widthHint,
                slidePx = -dp(8).toFloat(),
                onHidden = {
                    if (!currentState.isVisible) {
                        streamingTextView = null
                        promptInputView = null
                        liveMathBadgeView = null
                        cardSlot.removeAllViews()
                    }
                }
            )
            return
        }

        cardSlot.removeAllViews()
        streamingTextView = null
        promptInputView = null
        liveMathBadgeView = null

        val useGlass = palette.isGlassTheme && glassSourceGroup != null
        val card = LinearLayout(context).apply {
            orientation = VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(
                    if (useGlass) Color.argb(158, 12, 14, 20) else palette.surfaceCardBg
                )
                setStroke(
                    dp(1),
                    if (useGlass) Color.argb(66, 255, 255, 255)
                    else ColorUtils.setAlphaComponent(palette.dividerColor, 185)
                )
                cornerRadius = dp(16).toFloat()
            }
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }

        // Row 1: Unified mode switcher tabs (Ask | Code | Math | Fix | Reply | Tone)
        card.addView(buildModeTabsRow(state.mode))

        // Row 2 (contextual): Prompt input bar for Ask/Code/Math, or Tone/Reply sub-chips
        when {
            state.mode.isAssistantMode() -> {
                card.addView(buildPromptInputBar(state))
                if (state.status == AiPreviewStatus.IDLE || state.status == AiPreviewStatus.EMPTY_INPUT) {
                    card.addView(buildStarterPromptsRow(state))
                }
            }
            state.mode == AiPreviewMode.TONE -> card.addView(buildToneRow(state.tone))
            state.mode == AiPreviewMode.REPLY -> card.addView(buildReplyStanceRow(state.replyStance))
        }

        // Row 3: Output / Loading / Inline Fallback
        when (state.status) {
            AiPreviewStatus.LOADING -> card.addView(buildLoadingSection(state))
            AiPreviewStatus.READY -> {
                if (state.mode == AiPreviewMode.REPLY) {
                    card.addView(buildReplyReadySection(state))
                } else {
                    card.addView(buildEditOrAnswerReadySection(state))
                }
                card.addView(buildReadyFooterActions(state))
            }
            AiPreviewStatus.APPLIED -> card.addView(buildAppliedInlineBar())
            AiPreviewStatus.EMPTY_INPUT, AiPreviewStatus.ERROR -> {
                if (!state.mode.isAssistantMode() || state.status == AiPreviewStatus.ERROR) {
                    card.addView(buildInlineStatusRow(state))
                }
            }
            AiPreviewStatus.IDLE -> Unit
        }

        cardSlot.addView(
            card,
            android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )
        LiquidGlassSurface.applyGlassCardHost(
            host = deckHost,
            sourceGroup = glassSourceGroup,
            palette = palette,
            cornerRadiusDp = 18f,
            refractionHeightDp = 12f,
            refractionOffsetDp = 24f,
            blurRadius = 2.2f,
            dispersion = 0.035f,
            tintAlpha = 0.05f,
            insertGlassAtIndex = 0
        )
        val modeOrStatusChanged = prevState.isVisible &&
            (prevState.mode != state.mode || prevState.status != state.status)
        SmoothSheetAnimator.animatePanelVisibility(
            view = this,
            show = true,
            widthHintPx = widthHint,
            slidePx = -dp(8).toFloat(),
            contentToFade = cardSlot,
            animateContentCrossfade = modeOrStatusChanged
        )
    }

    fun updateStreaming(rawStream: String) {
        if (!currentState.isVisible || currentState.status != AiPreviewStatus.LOADING) return
        currentState = currentState.copy(streamingText = rawStream)
        val sanitized = TextDiffUtil.sanitizeStreamingPreview(rawStream)
        streamingTextView?.text = if (sanitized.isEmpty()) {
            "Thinking locally (${currentState.llmLabel})..."
        } else {
            sanitized
        }
    }

    private fun buildModeTabsRow(activeMode: AiPreviewMode): HorizontalScrollView =
        HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, dp(7))
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val tabs = listOf(
                Triple(AiPreviewMode.ASK, "Ask", R.drawable.ic_sparkle),
                Triple(AiPreviewMode.CODE, "Code", R.drawable.ic_code),
                Triple(AiPreviewMode.MATH, "Math", R.drawable.ic_math),
                Triple(AiPreviewMode.FIX, "Fix", R.drawable.ic_check_clean),
                Triple(AiPreviewMode.REPLY, "Reply", R.drawable.ic_insert_arrow),
                Triple(AiPreviewMode.TONE, "Tone", null)
            )
            tabs.forEachIndexed { index, (mode, label, iconRes) ->
                val selected = mode == activeMode
                row.addView(
                    tonalChip(
                        label = label,
                        iconRes = iconRes,
                        selected = selected,
                        heightDp = 29
                    ) {
                        callbacks.onOpenAiPreview(mode)
                    },
                    LayoutParams(LayoutParams.WRAP_CONTENT, dp(29)).apply {
                        setMargins(
                            if (index == 0) 0 else dp(4),
                            0,
                            if (index == tabs.lastIndex) 0 else dp(4),
                            0
                        )
                    }
                )
            }
            addView(row)
        }

    private fun buildPromptInputBar(state: AiPreviewState): LinearLayout {
        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(innerSurfaceColor())
                setStroke(
                    dp(1),
                    if (state.isPromptFocused) {
                        ColorUtils.setAlphaComponent(palette.accentHighlight, 215)
                    } else {
                        innerBorderColor()
                    }
                )
                cornerRadius = dp(12).toFloat()
            }
            setPadding(dp(10), dp(5), dp(6), dp(5))
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                callbacks.onFocusAiPrompt(true)
            }
        }

        val pv = TextView(context).apply {
            val hasPrompt = state.promptText.isNotEmpty()
            text = when {
                hasPrompt && state.isPromptFocused -> "${state.promptText}|"
                hasPrompt -> state.promptText
                else -> promptHintForMode(state.mode)
            }
            setTextColor(if (hasPrompt) primaryTextColor() else hintTextColor())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = if (state.mode == AiPreviewMode.CODE && hasPrompt) Typeface.MONOSPACE else keyTypeface
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.START
        }
        promptInputView = pv
        bar.addView(pv, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(0, 0, dp(6), 0)
        })

        // Instant math badge when user types an arithmetic expression in Math mode
        val mathBadge = TextView(context).apply {
            setTextColor(palette.successColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = keyTypeface
            visibility = View.GONE
            setPadding(dp(6), dp(2), dp(6), dp(2))
            background = roundedDrawable(
                ColorUtils.setAlphaComponent(palette.successColor, 34),
                dp(8).toFloat()
            )
            setOnClickListener {
                val res = text?.toString()?.removePrefix("= ")?.trim().orEmpty()
                if (res.isNotEmpty()) callbacks.onApplyAiReply(res)
            }
        }
        liveMathBadgeView = mathBadge
        bar.addView(mathBadge, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, 0, dp(4), 0)
        })

        if (state.promptText.isNotEmpty()) {
            bar.addView(
                ghostPill("", iconRes = R.drawable.ic_close, heightDp = 26) {
                    callbacks.onUpdateAiPrompt("")
                    callbacks.onFocusAiPrompt(true)
                },
                LayoutParams(dp(28), dp(26)).apply {
                    setMargins(0, 0, dp(4), 0)
                }
            )
        } else if (state.hasClipboardText) {
            bar.addView(
                ghostPill("Clip", iconRes = R.drawable.ic_clipboard, heightDp = 26) {
                    callbacks.onUseClipboardInAiPrompt()
                },
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(26)).apply {
                    setMargins(0, 0, dp(4), 0)
                }
            )
        }

        bar.addView(
            primaryCapsule("Go", iconRes = R.drawable.ic_sparkle, heightDp = 26) {
                callbacks.onSubmitAiPrompt(null)
            },
            LayoutParams(LayoutParams.WRAP_CONTENT, dp(26))
        )
        return LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(0, 0, 0, dp(6))
            addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
    }

    private data class StarterChip(
        val label: String,
        val iconRes: Int,
        val prompt: String,
        val usesClipboard: Boolean = false
    )

    private fun buildStarterPromptsRow(state: AiPreviewState): HorizontalScrollView {
        val starters: List<StarterChip> = when (state.mode) {
            AiPreviewMode.ASK -> buildList {
                if (state.hasClipboardText) {
                    add(StarterChip("Summarize", R.drawable.ic_sparkle, "Summarize this concisely in 3 bullets:", usesClipboard = true))
                    add(StarterChip("Explain clip", R.drawable.ic_bulb, "Explain this clearly in simple terms:", usesClipboard = true))
                }
                add(StarterChip("Quick email", R.drawable.ic_mail, "Write a short polite email asking for an update on the project"))
                add(StarterChip("Action items", R.drawable.ic_check_clean, "Turn these points into crisp meeting action items"))
                add(StarterChip("Pros & cons", R.drawable.ic_bulb, "List key pros and cons of remote work briefly"))
            }
            AiPreviewMode.CODE -> buildList {
                if (state.hasClipboardText) {
                    add(StarterChip("Debug clip", R.drawable.ic_code, "Find the bug and show the fixed code for:", usesClipboard = true))
                    add(StarterChip("Explain code", R.drawable.ic_search, "Explain what this code does and spot edge cases:", usesClipboard = true))
                }
                add(StarterChip("Git undo", R.drawable.ic_terminal, "Git command to undo last commit keeping changes"))
                add(StarterChip("Email regex", R.drawable.ic_code, "Write a clean Kotlin regex to validate an email"))
                add(StarterChip("Find files", R.drawable.ic_terminal, "Bash command to find files larger than 100MB"))
            }
            AiPreviewMode.MATH -> listOf(
                StarterChip("15% of 240", R.drawable.ic_math, "15% of 240"),
                StarterChip("1280 / 16", R.drawable.ic_math, "1280 / 16"),
                StarterChip("sqrt(144) + 2^5", R.drawable.ic_math, "sqrt(144) + 2^5"),
                StarterChip("Interest", R.drawable.ic_math, "If I invest 5000 at 8% annual interest for 3 years, what is total amount?")
            )
            else -> emptyList()
        }

        return HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, dp(2))
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            starters.forEachIndexed { index, starter ->
                row.addView(
                    ghostPill(starter.label, iconRes = starter.iconRes, heightDp = 26) {
                        if (starter.usesClipboard) {
                            callbacks.onUseClipboardInAiPrompt()
                            callbacks.onSubmitAiPrompt(starter.prompt)
                        } else {
                            callbacks.onUpdateAiPrompt(starter.prompt)
                            callbacks.onSubmitAiPrompt(starter.prompt)
                        }
                    },
                    LayoutParams(LayoutParams.WRAP_CONTENT, dp(26)).apply {
                        setMargins(0, 0, if (index == starters.lastIndex) 0 else dp(5), 0)
                    }
                )
            }
            addView(row)
        }
    }

    private fun buildToneRow(activeTone: String): HorizontalScrollView =
        HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, dp(6))
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            TONE_OPTIONS.forEachIndexed { index, tone ->
                val selected = tone.equals(activeTone, ignoreCase = true)
                val display = if (tone == "hinglish") "Hinglish -> En" else tone.replaceFirstChar { it.uppercase() }
                row.addView(
                    tonalChip(
                        label = display,
                        iconRes = null,
                        selected = selected,
                        heightDp = 27
                    ) {
                        callbacks.onActionRewriteTone(tone)
                    },
                    LayoutParams(LayoutParams.WRAP_CONTENT, dp(27)).apply {
                        setMargins(
                            if (index == 0) 0 else dp(3),
                            0,
                            if (index == TONE_OPTIONS.lastIndex) 0 else dp(3),
                            0
                        )
                    }
                )
            }
            addView(row)
        }

    private fun buildReplyStanceRow(activeStance: String): HorizontalScrollView =
        HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, dp(6))
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            REPLY_STANCES.forEachIndexed { index, (stanceId, label) ->
                val selected = stanceId.equals(activeStance, ignoreCase = true)
                row.addView(
                    tonalChip(
                        label = label,
                        iconRes = null,
                        selected = selected,
                        heightDp = 27
                    ) {
                        callbacks.onSelectReplyStance(stanceId)
                    },
                    LayoutParams(LayoutParams.WRAP_CONTENT, dp(27)).apply {
                        setMargins(
                            if (index == 0) 0 else dp(3),
                            0,
                            if (index == REPLY_STANCES.lastIndex) 0 else dp(3),
                            0
                        )
                    }
                )
            }
            addView(row)
        }

    private fun buildLoadingSection(state: AiPreviewState): LinearLayout =
        LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(innerSurfaceColor())
                setStroke(dp(1), innerBorderColor())
                cornerRadius = dp(12).toFloat()
            }
            setPadding(dp(10), dp(8), dp(8), dp(8))
            addView(
                ProgressBar(context).apply {
                    isIndeterminate = true
                    indeterminateTintList = ColorStateList.valueOf(palette.accentHighlight)
                },
                LayoutParams(dp(18), dp(18)).apply { setMargins(0, 0, dp(10), 0) }
            )
            val sanitized = TextDiffUtil.sanitizeStreamingPreview(state.streamingText)
            val previewTv = TextView(context).apply {
                text = if (sanitized.isEmpty()) {
                    "Generating ${state.mode.tabLabel.lowercase()} locally (${state.llmLabel})..."
                } else {
                    sanitized
                }
                setTextColor(primaryTextColor())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = if (state.mode == AiPreviewMode.CODE) Typeface.MONOSPACE else keyTypeface
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.START
            }
            streamingTextView = previewTv
            addView(previewTv, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, dp(8), 0)
            })
            addView(
                ghostPill("Stop", iconRes = R.drawable.ic_close, heightDp = 26) {
                    callbacks.onActionDiscardAiEdit()
                },
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(26))
            )
        }

    private fun buildInlineStatusRow(state: AiPreviewState): LinearLayout =
        LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(innerSurfaceColor())
                setStroke(dp(1), innerBorderColor())
                cornerRadius = dp(12).toFloat()
            }
            setPadding(dp(10), dp(8), dp(8), dp(8))

            addView(
                TextView(context).apply {
                    text = state.statusMessage.ifBlank { "Type text in the input field first, or use Ask / Clip." }
                    setTextColor(secondaryTextColor())
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                },
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(0, 0, dp(8), 0)
                }
            )

            if (state.status == AiPreviewStatus.EMPTY_INPUT && state.hasClipboardText) {
                addView(
                    ghostPill("Use Clip", iconRes = R.drawable.ic_clipboard, heightDp = 27) {
                        callbacks.onUseClipboardInAiPrompt()
                        callbacks.onRetryAiPreview()
                    },
                    LayoutParams(LayoutParams.WRAP_CONTENT, dp(27)).apply {
                        setMargins(0, 0, dp(5), 0)
                    }
                )
            } else if (state.status == AiPreviewStatus.ERROR) {
                addView(
                    ghostPill("Models", iconRes = R.drawable.ic_settings, heightDp = 27) {
                        callbacks.onOpenSettings()
                    },
                    LayoutParams(LayoutParams.WRAP_CONTENT, dp(27)).apply {
                        setMargins(0, 0, dp(5), 0)
                    }
                )
            }

            addView(
                primaryCapsule("Retry", iconRes = R.drawable.ic_refresh, heightDp = 27) {
                    callbacks.onRetryAiPreview()
                },
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(27))
            )
        }

    private fun buildAppliedInlineBar(): LinearLayout =
        LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(4), dp(2), dp(2))

            addView(
                TextView(context).apply {
                    text = "Inserted locally"
                    setTextColor(palette.successColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    typeface = keyTypeface
                },
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            )
            addView(
                tonalChip("Undo", iconRes = R.drawable.ic_refresh, selected = true, heightDp = 27) {
                    callbacks.onActionUndoAiEdit()
                },
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(27)).apply {
                    setMargins(dp(6), 0, dp(5), 0)
                }
            )
            addView(
                ghostPill("Done", iconRes = R.drawable.ic_check_clean, heightDp = 27) {
                    callbacks.onActionDiscardAiEdit()
                },
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(27))
            )
        }

    private fun buildEditOrAnswerReadySection(state: AiPreviewState): LinearLayout {
        val wrapper = LinearLayout(context).apply { orientation = VERTICAL }

        val metaRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(2), dp(5))
        }
        val headerMeta = when {
            state.mode == AiPreviewMode.MATH ->
                if (state.sourceLabel.isNotBlank()) "Math · ${state.sourceLabel}" else "Math · ${state.llmLabel}"
            state.mode == AiPreviewMode.CODE ->
                "Code · ${state.sourceLabel.ifBlank { state.llmLabel }}"
            state.mode == AiPreviewMode.ASK ->
                "Quick Answer · ${state.sourceLabel.ifBlank { state.llmLabel }}"
            else -> {
                val diffSummary = TextDiffUtil.summarizeWordDiff(state.originalText, state.proposedText)
                if (state.sourceLabel.isNotBlank()) "${state.sourceLabel} · $diffSummary" else diffSummary
            }
        }
        metaRow.addView(
            TextView(context).apply {
                text = headerMeta
                setTextColor(secondaryTextColor())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = keyTypeface
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        )

        if (!state.mode.isAssistantMode() && state.originalText.trim() != state.proposedText.trim()) {
            metaRow.addView(
                tonalChip(
                    label = if (showDiffMarkup) "Diff" else "Clean",
                    iconRes = null,
                    selected = showDiffMarkup,
                    heightDp = 23
                ) {
                    showDiffMarkup = !showDiffMarkup
                    render(currentState, palette, keyTypeface)
                },
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(23)).apply { setMargins(dp(5), 0, 0, 0) }
            )
        } else {
            metaRow.addView(
                ghostPill("", iconRes = R.drawable.ic_volume, heightDp = 24) {
                    callbacks.onSpeakText(state.proposedText)
                },
                LayoutParams(dp(30), dp(24)).apply { setMargins(dp(5), 0, 0, 0) }
            )
        }
        wrapper.addView(metaRow)

        val isCode = state.mode == AiPreviewMode.CODE
        val previewTv = TextView(context).apply {
            text = if (!state.mode.isAssistantMode() && showDiffMarkup) {
                buildDiffSpannable(state.originalText, state.proposedText)
            } else {
                state.proposedText
            }
            setTextColor(if (isCode) Color.rgb(174, 238, 208) else primaryTextColor())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isCode) 12.2f else 13f)
            typeface = if (isCode) Typeface.MONOSPACE else keyTypeface
            setLineSpacing(dp(2).toFloat(), 1.12f)
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }

        val scroll = ScrollView(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(innerSurfaceColor())
                setStroke(dp(1), innerBorderColor())
                cornerRadius = dp(12).toFloat()
            }
            isVerticalScrollBarEnabled = true
            addView(previewTv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        val scrollHeightDp = when {
            compactMode -> 64
            state.mode.isAssistantMode() -> 92
            else -> 76
        }
        wrapper.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, dp(scrollHeightDp)))
        return wrapper
    }

    private fun buildReplyReadySection(state: AiPreviewState): LinearLayout {
        val wrapper = LinearLayout(context).apply { orientation = VERTICAL }
        if (state.replyContext.isNotBlank()) {
            wrapper.addView(
                TextView(context).apply {
                    text = if (state.sourceLabel.isNotBlank()) {
                        "${state.sourceLabel} reply to \"${state.replyContext.trim()}\""
                    } else {
                        "Replying to \"${state.replyContext.trim()}\""
                    }
                    setTextColor(secondaryTextColor())
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(dp(2), 0, dp(2), dp(5))
                }
            )
        }

        val list = LinearLayout(context).apply { orientation = VERTICAL }
        state.replyOptions.forEachIndexed { index, reply ->
            val cardRow = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(innerSurfaceColor())
                    setStroke(dp(1), innerBorderColor())
                    cornerRadius = dp(11).toFloat()
                }
                setPadding(dp(10), dp(7), dp(9), dp(7))
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    callbacks.onApplyAiReply(reply)
                }
            }
            cardRow.addView(
                TextView(context).apply {
                    text = reply
                    setTextColor(primaryTextColor())
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = keyTypeface
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                },
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            )
            cardRow.addView(
                ImageView(context).apply {
                    setImageResource(R.drawable.ic_insert_arrow)
                    setColorFilter(palette.accentHighlight)
                    scaleType = ImageView.ScaleType.CENTER_INSIDE
                },
                LayoutParams(dp(14), dp(14)).apply { setMargins(dp(8), 0, dp(3), 0) }
            )
            cardRow.addView(
                TextView(context).apply {
                    text = "Insert"
                    setTextColor(palette.accentHighlight)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    typeface = keyTypeface
                }
            )
            list.addView(
                cardRow,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    setMargins(0, if (index == 0) 0 else dp(4), 0, 0)
                }
            )
        }

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            addView(list, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        wrapper.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, dp(if (compactMode) 72 else 96)))
        return wrapper
    }

    private fun buildReadyFooterActions(state: AiPreviewState): LinearLayout =
        LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(7), 0, 0)

            addView(
                ghostPill("Discard", iconRes = null, heightDp = 28) { callbacks.onActionDiscardAiEdit() },
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(28))
            )
            addView(View(context), LayoutParams(0, 1, 1f))
            addView(
                tonalChip("Retry", iconRes = R.drawable.ic_refresh, selected = false, heightDp = 28) {
                    callbacks.onRetryAiPreview()
                },
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(28)).apply {
                    setMargins(0, 0, dp(5), 0)
                }
            )
            if (state.mode != AiPreviewMode.REPLY && state.proposedText.isNotBlank()) {
                addView(
                    tonalChip("Copy", iconRes = R.drawable.ic_clipboard, selected = false, heightDp = 28) {
                        callbacks.onCopyAiOutput(state.proposedText)
                    },
                    LayoutParams(LayoutParams.WRAP_CONTENT, dp(28)).apply {
                        setMargins(0, 0, dp(5), 0)
                    }
                )
            }
            if (state.mode != AiPreviewMode.REPLY) {
                val applyLabel = if (state.mode.isAssistantMode()) "Insert" else "Apply"
                val applyIcon = if (state.mode.isAssistantMode()) R.drawable.ic_insert_arrow else R.drawable.ic_check_clean
                addView(
                    primaryCapsule(applyLabel, iconRes = applyIcon, heightDp = 28) {
                        callbacks.onActionApplyAiEdit()
                    },
                    LayoutParams(LayoutParams.WRAP_CONTENT, dp(28))
                )
            }
        }

    private fun buildDiffSpannable(original: String, corrected: String): SpannableStringBuilder {
        val builder = SpannableStringBuilder()
        val segments = TextDiffUtil.computeWordDiffSegments(original, corrected)
        val removedColor = palette.dangerColor
        val addedColor = palette.successColor

        segments.forEachIndexed { index, seg ->
            if (index > 0) builder.append(" ")
            val start = builder.length
            builder.append(seg.text)
            val end = builder.length
            when (seg.type) {
                DiffSegmentType.REMOVED -> {
                    builder.setSpan(StrikethroughSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    builder.setSpan(ForegroundColorSpan(removedColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                DiffSegmentType.ADDED -> {
                    builder.setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    builder.setSpan(ForegroundColorSpan(addedColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                DiffSegmentType.EQUAL -> Unit
            }
        }
        return builder
    }

    private fun promptHintForMode(mode: AiPreviewMode): String = when (mode) {
        AiPreviewMode.CODE -> "Type code/bug/CLI question on keys..."
        AiPreviewMode.MATH -> "Type e.g. 15% of 240 or word problem..."
        else -> "Ask anything on keys, or tap a starter..."
    }

    private fun innerSurfaceColor(): Int =
        if (palette.isGlassTheme) Color.argb(148, 18, 22, 30)
        else ColorUtils.blendARGB(palette.surfaceCardBg, Color.BLACK, 0.24f)

    private fun innerBorderColor(): Int =
        if (palette.isGlassTheme) Color.argb(62, 255, 255, 255)
        else ColorUtils.setAlphaComponent(palette.dividerColor, 175)

    private fun primaryTextColor(): Int =
        if (palette.isGlassTheme) Color.rgb(245, 247, 252) else palette.textColor

    private fun secondaryTextColor(): Int =
        if (palette.isGlassTheme) Color.rgb(198, 206, 220) else palette.mutedTextColor

    private fun hintTextColor(): Int =
        if (palette.isGlassTheme) Color.rgb(154, 165, 184) else palette.mutedTextColor

    private fun buildPillContent(
        label: String,
        iconRes: Int?,
        contentColor: Int,
        textSizeSp: Float,
        horizontalPadDp: Int
    ): LinearLayout =
        LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(horizontalPadDp), 0, dp(horizontalPadDp), 0)
            if (iconRes != null) {
                addView(
                    ImageView(context).apply {
                        setImageResource(iconRes)
                        setColorFilter(contentColor)
                        scaleType = ImageView.ScaleType.CENTER_INSIDE
                    },
                    LayoutParams(dp(13), dp(13)).apply {
                        setMargins(0, 0, if (label.isNotEmpty()) dp(5) else 0, 0)
                    }
                )
            }
            if (label.isNotEmpty()) {
                addView(
                    TextView(context).apply {
                        text = label
                        setTextColor(contentColor)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
                        typeface = keyTypeface
                        includeFontPadding = false
                        gravity = Gravity.CENTER
                        maxLines = 1
                    }
                )
            }
        }

    private fun primaryCapsule(label: String, iconRes: Int?, heightDp: Int, onClick: () -> Unit): View =
        buildPillContent(
            label = label,
            iconRes = iconRes,
            contentColor = palette.accentOnColor,
            textSizeSp = 11.5f,
            horizontalPadDp = 10
        ).apply {
            background = roundedDrawable(palette.accentBg, 999f)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        }

    private fun tonalChip(
        label: String,
        iconRes: Int?,
        selected: Boolean,
        heightDp: Int,
        onClick: () -> Unit
    ): View {
        val glass = palette.isGlassTheme
        val textColor = when {
            selected && glass -> Color.WHITE
            selected -> palette.accentHighlight
            glass -> Color.argb(242, 244, 246, 250)
            else -> palette.textColor
        }
        return buildPillContent(
            label = label,
            iconRes = iconRes,
            contentColor = textColor,
            textSizeSp = if (heightDp <= 24) 11f else 11.5f,
            horizontalPadDp = 10
        ).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f
                setColor(
                    when {
                        selected && glass -> Color.argb(148, 66, 128, 214)
                        selected -> palette.accentContainerBg
                        glass -> Color.argb(110, 22, 25, 33)
                        else -> ColorUtils.setAlphaComponent(palette.modKeyBg, 195)
                    }
                )
                if (selected) {
                    setStroke(dp(1), ColorUtils.setAlphaComponent(palette.accentHighlight, 215))
                } else {
                    setStroke(dp(1), innerBorderColor())
                }
            }
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        }
    }

    private fun ghostPill(label: String, iconRes: Int?, heightDp: Int, onClick: () -> Unit): View {
        val glass = palette.isGlassTheme
        val textColor = if (glass) Color.argb(238, 234, 238, 246) else secondaryTextColor()
        val padDp = if (label.isEmpty()) 6 else 10
        return buildPillContent(
            label = label,
            iconRes = iconRes,
            contentColor = textColor,
            textSizeSp = if (heightDp <= 24) 11f else 11.5f,
            horizontalPadDp = padDp
        ).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f
                setColor(
                    if (glass) Color.argb(110, 22, 25, 33)
                    else ColorUtils.setAlphaComponent(palette.modKeyBg, 210)
                )
                setStroke(dp(1), innerBorderColor())
            }
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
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
        private val TONE_OPTIONS = listOf("concise", "formal", "casual", "polite", "hinglish")
        private val REPLY_STANCES = listOf(
            "auto" to "Balanced",
            "agree" to "Yes",
            "decline" to "Busy",
            "casual" to "Casual",
            "formal" to "Formal",
            "hinglish" to "Hinglish"
        )
    }
}
