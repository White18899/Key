package com.localkey.ime.ui

import android.annotation.SuppressLint
import android.content.Context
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
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.localkey.ime.ai.AiPreviewMode
import com.localkey.ime.ai.AiPreviewState
import com.localkey.ime.ai.AiPreviewStatus
import com.localkey.ime.ai.DiffSegmentType
import com.localkey.ime.ai.TextDiffUtil

/**
 * Compact collapsible AI Preview Tab docked between the top mode strip and the keyboard body.
 * Supports Fix Text, Smart Reply cards, and Tone Rewriting with inline diff highlighting.
 */
@SuppressLint("ViewConstructor")
class AiPreviewTabView(
    context: Context,
    private val callbacks: KeyboardCallbacks
) : LinearLayout(context) {

    private var palette = KeyboardThemePalette.forTheme(com.localkey.storage.ime.KeyboardTheme.MATERIAL_OBSIDIAN)
    private var keyTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private var currentState = AiPreviewState()
    private var showDiffMarkup = true
    private var streamingTextView: TextView? = null

    init {
        orientation = VERTICAL
        setPadding(dp(4), dp(2), dp(4), dp(4))
        visibility = View.GONE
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

        val card = LinearLayout(context).apply {
            orientation = VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(palette.topBarBg)
                setStroke(dp(1), palette.dividerColor)
                cornerRadius = dp(12).toFloat()
            }
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }

        if (state.mode == AiPreviewMode.TONE) {
            card.addView(buildToneRow(state.tone))
        }

        when (state.status) {
            AiPreviewStatus.LOADING -> card.addView(buildLoadingSection(state))
            AiPreviewStatus.READY, AiPreviewStatus.APPLIED -> {
                if (state.mode == AiPreviewMode.REPLY) {
                    card.addView(buildReplyReadySection(state))
                } else {
                    card.addView(buildEditReadySection(state))
                }
            }
            AiPreviewStatus.EMPTY_INPUT, AiPreviewStatus.ERROR -> card.addView(buildMessageSection(state))
            AiPreviewStatus.IDLE -> Unit
        }

        card.addView(buildFooterActions(state))
        addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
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

    private fun buildToneRow(activeTone: String): LinearLayout =
        LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
            TONE_OPTIONS.forEachIndexed { index, tone ->
                val selected = tone.equals(activeTone, ignoreCase = true)
                addView(
                    pill(tone.replaceFirstChar { it.uppercase() }, accent = selected, heightDp = 28) {
                        callbacks.onActionRewriteTone(tone)
                    },
                    LayoutParams(0, dp(28), 1f).apply {
                        setMargins(if (index == 0) 0 else dp(3), 0, if (index == TONE_OPTIONS.lastIndex) 0 else dp(3), 0)
                    }
                )
            }
        }

    private fun buildLoadingSection(state: AiPreviewState): LinearLayout =
        LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(8), dp(2), dp(8))
            addView(
                ProgressBar(context).apply { isIndeterminate = true },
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
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.START
            }
            streamingTextView = previewTv
            addView(previewTv, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        }

    private fun buildEditReadySection(state: AiPreviewState): LinearLayout {
        val wrapper = LinearLayout(context).apply { orientation = VERTICAL }

        val metaRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(4))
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
                pill(if (showDiffMarkup) "Diff" else "Clean", accent = showDiffMarkup, heightDp = 22) {
                    showDiffMarkup = !showDiffMarkup
                    render(currentState, palette, keyTypeface)
                },
                LayoutParams(dp(50), dp(22)).apply { setMargins(dp(6), 0, 0, 0) }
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
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = keyTypeface
            setLineSpacing(dp(2).toFloat(), 1.1f)
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }

        val scroll = ScrollView(context).apply {
            background = roundedDrawable(palette.keyBg, dp(8).toFloat())
            isVerticalScrollBarEnabled = true
            addView(previewTv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        wrapper.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, dp(74)))
        return wrapper
    }

    private fun buildReplyReadySection(state: AiPreviewState): LinearLayout {
        val wrapper = LinearLayout(context).apply { orientation = VERTICAL }
        if (state.replyContext.isNotBlank()) {
            wrapper.addView(
                TextView(context).apply {
                    text = "Replying to: \"${state.replyContext.trim()}\""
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
                background = roundedDrawable(palette.keyBg, dp(8).toFloat())
                setPadding(dp(10), dp(7), dp(8), dp(7))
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
                    text = "Insert"
                    setTextColor(Color.parseColor("#8AB4F8"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    typeface = keyTypeface
                    setPadding(dp(8), 0, dp(2), 0)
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
        wrapper.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, dp(98)))
        return wrapper
    }

    private fun buildMessageSection(state: AiPreviewState): LinearLayout =
        LinearLayout(context).apply {
            orientation = VERTICAL
            background = roundedDrawable(palette.keyBg, dp(8).toFloat())
            setPadding(dp(10), dp(9), dp(10), dp(9))
            addView(
                TextView(context).apply {
                    text = state.statusMessage.ifBlank { "Nothing to preview yet." }
                    setTextColor(palette.mutedTextColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    maxLines = 3
                    ellipsize = TextUtils.TruncateAt.END
                }
            )
        }

    private fun buildFooterActions(state: AiPreviewState): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }

        when (state.status) {
            AiPreviewStatus.LOADING -> {
                row.addView(
                    TextView(context).apply {
                        text = "On-device Qwen3 (${state.llmLabel})"
                        setTextColor(palette.mutedTextColor)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    },
                    LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
                )
                row.addView(
                    pill("Cancel", accent = false, heightDp = 30) { callbacks.onActionDiscardAiEdit() },
                    LayoutParams(dp(74), dp(30))
                )
            }
            AiPreviewStatus.READY -> {
                row.addView(
                    pill("Discard", accent = false, heightDp = 30) { callbacks.onActionDiscardAiEdit() },
                    LayoutParams(0, dp(30), 1f).apply { setMargins(0, 0, dp(4), 0) }
                )
                row.addView(
                    pill("Retry", accent = false, heightDp = 30) { callbacks.onRetryAiPreview() },
                    LayoutParams(0, dp(30), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
                )
                if (state.mode != AiPreviewMode.REPLY) {
                    row.addView(
                        pill("Apply", accent = true, heightDp = 30) { callbacks.onActionApplyAiEdit() },
                        LayoutParams(0, dp(30), 1.3f).apply { setMargins(dp(4), 0, 0, 0) }
                    )
                }
            }
            AiPreviewStatus.APPLIED -> {
                row.addView(
                    TextView(context).apply {
                        text = "Applied locally"
                        setTextColor(palette.mutedTextColor)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    },
                    LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
                )
                row.addView(
                    pill("Undo", accent = true, heightDp = 30) { callbacks.onActionUndoAiEdit() },
                    LayoutParams(dp(76), dp(30)).apply { setMargins(dp(4), 0, dp(4), 0) }
                )
                row.addView(
                    pill("Done", accent = false, heightDp = 30) { callbacks.onActionDiscardAiEdit() },
                    LayoutParams(dp(68), dp(30))
                )
            }
            AiPreviewStatus.EMPTY_INPUT, AiPreviewStatus.ERROR -> {
                row.addView(
                    pill("Close", accent = false, heightDp = 30) { callbacks.onActionDiscardAiEdit() },
                    LayoutParams(0, dp(30), 1f).apply { setMargins(0, 0, dp(4), 0) }
                )
                if (state.status == AiPreviewStatus.ERROR) {
                    row.addView(
                        pill("Models", accent = false, heightDp = 30) { callbacks.onOpenSettings() },
                        LayoutParams(0, dp(30), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
                    )
                }
                row.addView(
                    pill("Retry", accent = true, heightDp = 30) { callbacks.onRetryAiPreview() },
                    LayoutParams(0, dp(30), 1f).apply { setMargins(dp(4), 0, 0, 0) }
                )
            }
            AiPreviewStatus.IDLE -> Unit
        }
        return row
    }

    private fun buildDiffSpannable(original: String, corrected: String): SpannableStringBuilder {
        val builder = SpannableStringBuilder()
        val segments = TextDiffUtil.computeWordDiffSegments(original, corrected)
        val removedColor = Color.parseColor("#F87171")
        val addedColor = Color.parseColor("#8AB4F8")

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

    private fun pill(label: String, accent: Boolean, heightDp: Int, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            setTextColor(palette.textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (heightDp <= 24) 11f else 12f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            maxLines = 1
            background = roundedDrawable(if (accent) palette.accentBg else palette.modKeyBg, dp(7).toFloat())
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
        private val TONE_OPTIONS = listOf("concise", "formal", "casual", "polite")
    }
}
