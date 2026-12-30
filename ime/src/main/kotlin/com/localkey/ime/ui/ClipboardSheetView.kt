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
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.localkey.ai.TtsVoiceCatalog
import com.localkey.ime.R
import com.localkey.ime.clipboard.ClipboardAnalyzer
import com.localkey.ime.clipboard.RecentScreenshot
import com.localkey.ime.clipboard.RecentScreenshotRepository
import com.localkey.ime.clipboard.ScreenshotAccessState
import com.localkey.storage.history.DecodedHistoryItem
import com.localkey.storage.history.HistoryEntryType

/**
 * Enhanced local clipboard sheet:
 *  - Keyboard-powered live search trigger + active filter banner
 *  - Relative timestamps ("Just now", "4m ago") replacing byte counts
 *  - Smart offline OTP and Clean-URL quick-paste chips
 *  - One-tap Sparkle button feeding any clip directly into the AI Preview Tab
 */
@SuppressLint("ViewConstructor")
class ClipboardSheetView(
    context: Context,
    private val palette: KeyboardThemePalette,
    private val keyTypeface: Typeface,
    private val activeHistoryType: HistoryEntryType,
    private val historyItems: List<DecodedHistoryItem>,
    private val searchQuery: String,
    private val selectedVoiceId: String,
    private val speechSpeedLabel: String,
    private val voicePickerExpanded: Boolean,
    private val onToggleVoicePicker: () -> Unit,
    private val onSelectVoice: (String) -> Unit,
    private val onCycleSpeed: () -> Unit,
    private val onSwitchToAbc: () -> Unit,
    private val onSelectHistoryType: (HistoryEntryType) -> Unit,
    private val onOpenSearch: () -> Unit,
    private val onClearSearchFilter: () -> Unit,
    private val onClearHistoryType: (HistoryEntryType) -> Unit,
    private val onPasteText: (String) -> Unit,
    private val onSpeakClip: (String) -> Unit,
    private val onAnalyzeClipWithAi: (String) -> Unit,
    private val onReplyClip: (String) -> Unit = {},
    private val onTogglePin: (String, HistoryEntryType) -> Unit,
    private val onDeleteItem: (String, HistoryEntryType) -> Unit,
    private val screenshotAccessState: ScreenshotAccessState = ScreenshotAccessState.GRANTED,
    private val recentScreenshots: List<RecentScreenshot> = emptyList(),
    private val onRequestScreenshotPermission: () -> Unit = {},
    private val onPasteScreenshot: (RecentScreenshot) -> Unit = {},
    private val onBindScreenshotThumbnail: (RecentScreenshot, ImageView) -> Unit = { _, _ -> },
    private val glassBackdrop: LiquidGlassBackdropCanvas? = null
) : LinearLayout(context) {

    init {
        orientation = VERTICAL
        render()
    }

    private fun render() {
        val filtered = ClipboardAnalyzer.filterHistoryItems(historyItems, searchQuery)
        val nowMs = System.currentTimeMillis()

        val tabs = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(6))
        }
        tabs.addView(
            pillButton("ABC", accent = false, onClick = onSwitchToAbc),
            LayoutParams(dp(48), dp(34)).apply { setMargins(dp(2), 0, dp(2), 0) }
        )
        listOf(
            HistoryEntryType.CLIPBOARD to "Clip",
            HistoryEntryType.VTT to "Voice",
            HistoryEntryType.AI_EDIT to "AI",
            HistoryEntryType.TYPED to "Draft"
        ).forEach { (type, label) ->
            tabs.addView(
                pillButton(label, accent = type == activeHistoryType) { onSelectHistoryType(type) },
                LayoutParams(0, dp(34), 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
            )
        }
        tabs.addView(
            ImageView(context).apply {
                setImageResource(R.drawable.ic_search)
                setColorFilter(if (searchQuery.isNotBlank()) palette.accentHighlight else palette.mutedTextColor)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(7), dp(7), dp(7), dp(7))
                background = if (palette.isGlassTheme) {
                    palette.keyDrawable(
                        isModifier = searchQuery.isBlank(),
                        isAccent = searchQuery.isNotBlank(),
                        radiusPx = dp(17).toFloat(),
                        lipPx = dp(1),
                        pillCorners = true
                    )
                } else {
                    roundedDrawable(
                        if (searchQuery.isNotBlank()) palette.accentContainerBg else palette.modKeyBg,
                        dp(9).toFloat()
                    )
                }
                if (palette.isGlassTheme) {
                    bindGlassOptics(glassBackdrop)
                }
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onOpenSearch()
                }
            },
            LayoutParams(dp(34), dp(34)).apply { setMargins(dp(2), 0, dp(2), 0) }
        )
        tabs.addView(
            pillButton("Clear", accent = false) { onClearHistoryType(activeHistoryType) },
            LayoutParams(dp(46), dp(34)).apply { setMargins(dp(2), 0, dp(2), 0) }
        )
        addView(tabs)

        val ttsBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), dp(4))
        }
        ttsBar.addView(
            TextView(context).apply {
                text = "Voice"
                setTextColor(palette.mutedTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = keyTypeface
            },
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, 0, dp(6), 0)
            }
        )
        ttsBar.addView(
            pillButton("${TtsVoiceCatalog.shortLabel(selectedVoiceId)} ▾", accent = voicePickerExpanded) {
                onToggleVoicePicker()
            }.apply { setPadding(dp(10), 0, dp(10), 0) },
            LayoutParams(LayoutParams.WRAP_CONTENT, dp(26)).apply { setMargins(0, 0, dp(6), 0) }
        )
        ttsBar.addView(
            pillButton(speechSpeedLabel, accent = false) { onCycleSpeed() }.apply {
                setTextColor(palette.accentHighlight)
                setPadding(dp(9), 0, dp(9), 0)
            },
            LayoutParams(LayoutParams.WRAP_CONTENT, dp(26))
        )
        addView(ttsBar)

        if (voicePickerExpanded) {
            val stripRow = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            TtsStatusTabView.populateVoiceChipRow(
                row = stripRow,
                palette = palette,
                keyTypeface = keyTypeface,
                selectedVoiceId = selectedVoiceId,
                dpFn = ::dp,
                onSelectVoice = onSelectVoice
            )
            addView(
                HorizontalScrollView(context).apply {
                    isHorizontalScrollBarEnabled = false
                    addView(stripRow)
                },
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dp(4), 0, dp(4), dp(4))
                }
            )
        }

        if (searchQuery.isNotBlank()) {
            val filterRow = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedDrawable(palette.topBarBg, dp(8).toFloat())
                setPadding(dp(10), dp(4), dp(6), dp(4))
            }
            filterRow.addView(
                TextView(context).apply {
                    text = "Filter: \"$searchQuery\" (${filtered.size})"
                    setTextColor(palette.mutedTextColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                },
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            )
            filterRow.addView(
                pillButton("Reset", accent = false, onClick = onClearSearchFilter),
                LayoutParams(dp(52), dp(26))
            )
            addView(
                filterRow,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dp(2), 0, dp(2), dp(4))
                }
            )
        }

        val listContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(8))
        }
        val showScreenshotsSection = activeHistoryType == HistoryEntryType.CLIPBOARD &&
            searchQuery.isBlank() &&
            screenshotAccessState != ScreenshotAccessState.HIDDEN_SENSITIVE &&
            (screenshotAccessState == ScreenshotAccessState.NEEDS_PERMISSION || recentScreenshots.isNotEmpty())
        if (showScreenshotsSection) {
            listContainer.addView(
                buildRecentScreenshotsSection(nowMs),
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    setMargins(0, dp(2), 0, dp(6))
                }
            )
        }
        if (filtered.isEmpty()) {
            val emptyMessage = if (searchQuery.isNotBlank()) {
                "No ${activeHistoryType.name.lowercase()} matches \"$searchQuery\"."
            } else {
                "No ${activeHistoryType.name.lowercase()} items stored locally."
            }
            val emptyPadV = if (showScreenshotsSection) dp(18) else dp(42)
            listContainer.addView(
                TextView(context).apply {
                    text = emptyMessage
                    setTextColor(palette.mutedTextColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    gravity = Gravity.CENTER
                    setPadding(dp(12), emptyPadV, dp(12), emptyPadV)
                }
            )
        } else {
            filtered.chunked(2).forEach { pair ->
                val row = LinearLayout(context).apply {
                    orientation = HORIZONTAL
                    gravity = Gravity.TOP
                }
                row.addView(
                    buildClipCard(pair[0], nowMs),
                    LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                        setMargins(0, 0, dp(3), 0)
                    }
                )
                if (pair.size > 1) {
                    row.addView(
                        buildClipCard(pair[1], nowMs),
                        LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                            setMargins(dp(3), 0, 0, 0)
                        }
                    )
                } else {
                    row.addView(
                        android.view.View(context),
                        LayoutParams(0, dp(1), 1f).apply { setMargins(dp(3), 0, 0, 0) }
                    )
                }
                listContainer.addView(
                    row,
                    LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                        setMargins(0, dp(3), 0, dp(3))
                    }
                )
            }
        }

        val scroll = ScrollView(context).apply {
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength(dp(18))
            overScrollMode = android.view.View.OVER_SCROLL_NEVER
            addView(listContainer)
        }
        val scrollHeight = when {
            voicePickerExpanded && searchQuery.isNotBlank() -> dp(96)
            voicePickerExpanded -> dp(128)
            searchQuery.isNotBlank() -> dp(132)
            else -> dp(162)
        }
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, scrollHeight))
    }

    private fun buildRecentScreenshotsSection(nowMs: Long): LinearLayout {
        val wrapper = LinearLayout(context).apply {
            orientation = VERTICAL
        }
        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, dp(4), dp(4))
        }
        header.addView(
            TextView(context).apply {
                text = "Recent screenshots"
                setTextColor(palette.mutedTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                typeface = keyTypeface
            },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        )
        if (screenshotAccessState == ScreenshotAccessState.NEEDS_PERMISSION) {
            val promptRow = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = if (palette.isGlassTheme) {
                    palette.keyDrawable(
                        isModifier = false,
                        isAccent = false,
                        radiusPx = dp(12).toFloat(),
                        lipPx = dp(1),
                        isCardSurface = true
                    )
                } else {
                    GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        setColor(palette.keyBg)
                        setStroke(dp(1), palette.dividerColor)
                        cornerRadius = dp(12).toFloat()
                    }
                }
                if (palette.isGlassTheme) {
                    bindGlassOptics(glassBackdrop)
                }
                setPadding(dp(10), dp(8), dp(8), dp(8))
            }
            promptRow.addView(
                TextView(context).apply {
                    text = "Allow photo access to show taken screenshots"
                    setTextColor(palette.textColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = keyTypeface
                    maxLines = 2
                },
                LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(0, 0, dp(8), 0)
                }
            )
            promptRow.addView(
                pillButton("Allow", accent = true) { onRequestScreenshotPermission() }.apply {
                    setPadding(dp(12), 0, dp(12), 0)
                },
                LayoutParams(LayoutParams.WRAP_CONTENT, dp(28))
            )
            wrapper.addView(header)
            wrapper.addView(promptRow)
            return wrapper
        }

        header.addView(
            TextView(context).apply {
                text = "Tap to paste"
                setTextColor(palette.mutedTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            }
        )
        wrapper.addView(header)

        val thumbStrip = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(2), 0)
        }
        recentScreenshots.forEach { shot ->
            thumbStrip.addView(
                buildScreenshotThumbCard(shot, nowMs),
                LayoutParams(dp(58), dp(74)).apply {
                    setMargins(0, 0, dp(6), 0)
                }
            )
        }
        wrapper.addView(
            HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                overScrollMode = android.view.View.OVER_SCROLL_NEVER
                addView(thumbStrip)
            },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        )
        return wrapper
    }

    private fun buildScreenshotThumbCard(shot: RecentScreenshot, nowMs: Long): FrameLayout {
        val cornerPx = dp(10).toFloat()
        val card = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(palette.surfaceCardBg)
                setStroke(dp(1), palette.dividerColor)
                cornerRadius = cornerPx
            }
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: android.view.View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, cornerPx)
                }
            }
            clipToOutline = true
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onPasteScreenshot(shot)
            }
        }

        val imageView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            tag = shot.id
            val cached = RecentScreenshotRepository.getCachedThumbnail(shot.id)
            if (cached != null && !cached.isRecycled) {
                setImageBitmap(cached)
            } else {
                onBindScreenshotThumbnail(shot, this)
            }
        }
        card.addView(
            imageView,
            FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )

        val ageText = ClipboardAnalyzer.formatRelativeTime(shot.dateAddedMs, nowMs)
            .replace(" ago", "")
            .replace("Just now", "Now")
        val badge = TextView(context).apply {
            text = ageText
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            typeface = keyTypeface
            maxLines = 1
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(0x9E0B0D14.toInt())
                cornerRadius = dp(5).toFloat()
            }
            setPadding(dp(4), dp(1), dp(4), dp(1))
        }
        card.addView(
            badge,
            FrameLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.START
            ).apply {
                setMargins(dp(4), 0, dp(4), dp(4))
            }
        )
        return card
    }

    private fun buildClipCard(item: DecodedHistoryItem, nowMs: Long): LinearLayout {
        val insights = ClipboardAnalyzer.analyze(item.text, item.createdAtMs, nowMs)
        val card = LinearLayout(context).apply {
            orientation = VERTICAL
            background = if (palette.isGlassTheme) {
                palette.keyDrawable(
                    isModifier = false,
                    isAccent = item.isPinned,
                    radiusPx = dp(14).toFloat(),
                    lipPx = dp(1),
                    isCardSurface = !item.isPinned
                )
            } else {
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(palette.keyBg)
                    setStroke(
                        dp(1),
                        if (item.isPinned) palette.accentHighlight else palette.dividerColor
                    )
                    cornerRadius = dp(12).toFloat()
                }
            }
            if (palette.isGlassTheme) {
                bindGlassOptics(glassBackdrop)
            }
            setPadding(dp(9), dp(8), dp(7), dp(6))
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onPasteText(item.text)
            }
        }

        // Top: readable 3-line clip preview (tap anywhere on card to paste)
        card.addView(
            TextView(context).apply {
                text = item.text
                setTextColor(palette.textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = keyTypeface
                maxLines = 3
                minLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setLineSpacing(dp(1).toFloat(), 1.05f)
            },
            LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        )

        // Optional inline smart chip (OTP, Clean URL, or quick 1-tap Reply)
        val otp = insights.otpCode
        val cleanUrl = insights.cleanUrl
        val isReplyEligible = otp == null && cleanUrl == null && ClipboardAnalyzer.isReplyEligibleMessage(item.text)
        if (otp != null || cleanUrl != null || isReplyEligible) {
            val chipRow = LinearLayout(context).apply {
                orientation = HORIZONTAL
                setPadding(0, dp(5), 0, 0)
            }
            if (otp != null) {
                chipRow.addView(
                    smartChip("OTP: $otp", accent = true) { onPasteText(otp) },
                    LayoutParams(LayoutParams.WRAP_CONTENT, dp(22)).apply { setMargins(0, 0, dp(4), 0) }
                )
            } else if (cleanUrl != null) {
                chipRow.addView(
                    smartChip("Clean URL", accent = false) { onPasteText(cleanUrl.cleanUrl) },
                    LayoutParams(LayoutParams.WRAP_CONTENT, dp(22))
                )
            } else if (isReplyEligible) {
                chipRow.addView(
                    smartChip("↩ Reply", accent = true) { onReplyClip(item.text) },
                    LayoutParams(LayoutParams.WRAP_CONTENT, dp(22))
                )
            }
            card.addView(chipRow)
        }

        // Bottom: timestamp + compact action icons
        val footerRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, 0)
        }
        val metaText = if (item.isPinned) "${insights.relativeTime} • ★" else insights.relativeTime
        footerRow.addView(
            TextView(context).apply {
                text = metaText
                setTextColor(if (item.isPinned) palette.accentHighlight else palette.mutedTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        )
        footerRow.addView(
            miniIconAction(R.drawable.ic_volume, palette.mutedTextColor) {
                onSpeakClip(item.text)
            },
            LayoutParams(dp(24), dp(24)).apply { setMargins(dp(2), 0, dp(2), 0) }
        )
        footerRow.addView(
            miniIconAction(R.drawable.ic_sparkle, palette.accentHighlight) {
                onAnalyzeClipWithAi(item.text)
            },
            LayoutParams(dp(24), dp(24)).apply { setMargins(dp(1), 0, dp(2), 0) }
        )
        footerRow.addView(
            TextView(context).apply {
                text = if (item.isPinned) "★" else "☆"
                setTextColor(if (item.isPinned) palette.accentHighlight else palette.mutedTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
                background = roundedDrawable(
                    if (item.isPinned) palette.accentContainerBg else palette.modKeyBg,
                    dp(7).toFloat()
                )
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onTogglePin(item.id, item.entryType)
                }
            },
            LayoutParams(dp(24), dp(24)).apply { setMargins(dp(1), 0, dp(2), 0) }
        )
        footerRow.addView(
            miniIconAction(R.drawable.ic_close, palette.mutedTextColor) {
                onDeleteItem(item.id, item.entryType)
            },
            LayoutParams(dp(24), dp(24))
        )
        card.addView(footerRow)
        return card
    }

    private fun miniIconAction(resId: Int, tint: Int, onClick: () -> Unit): ImageView =
        ImageView(context).apply {
            setImageResource(resId)
            setColorFilter(tint)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(5), dp(5), dp(5), dp(5))
            background = roundedDrawable(palette.modKeyBg, dp(7).toFloat())
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        }

    private fun smartChip(label: String, accent: Boolean, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            setTextColor(if (accent) palette.accentOnColor else palette.accentHighlight)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            maxLines = 1
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(if (accent) palette.accentBg else palette.surfaceCardBg)
                if (!accent) {
                    setStroke(dp(1), palette.dividerColor)
                }
                cornerRadius = 999f
            }
            setPadding(dp(8), 0, dp(8), 0)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        }

    private fun pillButton(label: String, accent: Boolean, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            setTextColor(if (accent) palette.accentHighlight else palette.textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = keyTypeface
            gravity = Gravity.CENTER
            maxLines = 1
            background = if (palette.isGlassTheme) {
                palette.keyDrawable(
                    isModifier = !accent,
                    isAccent = accent,
                    radiusPx = dp(17).toFloat(),
                    lipPx = dp(1),
                    pillCorners = true
                )
            } else {
                GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 999f
                    setColor(if (accent) palette.accentContainerBg else palette.surfaceCardBg)
                    setStroke(
                        dp(1),
                        if (accent) palette.accentHighlight else palette.dividerColor
                    )
                }
            }
            if (palette.isGlassTheme) {
                bindGlassOptics(glassBackdrop)
            }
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
        fun createHorizontalSearchStrip(
            context: Context,
            palette: KeyboardThemePalette,
            typeface: Typeface,
            matches: List<DecodedHistoryItem>,
            onClipClick: (String) -> Unit
        ): HorizontalScrollView {
            val dp10 = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                10f,
                context.resources.displayMetrics
            ).toInt()
            val dp6 = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                6f,
                context.resources.displayMetrics
            ).toInt()
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            if (matches.isEmpty()) {
                row.addView(
                    TextView(context).apply {
                        text = "No matching clips"
                        setTextColor(palette.mutedTextColor)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        setPadding(dp6, 0, dp6, 0)
                    }
                )
            } else {
                matches.take(12).forEach { item ->
                    val otp = ClipboardAnalyzer.extractOtpCode(item.text)
                    val labelText = if (otp != null) "OTP: $otp" else item.text.replace('\n', ' ').take(24)
                    val chip = TextView(context).apply {
                        text = labelText
                        setTextColor(if (otp != null) Color.WHITE else palette.textColor)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        this.typeface = typeface
                        gravity = Gravity.CENTER_VERTICAL
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            setColor(if (otp != null) palette.accentBg else palette.keyBg)
                            cornerRadius = dp10.toFloat()
                        }
                        setPadding(dp10, dp6 / 2, dp10, dp6 / 2)
                        setOnClickListener {
                            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onClipClick(otp ?: item.text)
                        }
                    }
                    row.addView(
                        chip,
                        LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                            setMargins(0, 0, dp6, 0)
                        }
                    )
                }
            }
            return HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                addView(row)
            }
        }
    }
}
