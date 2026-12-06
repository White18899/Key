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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.localkey.ime.R
import com.localkey.storage.ime.KeyboardTheme

/**
 * Compact studio-grade Live VTT capsule bar featuring a real-time Canvas waveform,
 * clean model switcher chip, and tonal stop/cancel controls.
 */
@SuppressLint("ViewConstructor")
class VttStatusTabView(
    context: Context,
    private val onToggleModeClick: () -> Unit,
    private val onPrimaryActionClick: () -> Unit,
    private val onCancelClick: () -> Unit
) : LinearLayout(context) {

    private var palette = KeyboardThemePalette.forTheme(KeyboardTheme.DYNAMIC_MATERIAL_YOU, context)
    private var keyTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    private val card: LinearLayout
    private val modelPill: LinearLayout
    private val stateDot: View
    private val modeLabelView: TextView
    private val waveformView: VoiceWaveformView
    private val statusLabel: TextView
    private val actionPill: TextView
    private val closeIcon: ImageView
    private val transcriptText: TextView

    private var isListening = false
    private var isSpeaking = false
    private var isTranscribing = false

    init {
        orientation = VERTICAL
        setPadding(dp(6), dp(2), dp(6), dp(6))
        visibility = View.GONE

        card = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(8), dp(7), dp(8), dp(7))
        }

        val mainRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        modelPill = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onToggleModeClick()
            }
        }
        stateDot = View(context)
        modelPill.addView(stateDot, LayoutParams(dp(7), dp(7)).apply {
            setMargins(0, 0, dp(6), 0)
        })
        modeLabelView = TextView(context).apply {
            text = "Parakeet ▾"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = keyTypeface
            maxLines = 1
        }
        modelPill.addView(modeLabelView)
        mainRow.addView(modelPill, LayoutParams(LayoutParams.WRAP_CONTENT, dp(30)).apply {
            setMargins(0, 0, dp(8), 0)
        })

        val centerStack = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        waveformView = VoiceWaveformView(context)
        centerStack.addView(waveformView, LayoutParams(LayoutParams.MATCH_PARENT, dp(22)))

        statusLabel = TextView(context).apply {
            text = "Listening"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        centerStack.addView(statusLabel, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        mainRow.addView(centerStack, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(0, 0, dp(8), 0)
        })

        actionPill = TextView(context).apply {
            text = "Done"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            setPadding(dp(12), 0, dp(12), 0)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onPrimaryActionClick()
            }
        }
        mainRow.addView(actionPill, LayoutParams(LayoutParams.WRAP_CONTENT, dp(30)).apply {
            setMargins(0, 0, dp(4), 0)
        })

        closeIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_close)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(6), dp(6), dp(6), dp(6))
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onCancelClick()
            }
        }
        mainRow.addView(closeIcon, LayoutParams(dp(30), dp(30)))
        card.addView(mainRow)

        transcriptText = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = keyTypeface
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(4), dp(5), dp(4), dp(1))
            visibility = View.GONE
        }
        card.addView(transcriptText)

        addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        applyPalette(palette, keyTypeface)
    }

    fun applyPalette(newPalette: KeyboardThemePalette, newTypeface: Typeface) {
        palette = newPalette
        keyTypeface = newTypeface

        card.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(ColorUtils.setAlphaComponent(palette.surfaceCardBg, 240))
            setStroke(dp(1), ColorUtils.setAlphaComponent(palette.dividerColor, 180))
            cornerRadius = dp(16).toFloat()
        }
        modelPill.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(palette.keyBg)
            setStroke(dp(1), ColorUtils.setAlphaComponent(palette.dividerColor, 140))
            cornerRadius = 999f
        }
        modeLabelView.setTextColor(palette.textColor)
        modeLabelView.typeface = keyTypeface
        statusLabel.setTextColor(palette.mutedTextColor)
        statusLabel.typeface = keyTypeface
        transcriptText.setTextColor(palette.accentHighlight)
        transcriptText.typeface = keyTypeface
        closeIcon.setColorFilter(palette.mutedTextColor)
        closeIcon.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ColorUtils.setAlphaComponent(palette.modKeyBg, 180))
        }
        updateStateVisuals()
    }

    fun showState(modeLabel: String, listening: Boolean, speaking: Boolean, partialText: String) {
        visibility = View.VISIBLE
        isListening = listening
        isSpeaking = speaking
        isTranscribing = partialText.startsWith("Transcribing")
        modeLabelView.text = "${shortModelName(modeLabel)} ▾"

        statusLabel.text = when {
            isTranscribing -> "Transcribing..."
            speaking -> "Hearing voice"
            listening -> "Listening"
            else -> "Ready"
        }

        waveformView.setMode(listening = listening, speaking = speaking, transcribing = isTranscribing)

        if (partialText.isNotBlank()) {
            transcriptText.text = partialText
            transcriptText.visibility = View.VISIBLE
        } else {
            transcriptText.visibility = View.GONE
        }

        actionPill.text = if (listening) "✓ Done" else if (isTranscribing) "..." else "Mic"
        actionPill.isEnabled = !isTranscribing
        actionPill.alpha = if (isTranscribing) 0.55f else 1.0f
        updateStateVisuals()
    }

    fun updateAudioLevel(rms: Float) {
        if (!isTranscribing) {
            waveformView.pushAmplitude(rms)
        }
    }

    fun isVisibleNow(): Boolean = visibility == View.VISIBLE

    fun hide() {
        isListening = false
        isSpeaking = false
        isTranscribing = false
        waveformView.setMode(listening = false, speaking = false, transcribing = false)
        visibility = View.GONE
    }

    private fun updateStateVisuals() {
        val dotColor = when {
            isTranscribing -> palette.accentHighlight
            isSpeaking -> palette.successColor
            isListening -> palette.dangerColor
            else -> palette.mutedTextColor
        }
        stateDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(dotColor)
        }
        val waveColor = if (isSpeaking) palette.successColor else palette.accentHighlight
        waveformView.setColors(
            active = waveColor,
            idle = ColorUtils.setAlphaComponent(palette.mutedTextColor, 110)
        )
        actionPill.setTextColor(if (isListening) palette.accentOnColor else palette.textColor)
        actionPill.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(if (isListening) palette.accentBg else palette.keyBg)
            cornerRadius = 999f
        }
    }

    private fun shortModelName(modeLabel: String): String =
        when {
            modeLabel.contains("Parakeet", ignoreCase = true) -> "Parakeet"
            modeLabel.contains("Whisper", ignoreCase = true) -> "Whisper"
            modeLabel.contains("Zipformer", ignoreCase = true) -> "Zipformer"
            else -> modeLabel
        }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
