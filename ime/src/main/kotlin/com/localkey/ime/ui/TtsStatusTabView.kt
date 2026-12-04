package com.localkey.ime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.localkey.storage.ime.KeyboardTheme

/**
 * Compact transparent TTS progress mini-tab shown while preparing, generating segments,
 * and speaking text aloud, with an instant Stop button.
 */
@SuppressLint("ViewConstructor")
class TtsStatusTabView(
    context: Context,
    private val onCycleSpeedClick: () -> Unit,
    private val onStopClick: () -> Unit,
    private val onDismissClick: () -> Unit
) : LinearLayout(context) {

    private var palette = KeyboardThemePalette.forTheme(KeyboardTheme.MATERIAL_OBSIDIAN)
    private var keyTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    private val card: LinearLayout
    private val voiceBadge: TextView
    private val speedBadge: TextView
    private val phaseText: TextView
    private val actionPill: TextView
    private val progressBar: ProgressBar
    private val segmentText: TextView

    private var isErrorOrDone = false

    init {
        orientation = VERTICAL
        setPadding(dp(4), dp(2), dp(4), dp(4))
        visibility = View.GONE

        card = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(10), dp(7), dp(10), dp(7))
        }

        val headerRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        voiceBadge = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            setPadding(dp(7), dp(2), dp(7), dp(2))
        }
        headerRow.addView(voiceBadge, LayoutParams(LayoutParams.WRAP_CONTENT, dp(22)).apply {
            setMargins(0, 0, dp(5), 0)
        })

        speedBadge = TextView(context).apply {
            text = "1.0x"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            setPadding(dp(7), dp(2), dp(7), dp(2))
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onCycleSpeedClick()
            }
        }
        headerRow.addView(speedBadge, LayoutParams(LayoutParams.WRAP_CONTENT, dp(22)).apply {
            setMargins(0, 0, dp(8), 0)
        })

        phaseText = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = keyTypeface
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        headerRow.addView(phaseText, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        actionPill = TextView(context).apply {
            text = "Stop"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            setPadding(dp(10), 0, dp(10), 0)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                if (isErrorOrDone) onDismissClick() else onStopClick()
            }
        }
        headerRow.addView(actionPill, LayoutParams(LayoutParams.WRAP_CONTENT, dp(26)).apply {
            setMargins(dp(6), 0, 0, 0)
        })
        card.addView(headerRow)

        progressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
        }
        card.addView(progressBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(10)).apply {
            setMargins(0, dp(4), 0, dp(3))
        })

        segmentText = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        card.addView(segmentText)

        addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        applyPalette(palette, keyTypeface)
    }

    fun applyPalette(newPalette: KeyboardThemePalette, newTypeface: Typeface) {
        palette = newPalette
        keyTypeface = newTypeface
        card.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(palette.topBarBg)
            setStroke(dp(1), palette.dividerColor)
            cornerRadius = dp(10).toFloat()
        }
        voiceBadge.setTextColor(palette.textColor)
        voiceBadge.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(palette.modKeyBg)
            cornerRadius = dp(6).toFloat()
        }
        speedBadge.setTextColor(Color.parseColor("#8AB4F8"))
        speedBadge.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(palette.keyBg)
            cornerRadius = dp(6).toFloat()
        }
        phaseText.setTextColor(palette.textColor)
        segmentText.setTextColor(palette.mutedTextColor)
        updateActionButtonStyle()
    }

    fun showProgress(
        voiceId: String,
        speedLabel: String,
        phase: String,
        currentSegment: Int,
        totalSegments: Int,
        activeSegment: String
    ) {
        visibility = View.VISIBLE
        isErrorOrDone = phase == "finished" || phase == "error"
        voiceBadge.text = voiceId
        speedBadge.text = speedLabel

        val total = totalSegments.coerceAtLeast(1)
        when (phase) {
            "preparing" -> {
                phaseText.text = if (total > 1) "Preparing $total segments..." else "Preparing speech..."
                progressBar.isIndeterminate = true
            }
            "generating" -> {
                phaseText.text = if (total > 1) "Generating $currentSegment / $total..." else "Generating..."
                progressBar.isIndeterminate = true
            }
            "speaking" -> {
                phaseText.text = if (total > 1) "Speaking $currentSegment / $total" else "Speaking"
                progressBar.isIndeterminate = false
                progressBar.progress = ((currentSegment * 100) / total).coerceIn(5, 100)
            }
            "finished" -> {
                phaseText.text = "Finished ✓"
                progressBar.isIndeterminate = false
                progressBar.progress = 100
            }
            "error" -> {
                phaseText.text = "TTS error"
                progressBar.isIndeterminate = false
                progressBar.progress = 0
            }
            else -> {
                phaseText.text = phase
            }
        }

        if (activeSegment.isNotBlank()) {
            segmentText.text = activeSegment
            segmentText.visibility = View.VISIBLE
        } else {
            segmentText.visibility = View.GONE
        }

        actionPill.text = if (isErrorOrDone) "Close" else "Stop"
        updateActionButtonStyle()
    }

    fun hide() {
        visibility = View.GONE
    }

    private fun updateActionButtonStyle() {
        actionPill.setTextColor(if (isErrorOrDone) palette.textColor else Color.WHITE)
        actionPill.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(if (isErrorOrDone) palette.modKeyBg else palette.accentBg)
            cornerRadius = dp(7).toFloat()
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
