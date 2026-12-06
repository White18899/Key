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
 * Compact, semi-transparent Live VTT floating mini-tab shown above the keyboard while
 * dictating so the QWERTY keys and underlying context remain visible.
 */
@SuppressLint("ViewConstructor")
class VttStatusTabView(
    context: Context,
    private val onToggleModeClick: () -> Unit,
    private val onPrimaryActionClick: () -> Unit,
    private val onCancelClick: () -> Unit
) : LinearLayout(context) {

    private var palette = KeyboardThemePalette.forTheme(KeyboardTheme.MATERIAL_OBSIDIAN)
    private var keyTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    private val card: LinearLayout
    private val stateDot: View
    private val modeBadge: TextView
    private val statusText: TextView
    private val actionPill: TextView
    private val closePill: TextView
    private val levelBar: ProgressBar
    private val transcriptText: TextView

    private var isListening = false
    private var isSpeaking = false
    private var isTranscribing = false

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

        stateDot = View(context)
        headerRow.addView(stateDot, LayoutParams(dp(8), dp(8)).apply {
            setMargins(0, 0, dp(6), 0)
        })

        modeBadge = TextView(context).apply {
            text = "Parakeet TDT ▾"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(2), dp(8), dp(2))
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onToggleModeClick()
            }
        }
        headerRow.addView(modeBadge, LayoutParams(LayoutParams.WRAP_CONTENT, dp(23)).apply {
            setMargins(0, 0, dp(7), 0)
        })

        statusText = TextView(context).apply {
            text = "Listening..."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = keyTypeface
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        headerRow.addView(statusText, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        actionPill = TextView(context).apply {
            text = "Stop"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            setPadding(dp(10), 0, dp(10), 0)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onPrimaryActionClick()
            }
        }
        headerRow.addView(actionPill, LayoutParams(LayoutParams.WRAP_CONTENT, dp(25)).apply {
            setMargins(dp(6), 0, 0, 0)
        })

        closePill = TextView(context).apply {
            text = "✕"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            setPadding(dp(7), 0, dp(7), 0)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onCancelClick()
            }
        }
        headerRow.addView(closePill, LayoutParams(dp(26), dp(25)).apply {
            setMargins(dp(4), 0, 0, 0)
        })
        card.addView(headerRow)

        levelBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 6
        }
        card.addView(levelBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(7)).apply {
            setMargins(0, dp(4), 0, dp(3))
        })

        transcriptText = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
        }
        card.addView(transcriptText)

        addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        applyPalette(palette, keyTypeface)
    }

    fun applyPalette(newPalette: KeyboardThemePalette, newTypeface: Typeface) {
        palette = newPalette
        keyTypeface = newTypeface
        val translucentBg = (palette.topBarBg and 0x00FFFFFF) or (0xBF shl 24)
        val translucentBorder = (palette.dividerColor and 0x00FFFFFF) or (0xD0 shl 24)
        card.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(translucentBg)
            setStroke(dp(1), translucentBorder)
            cornerRadius = dp(12).toFloat()
        }
        modeBadge.setTextColor(palette.textColor)
        modeBadge.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor((palette.modKeyBg and 0x00FFFFFF) or (0xCC shl 24))
            cornerRadius = dp(6).toFloat()
        }
        statusText.setTextColor(palette.textColor)
        transcriptText.setTextColor(Color.parseColor("#8AB4F8"))
        closePill.setTextColor(palette.mutedTextColor)
        closePill.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor((palette.modKeyBg and 0x00FFFFFF) or (0xC0 shl 24))
            cornerRadius = dp(7).toFloat()
        }
        updateStateVisuals()
    }

    fun showState(modeLabel: String, listening: Boolean, speaking: Boolean, partialText: String) {
        visibility = View.VISIBLE
        isListening = listening
        isSpeaking = speaking
        isTranscribing = partialText.startsWith("Transcribing")
        modeBadge.text = "$modeLabel ▾"

        statusText.text = when {
            isTranscribing -> "Transcribing..."
            speaking -> "Hearing voice..."
            listening -> "Listening..."
            else -> "Tap Mic to speak"
        }

        if (isTranscribing) {
            levelBar.isIndeterminate = true
        } else {
            levelBar.isIndeterminate = false
        }

        if (partialText.isNotBlank() && !isTranscribing) {
            transcriptText.text = partialText
            transcriptText.visibility = View.VISIBLE
        } else if (isTranscribing) {
            transcriptText.text = partialText
            transcriptText.visibility = View.VISIBLE
        } else {
            transcriptText.visibility = View.GONE
        }

        actionPill.text = if (listening) "Done" else if (isTranscribing) "..." else "Mic"
        actionPill.isEnabled = !isTranscribing
        actionPill.alpha = if (isTranscribing) 0.5f else 1.0f
        updateStateVisuals()
    }

    fun updateAudioLevel(rms: Float) {
        if (!isTranscribing) {
            levelBar.isIndeterminate = false
            levelBar.progress = (rms * 1500f).toInt().coerceIn(5, 100)
        }
    }

    fun isVisibleNow(): Boolean = visibility == View.VISIBLE

    fun hide() {
        isListening = false
        isSpeaking = false
        isTranscribing = false
        levelBar.isIndeterminate = false
        levelBar.progress = 5
        visibility = View.GONE
    }

    private fun updateStateVisuals() {
        val dotColor = when {
            isTranscribing -> Color.parseColor("#60A5FA")
            isSpeaking -> Color.parseColor("#34D399")
            isListening -> Color.parseColor("#F87171")
            else -> palette.mutedTextColor
        }
        stateDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(dotColor)
        }
        actionPill.setTextColor(if (isListening) Color.WHITE else palette.textColor)
        actionPill.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(if (isListening) palette.accentBg else palette.modKeyBg)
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
