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
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.localkey.ime.ai.AiPreviewMode
import com.localkey.ime.ai.AiPreviewState
import com.localkey.ime.ai.AiPreviewStatus
import com.localkey.ime.ai.DiffSegmentType
import com.localkey.ime.ai.TextDiffUtil
import com.localkey.storage.ime.KeyboardTheme

/**
 * Compact studio-style AI Command Deck docked cleanly between the mode bar and keys.
 * Avoids heavy nested boxes by using inline prompt states, tonal chips, and capsule CTAs.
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
    private var streamingTextView: TextView? = null

    init {
        orientation = VERTICAL
        setPadding(dp(6), dp(2), dp(6), dp(6))
        visibility = View.GONE
    }

    fun setGlassSourceGroup(group: ViewGroup?) {
        glassSourceGroup = group
        if (currentState.isVisible) {
            render(currentState, palette, keyTypeface)
        }
    }

    fun render(
        state: AiPreviewState,
        newPalette: KeyboardThemePalette,
        newTypeface: Typeface
    ) {
        currentState = state
        palette = newPalette
        keyTypeface = newTypeface

        if (!state.isVisible) {
            visibility = View.GONE
            streamingTextView = null
            removeAllViews()
            return
        }

        visibility = View.VISIBLE
        removeAllViews()
        streamingTextView = null

        val useGlass = palette.isGlassTheme && glassSourceGroup != null
        val card = LinearLayout(context).apply {
            orientation = VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(
                    if (useGlass) Color.argb(66, 16, 16, 20) else palette.surfaceCardBg
                )
                if (!useGlass) {
                    setStroke(dp(1), ColorUtils.setAlphaComponent(palette.dividerColor, 175))
                }
                cornerRadius = dp(14).toFloat()
            }
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }

        if (state.mode == AiPreviewMode.TONE) {
            card.addView(buildToneRow(state.tone))
        } else if (state.mode == AiPreviewMode.REPLY) {
            card.addView(buildReplyStanceRow(state.replyStance))
        }

        when (state.status) {
            AiPreviewStatus.LOADING -> card.addView(buildLoadingSection(state))
            AiPreviewStatus.READY -> {
                if (state.mode == AiPreviewMode.REPLY) {
                    card.addView(buildReplyReadySection(state))
                } else {
                    card.addView(buildEditReadySection(state))
                }
                card.addView(buildReadyFooterActions(state))
            }
            AiPreviewStatus.APPLIED -> card.addView(buildAppliedInlineBar())
            AiPreviewStatus.EMPTY_INPUT, AiPreviewStatus.ERROR -> card.addView(buildInlineStatusRow(state))
            AiPreviewStatus.IDLE -> Unit
        }

        val deckView = LiquidGlassSurface.wrapHeroSurface(
            context = context,
            foreground = card,
            sourceGroup = glassSourceGroup,
            palette = palette,
            cornerRadiusDp = 18f,
            refractionHeightDp = 14f,
            refractionOffsetDp = 40f,
            blurRadius = 1.5f,
            dispersion = 0.65f,
            tintAlpha = 0.03f,
            touchGlow = false
        )
        addView(deckView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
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

    private fun buildToneRow(activeTone: String): HorizontalScrollView =
        HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, dp(7))
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            TONE_OPTIONS.forEachIndexed { index, tone ->
                val selected = tone.equals(activeTone, ignoreCase = true)
                val display = if (tone == "hinglish") "Hinglish→En" else tone.replaceFirstChar { it.uppercase() }
                row.addView(
                    tonalChip(
                        label = display,
                        selected = selected,
                        heightDp = 28
                    ) {
                        callbacks.onActionRewriteTone(tone)
                    },
                    LayoutParams(LayoutParams.WRAP_CONTENT, dp(28)).apply {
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
            setPadding(0, 0, 0, dp(7))
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            REPLY_STANCES.forEachIndexed { index, (stanceId, label) ->
                val selected = stanceId.equals(activeStance, ignoreCase = true)
                row.addView(
                    tonalChip(
                        label = label,
                        selected = selected,
                        heightDp = 28
                    ) {
                        callbacks.onSelectReplyStance(stanceId)
                    },
                    LayoutParams(LayoutParams.WRAP_CONTENT, dp(28)).apply {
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
            setPadding(dp(2), dp(4), dp(2), dp(4))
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
                setTextColor(palette.textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = keyTypeface
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.START
            }
            streamingTextView = previewTv
            addView(previewTv, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, dp(8), 0)
            })
            addView(
                ghostPill("Stop", heightDp = 28) { callbacks.onActionDiscardAiEdit() },
                LayoutParams(dp(58), dp(28))
            )
        }

    private fun buildInlineStatusRow(state: AiPreviewState): LinearLayout =
        LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedDrawable(
                ColorUtils.setAlphaComponent(palette.keyBg, 185),
                dp(10).toFloat()
            )
            setPadding(dp(10), dp(7), dp(7), dp(7))

            addView(
                TextView(context).apply {
                    text = state.statusMessage.ifBlank { "Type text above, then tap Retry." }
                    setTextColor(palette.mutedTextColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                },
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(0, 0, dp(8), 0)
                }
            )

            if (state.status == AiPreviewStatus.ERROR) {
                addView(
                    ghostPill("Models", heightDp = 28) { callbacks.onOpenSettings() },
                    LayoutParams(LayoutParams.WRAP_CONTENT, dp(28)).apply {
                        setMargins(0, 0, dp(5), 0)
                    }
                )
            }

            addView(
                primaryCapsule("↻ Retry", heightDp = 28) { callbacks.onRetryAiPreview() },
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(28))
            )
        }

    private fun buildAppliedInlineBar(): LinearLayout =
        LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(2))

            addView(
                TextView(context).apply {
                    text = "✓ Applied locally"
                    setTextColor(palette.successColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    typeface = keyTypeface
                },
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            )
            addView(
                tonalChip("↺ Undo", selected = true, heightDp = 28) { callbacks.onActionUndoAiEdit() },
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(28)).apply {
                    setMargins(dp(6), 0, dp(5), 0)
                }
            )
            addView(
                ghostPill("Done", heightDp = 28) { callbacks.onActionDiscardAiEdit() },
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(28))
            )
        }

    private fun buildEditReadySection(state: AiPreviewState): LinearLayout {
        val wrapper = LinearLayout(context).apply { orientation = VERTICAL }

        val metaRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(2), dp(5))
        }
        val diffSummary = TextDiffUtil.summarizeWordDiff(state.originalText, state.proposedText)
        val headerMeta = if (state.sourceLabel.isNotBlank()) {
            "${state.sourceLabel} • $diffSummary"
        } else {
            diffSummary
        }
        metaRow.addView(
            TextView(context).apply {
                text = headerMeta
                setTextColor(palette.mutedTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        )
        if (state.originalText.trim() != state.proposedText.trim()) {
            metaRow.addView(
                tonalChip(
                    label = if (showDiffMarkup) "Diff" else "Clean",
                    selected = showDiffMarkup,
                    heightDp = 22
                ) {
                    showDiffMarkup = !showDiffMarkup
                    render(currentState, palette, keyTypeface)
                },
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(22)).apply { setMargins(dp(6), 0, 0, 0) }
            )
        }
        wrapper.addView(metaRow)

        val previewTv = TextView(context).apply {
            text = if (showDiffMarkup) {
                buildDiffSpannable(state.originalText, state.proposedText)
            } else {
                state.proposedText
            }
            setTextColor(palette.textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = keyTypeface
            setLineSpacing(dp(2).toFloat(), 1.1f)
            setPadding(dp(10), dp(7), dp(10), dp(7))
        }

        val scroll = ScrollView(context).apply {
            background = roundedDrawable(palette.keyBg, dp(10).toFloat())
            isVerticalScrollBarEnabled = true
            addView(previewTv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        wrapper.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, dp(68)))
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
                    setTextColor(palette.mutedTextColor)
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
                    setColor(palette.keyBg)
                    setStroke(dp(1), ColorUtils.setAlphaComponent(palette.dividerColor, 140))
                    cornerRadius = dp(10).toFloat()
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
                    setTextColor(palette.textColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = keyTypeface
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                },
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            )
            cardRow.addView(
                TextView(context).apply {
                    text = "↗ Insert"
                    setTextColor(palette.accentHighlight)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    typeface = keyTypeface
                    setPadding(dp(8), 0, 0, 0)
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
        wrapper.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, dp(94)))
        return wrapper
    }

    private fun buildReadyFooterActions(state: AiPreviewState): LinearLayout =
        LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(7), 0, 0)

            addView(
                ghostPill("Discard", heightDp = 29) { callbacks.onActionDiscardAiEdit() },
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(29))
            )
            addView(View(context), LayoutParams(0, 1, 1f))
            addView(
                tonalChip("↻ Retry", selected = false, heightDp = 29) { callbacks.onRetryAiPreview() },
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(29)).apply {
                    setMargins(0, 0, dp(6), 0)
                }
            )
            if (state.mode != AiPreviewMode.REPLY) {
                addView(
                    primaryCapsule("✓ Apply", heightDp = 29) { callbacks.onActionApplyAiEdit() },
                    LayoutParams(LayoutParams.WRAP_CONTENT, dp(29))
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

    private fun primaryCapsule(label: String, heightDp: Int, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            setTextColor(palette.accentOnColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            maxLines = 1
            background = roundedDrawable(palette.accentBg, 999f)
            setPadding(dp(14), 0, dp(14), 0)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        }

    private fun tonalChip(label: String, selected: Boolean, heightDp: Int, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            val glass = palette.isGlassTheme
            setTextColor(
                when {
                    selected && glass -> Color.WHITE
                    selected -> palette.accentHighlight
                    glass -> Color.argb(242, 244, 245, 248)
                    else -> palette.mutedTextColor
                }
            )
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (heightDp <= 24) 11f else 11.5f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            maxLines = 1
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f
                setColor(
                    when {
                        selected && glass -> Color.argb(122, 66, 128, 214)
                        selected -> palette.accentContainerBg
                        glass -> Color.argb(92, 18, 18, 22)
                        else -> ColorUtils.setAlphaComponent(palette.keyBg, 165)
                    }
                )
                if (selected) {
                    setStroke(dp(1), ColorUtils.setAlphaComponent(palette.accentHighlight, 195))
                } else if (glass) {
                    setStroke(dp(1), Color.argb(72, 255, 255, 255))
                }
            }
            setPadding(dp(11), 0, dp(11), 0)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        }

    private fun ghostPill(label: String, heightDp: Int, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            val glass = palette.isGlassTheme
            setTextColor(if (glass) Color.argb(242, 244, 245, 248) else palette.mutedTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (heightDp <= 24) 11f else 12f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            maxLines = 1
            background = if (glass) {
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 999f
                    setColor(Color.argb(92, 18, 18, 22))
                    setStroke(dp(1), Color.argb(72, 255, 255, 255))
                }
            } else {
                roundedDrawable(
                    ColorUtils.setAlphaComponent(palette.modKeyBg, 190),
                    999f
                )
            }
            setPadding(dp(11), 0, dp(11), 0)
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
        private val TONE_OPTIONS = listOf("concise", "formal", "casual", "polite", "hinglish")
        private val REPLY_STANCES = listOf(
            "auto" to "Balanced",
            "agree" to "Yes ✓",
            "decline" to "Busy ✕",
            "casual" to "Casual",
            "formal" to "Formal",
            "hinglish" to "Hinglish"
        )
    }
}
