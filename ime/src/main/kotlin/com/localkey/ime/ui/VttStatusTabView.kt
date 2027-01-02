package com.localkey.ime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.localkey.ime.R
import com.localkey.storage.ime.KeyboardTheme

/**
 * Fixed-height studio Live VTT capsule bar:
 *  - Zero vertical layout bouncing mid-utterance
 *  - Smooth inline status / live transcript swap cleanly inside the center FrameLayout
 *  - Tonal Done / Retry / Cancel controls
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
    private var glassSourceGroup: ViewGroup? = null

    private val cardHost: ForegroundSizedFrameLayout
    private val card: LinearLayout
    private val modelPill: LinearLayout
    private val stateDot: View
    private val modeLabelView: TextView
    private val waveformView: VoiceWaveformView
    private val centerOverlayLabel: TextView
    private val actionPill: TextView
    private val closeIcon: ImageView

    private var isListening = false
    private var isSpeaking = false
    private var isTranscribing = false

    init {
        orientation = VERTICAL
        setPadding(dp(6), dp(2), dp(6), dp(6))
        visibility = View.GONE

        card = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        cardHost = ForegroundSizedFrameLayout(context, card).apply {
            clipToPadding = false
            clipChildren = true
        }

        modelPill = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(9), dp(4), dp(9), dp(4))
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
        card.addView(modelPill, LayoutParams(LayoutParams.WRAP_CONTENT, dp(32)).apply {
            setMargins(0, 0, dp(8), 0)
        })

        // Fixed-height center container prevents keyboard height jumping when text/status changes
        val centerBox = FrameLayout(context)
        waveformView = VoiceWaveformView(context)
        centerBox.addView(
            waveformView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(26), Gravity.CENTER)
        )
        centerOverlayLabel = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.START
            visibility = View.GONE
        }
        centerBox.addView(
            centerOverlayLabel,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        card.addView(centerBox, LayoutParams(0, dp(32), 1f).apply {
            setMargins(0, 0, dp(8), 0)
        })

        actionPill = TextView(context).apply {
            text = "✓ Done"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            setPadding(dp(12), 0, dp(12), 0)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onPrimaryActionClick()
            }
        }
        card.addView(actionPill, LayoutParams(LayoutParams.WRAP_CONTENT, dp(32)).apply {
            setMargins(0, 0, dp(5), 0)
        })

        closeIcon = ImageView(context).apply {
            setImageResource(R.drawable.ic_close)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(7), dp(7), dp(7), dp(7))
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onCancelClick()
            }
        }
        card.addView(closeIcon, LayoutParams(dp(32), dp(32)))

        cardHost.addView(
            card,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        addView(cardHost, LayoutParams(LayoutParams.MATCH_PARENT, dp(46)))
        applyPalette(palette, keyTypeface)
    }

    fun setGlassSourceGroup(group: ViewGroup?) {
        glassSourceGroup = group
        applyPalette(palette, keyTypeface)
    }

    fun applyPalette(newPalette: KeyboardThemePalette, newTypeface: Typeface) {
        palette = newPalette
        keyTypeface = newTypeface

        val useGlass = palette.isGlassTheme && glassSourceGroup != null
        card.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(
                if (useGlass) {
                    ColorUtils.setAlphaComponent(palette.surfaceCardBg, 88)
                } else {
                    ColorUtils.setAlphaComponent(palette.surfaceCardBg, 244)
                }
            )
            if (!useGlass) {
                setStroke(dp(1), ColorUtils.setAlphaComponent(palette.dividerColor, 185))
            }
            cornerRadius = 999f
        }
        LiquidGlassSurface.applyGlassCardHost(
            host = cardHost,
            sourceGroup = glassSourceGroup,
            palette = palette,
            cornerRadiusDp = 23f,
            refractionHeightDp = 12f,
            refractionOffsetDp = 32f,
            blurRadius = 1.5f,
            dispersion = 0.65f,
            tintAlpha = 0.03f
        )
        modelPill.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(palette.keyBg)
            setStroke(dp(1), ColorUtils.setAlphaComponent(palette.dividerColor, 140))
            cornerRadius = 999f
        }
        modeLabelView.setTextColor(palette.textColor)
        modeLabelView.typeface = keyTypeface
        centerOverlayLabel.typeface = keyTypeface
        closeIcon.setColorFilter(palette.mutedTextColor)
        closeIcon.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ColorUtils.setAlphaComponent(palette.modKeyBg, 195))
        }
        updateStateVisuals()
    }

    fun showState(modeLabel: String, listening: Boolean, speaking: Boolean, partialText: String) {
        val wasVisible = isVisibleNow()
        isListening = listening
        isSpeaking = speaking
        isTranscribing = partialText.startsWith("Transcribing")
        modeLabelView.text = "${shortModelName(modeLabel)} ▾"

        waveformView.setMode(listening = listening, speaking = speaking, transcribing = isTranscribing)

        when {
            !listening && !isTranscribing && partialText.isNotBlank() -> {
                waveformView.visibility = View.GONE
                centerOverlayLabel.text = partialText
                centerOverlayLabel.setTextColor(palette.dangerColor)
                centerOverlayLabel.visibility = View.VISIBLE
            }
            partialText.isNotBlank() && !isTranscribing -> {
                waveformView.visibility = View.GONE
                centerOverlayLabel.text = partialText
                centerOverlayLabel.setTextColor(palette.accentHighlight)
                centerOverlayLabel.visibility = View.VISIBLE
            }
            isTranscribing -> {
                waveformView.alpha = 0.28f
                waveformView.visibility = View.VISIBLE
                centerOverlayLabel.text = "Transcribing..."
                centerOverlayLabel.setTextColor(palette.textColor)
                centerOverlayLabel.visibility = View.VISIBLE
            }
            else -> {
                waveformView.alpha = 1.0f
                waveformView.visibility = View.VISIBLE
                centerOverlayLabel.visibility = View.GONE
            }
        }

        actionPill.text = when {
            isTranscribing -> "..."
            listening -> "✓ Done"
            else -> "↻ Retry"
        }
        actionPill.isEnabled = !isTranscribing
        actionPill.alpha = if (isTranscribing) 0.55f else 1.0f
        updateStateVisuals()
        if (!wasVisible) {
            val widthHint = (parent as? View)?.width?.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
            SmoothSheetAnimator.animatePanelVisibility(
                view = this,
                show = true,
                widthHintPx = widthHint,
                slidePx = -dp(6).toFloat()
            )
        }
    }

    fun updateAudioLevel(rms: Float) {
        if (!isTranscribing) {
            waveformView.pushAmplitude(rms)
        }
    }

    fun isVisibleNow(): Boolean = SmoothSheetAnimator.isPanelVisible(this)

    fun hide() {
        isListening = false
        isSpeaking = false
        isTranscribing = false
        waveformView.setMode(listening = false, speaking = false, transcribing = false)
        val widthHint = (parent as? View)?.width?.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        SmoothSheetAnimator.animatePanelVisibility(
            view = this,
            show = false,
            widthHintPx = widthHint,
            slidePx = -dp(6).toFloat(),
            onHidden = {
                if (!isVisibleNow()) {
                    waveformView.visibility = View.VISIBLE
                    centerOverlayLabel.visibility = View.GONE
                }
            }
        )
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
            idle = ColorUtils.setAlphaComponent(palette.mutedTextColor, 100)
        )
        actionPill.setTextColor(if (isListening) palette.accentOnColor else palette.accentHighlight)
        actionPill.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(if (isListening) palette.accentBg else palette.accentContainerBg)
            cornerRadius = 999f
        }
    }

    private fun shortModelName(modeLabel: String): String =
        when {
            modeLabel.contains("Hindi", ignoreCase = true) -> "TinyASR HI"
            modeLabel.contains("TinyASR", ignoreCase = true) -> "TinyASR"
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
