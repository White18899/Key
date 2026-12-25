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
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.localkey.ai.TtsVoiceCatalog
import com.localkey.storage.ime.KeyboardTheme

/**
 * Compact transparent TTS progress mini-tab shown while preparing, generating segments,
 * and speaking text aloud, with quick voice/speed pickers and an instant Stop button.
 */
@SuppressLint("ViewConstructor")
class TtsStatusTabView(
    context: Context,
    private val onSelectVoiceClick: (String) -> Unit,
    private val onCycleSpeedClick: () -> Unit,
    private val onStopClick: () -> Unit,
    private val onDismissClick: () -> Unit
) : LinearLayout(context) {

    private var palette = KeyboardThemePalette.forTheme(com.localkey.storage.ime.KeyboardTheme.DYNAMIC_MATERIAL_YOU, context)
    private var keyTypeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private var glassSourceGroup: ViewGroup? = null

    private val cardHost: ForegroundSizedFrameLayout
    private val card: LinearLayout
    private val voiceBadge: TextView
    private val speedBadge: TextView
    private val phaseText: TextView
    private val actionPill: TextView
    private val voicePickerScroll: HorizontalScrollView
    private val voicePickerRow: LinearLayout
    private val progressBar: ProgressBar
    private val segmentText: TextView

    private var activeVoiceId = "af_heart"
    private var isVoicePickerExpanded = false
    private var isErrorOrDone = false

    init {
        orientation = VERTICAL
        setPadding(dp(4), dp(2), dp(4), dp(4))
        visibility = View.GONE

        card = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(10), dp(7), dp(10), dp(7))
        }
        cardHost = ForegroundSizedFrameLayout(context, card).apply {
            clipToPadding = false
            clipChildren = true
        }

        val headerRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        voiceBadge = TextView(context).apply {
            text = "${TtsVoiceCatalog.shortLabel(activeVoiceId)} ▾"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            setPadding(dp(7), dp(2), dp(7), dp(2))
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                isVoicePickerExpanded = !isVoicePickerExpanded
                updateVoicePickerUi()
                val widthHint = (this@TtsStatusTabView.parent as? View)?.width?.takeIf { it > 0 }
                    ?: resources.displayMetrics.widthPixels
                SmoothSheetAnimator.animatePanelVisibility(
                    view = this@TtsStatusTabView,
                    show = true,
                    widthHintPx = widthHint,
                    slidePx = -dp(6).toFloat()
                )
            }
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

        voicePickerRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        voicePickerScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            visibility = View.GONE
            addView(voicePickerRow)
        }
        card.addView(voicePickerScroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            setMargins(0, dp(5), 0, dp(2))
        })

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

        cardHost.addView(
            card,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )
        addView(cardHost, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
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
        val translucentBg = if (useGlass) {
            Color.argb(72, 16, 16, 20)
        } else {
            (palette.topBarBg and 0x00FFFFFF) or (0xC4 shl 24)
        }
        val translucentBorder = (palette.dividerColor and 0x00FFFFFF) or (0xD0 shl 24)
        card.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(translucentBg)
            if (!useGlass) {
                setStroke(dp(1), translucentBorder)
            }
            cornerRadius = dp(10).toFloat()
        }
        LiquidGlassSurface.applyGlassCardHost(
            host = cardHost,
            sourceGroup = glassSourceGroup,
            palette = palette,
            cornerRadiusDp = 14f,
            refractionHeightDp = 12f,
            refractionOffsetDp = 32f,
            blurRadius = 1.5f,
            dispersion = 0.6f,
            tintAlpha = 0.03f
        )
        updateVoiceBadgeStyle()
        speedBadge.setTextColor(palette.accentHighlight)
        speedBadge.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(palette.keyBg)
            cornerRadius = dp(6).toFloat()
        }
        phaseText.setTextColor(palette.textColor)
        segmentText.setTextColor(palette.mutedTextColor)
        updateVoicePickerUi()
        updateActionButtonStyle()
    }

    fun syncVoiceAndSpeed(voiceId: String, speedLabel: String) {
        activeVoiceId = voiceId
        voiceBadge.text = "${TtsVoiceCatalog.shortLabel(voiceId)} ▾"
        speedBadge.text = speedLabel
        if (isVoicePickerExpanded) {
            renderVoiceChips()
        }
    }

    fun showVoicePicker(voiceId: String, speedLabel: String, hint: String) {
        val prevPicker = isVoicePickerExpanded
        isErrorOrDone = true
        isVoicePickerExpanded = true
        activeVoiceId = voiceId
        voiceBadge.text = "${TtsVoiceCatalog.shortLabel(voiceId)} ▾"
        speedBadge.text = speedLabel
        phaseText.text = hint
        progressBar.visibility = View.GONE
        segmentText.visibility = View.GONE
        actionPill.text = "Close"
        updateVoicePickerUi()
        updateActionButtonStyle()
        val widthHint = (parent as? View)?.width?.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        SmoothSheetAnimator.animatePanelVisibility(
            view = this,
            show = true,
            widthHintPx = widthHint,
            slidePx = -dp(6).toFloat(),
            animateContentCrossfade = !prevPicker
        )
    }

    fun showProgress(
        voiceId: String,
        speedLabel: String,
        phase: String,
        currentSegment: Int,
        totalSegments: Int,
        activeSegment: String
    ) {
        val wasVisible = SmoothSheetAnimator.isPanelVisible(this)
        val prevSegmentVisible = segmentText.visibility == View.VISIBLE
        progressBar.visibility = View.VISIBLE
        isErrorOrDone = phase == "finished" || phase == "error"
        activeVoiceId = voiceId
        voiceBadge.text = "${TtsVoiceCatalog.shortLabel(voiceId)} ▾"
        speedBadge.text = speedLabel
        if (isVoicePickerExpanded) {
            renderVoiceChips()
        }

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
        val nowSegmentVisible = segmentText.visibility == View.VISIBLE
        if (!wasVisible || prevSegmentVisible != nowSegmentVisible) {
            val widthHint = (parent as? View)?.width?.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
            SmoothSheetAnimator.animatePanelVisibility(
                view = this,
                show = true,
                widthHintPx = widthHint,
                slidePx = -dp(6).toFloat()
            )
        }
    }

    fun hide() {
        val widthHint = (parent as? View)?.width?.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        SmoothSheetAnimator.animatePanelVisibility(
            view = this,
            show = false,
            widthHintPx = widthHint,
            slidePx = -dp(6).toFloat(),
            onHidden = {
                isVoicePickerExpanded = false
                voicePickerScroll.visibility = View.GONE
            }
        )
    }

    private fun updateVoiceBadgeStyle() {
        voiceBadge.setTextColor(if (isVoicePickerExpanded) palette.accentHighlight else palette.textColor)
        voiceBadge.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(if (isVoicePickerExpanded) palette.accentContainerBg else palette.modKeyBg)
            cornerRadius = dp(6).toFloat()
        }
    }

    private fun updateVoicePickerUi() {
        updateVoiceBadgeStyle()
        if (isVoicePickerExpanded) {
            renderVoiceChips()
            voicePickerScroll.visibility = View.VISIBLE
        } else {
            voicePickerScroll.visibility = View.GONE
        }
    }

    private fun renderVoiceChips() {
        populateVoiceChipRow(
            row = voicePickerRow,
            palette = palette,
            keyTypeface = keyTypeface,
            selectedVoiceId = activeVoiceId,
            dpFn = ::dp
        ) { pickedVoiceId ->
            isVoicePickerExpanded = false
            updateVoicePickerUi()
            val widthHint = (parent as? View)?.width?.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
            SmoothSheetAnimator.animatePanelVisibility(
                view = this,
                show = true,
                widthHintPx = widthHint,
                slidePx = -dp(6).toFloat()
            )
            onSelectVoiceClick(pickedVoiceId)
        }
    }

    private fun updateActionButtonStyle() {
        actionPill.setTextColor(if (isErrorOrDone) palette.textColor else palette.accentOnColor)
        actionPill.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(if (isErrorOrDone) palette.modKeyBg else palette.accentBg)
            cornerRadius = 999f
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    companion object {
        fun populateVoiceChipRow(
            row: LinearLayout,
            palette: KeyboardThemePalette,
            keyTypeface: Typeface,
            selectedVoiceId: String,
            dpFn: (Int) -> Int,
            onSelectVoice: (String) -> Unit
        ) {
            row.removeAllViews()
            TtsVoiceCatalog.voices.forEach { profile ->
                val isSelected = profile.id.equals(selectedVoiceId, ignoreCase = true)
                val chip = TextView(row.context).apply {
                    text = profile.shortLabel
                    setTextColor(if (isSelected) palette.accentHighlight else palette.textColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    typeface = if (isSelected) Typeface.DEFAULT_BOLD else keyTypeface
                    gravity = Gravity.CENTER
                    maxLines = 1
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        setColor(if (isSelected) palette.accentContainerBg else palette.keyBg)
                        if (isSelected) setStroke(dpFn(1), palette.accentHighlight)
                        cornerRadius = 999f
                    }
                    setPadding(dpFn(9), dpFn(4), dpFn(9), dpFn(4))
                    setOnClickListener {
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onSelectVoice(profile.id)
                    }
                }
                row.addView(
                    chip,
                    LayoutParams(LayoutParams.WRAP_CONTENT, dpFn(26)).apply {
                        setMargins(0, 0, dpFn(5), 0)
                    }
                )
            }
        }
    }
}
