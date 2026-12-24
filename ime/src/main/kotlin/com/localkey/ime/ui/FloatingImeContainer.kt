package com.localkey.ime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import com.localkey.storage.ime.GlassBackdropMode
import com.localkey.storage.ime.KeyboardTheme
import kotlin.math.roundToInt

/**
 * Transparent IME wrapper that anchors [LocalKeyKeyboardView] full-width in portrait
 * and switches to a compact, draggable floating card in landscape orientation so the
 * keyboard never covers or obscures the entire screen when rotated.
 */
@SuppressLint("ViewConstructor")
class FloatingImeContainer(
    context: Context,
    val keyboardView: LocalKeyKeyboardView
) : FrameLayout(context) {

    private val cardShell = ForegroundSizedFrameLayout(context, keyboardView)
    val glassBackdrop = LiquidGlassBackdropCanvas(context)
    private var isGlassThemeActive = false
    private var isLandscape = false
    private var hasCustomOffset = false

    init {
        setBackgroundColor(Color.TRANSPARENT)
        clipChildren = false
        clipToPadding = false
        cardShell.clipChildren = false
        cardShell.clipToPadding = false
        cardShell.addView(
            glassBackdrop,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
        cardShell.addView(
            keyboardView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        )
        addView(cardShell)

        keyboardView.onFloatingDragDelta = { dx, dy ->
            moveFloatingCard(dx, dy)
        }
        keyboardView.onFloatingRecenter = {
            hasCustomOffset = false
            applyFloatingLayout()
        }
        applyFloatingLayout()
    }

    fun setGlassThemeActive(
        enabled: Boolean,
        backdropMode: GlassBackdropMode = GlassBackdropMode.CRYSTAL_BOTANICAL,
        backdropOpacity: Float = 0.85f,
        backdropRevision: Long = 0L
    ) {
        isGlassThemeActive = enabled
        glassBackdrop.setBackdropConfig(backdropMode, backdropOpacity, backdropRevision)
        applyFloatingLayout()
        keyboardView.setGlassSourceGroup(if (enabled) glassBackdrop else null)
    }

    fun isFloatingActive(): Boolean = isLandscape

    fun setLandscapeMode(landscape: Boolean) {
        if (isLandscape == landscape) return
        isLandscape = landscape
        hasCustomOffset = false
        applyFloatingLayout()
    }

    private fun applyFloatingLayout() {
        val dm = resources.displayMetrics
        if (!isLandscape) {
            layoutParams = (layoutParams as? LayoutParams)?.apply {
                width = LayoutParams.MATCH_PARENT
                height = LayoutParams.WRAP_CONTENT
            } ?: LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            )
            keyboardView.setFloatingMode(false)
            val cornerDp = if (isGlassThemeActive) 34f else 0f
            val cornerPx = if (isGlassThemeActive) dp(34).toFloat() else 0f
            cardShell.layoutParams = LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            ).apply {
                setMargins(0, 0, 0, 0)
            }
            if (isGlassThemeActive) {
                cardShell.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(Color.TRANSPARENT)
                    cornerRadius = cornerPx
                }
                cardShell.outlineProvider = ViewOutlineProvider.BACKGROUND
                cardShell.clipToOutline = true
                cardShell.elevation = dp(10).toFloat()
            } else {
                cardShell.background = null
                cardShell.clipToOutline = false
                cardShell.elevation = 0f
            }
            glassBackdrop.setGlassEnabled(isGlassThemeActive, cornerPx)
            LiquidGlassSurface.applyGlassCardHost(
                host = cardShell,
                sourceGroup = if (isGlassThemeActive) glassBackdrop else null,
                palette = KeyboardThemePalette.forTheme(
                    if (isGlassThemeActive) KeyboardTheme.LIQUID_GLASS else KeyboardTheme.MATERIAL_OBSIDIAN,
                    context
                ),
                cornerRadiusDp = cornerDp,
                refractionHeightDp = 24f,
                refractionOffsetDp = 54f,
                blurRadius = 1.5f,
                dispersion = 0.85f,
                tintAlpha = 0.03f,
                insertGlassAtIndex = 1
            )
            return
        }

        val canvasHeight = (dm.heightPixels * 0.90f).roundToInt().coerceAtLeast(dp(240))
        layoutParams = (layoutParams as? LayoutParams)?.apply {
            width = LayoutParams.MATCH_PARENT
            height = canvasHeight
        } ?: LayoutParams(LayoutParams.MATCH_PARENT, canvasHeight)

        val cardWidth = minOf(dp(384), (dm.widthPixels * 0.56f).roundToInt()).coerceAtLeast(dp(290))
        keyboardView.setFloatingMode(true)
        val existingLp = cardShell.layoutParams as? LayoutParams
        val defaultLeft = ((dm.widthPixels - cardWidth) / 2).coerceAtLeast(dp(8))
        val leftMargin = if (hasCustomOffset && existingLp != null) {
            existingLp.leftMargin.coerceIn(dp(8), (dm.widthPixels - cardWidth - dp(8)).coerceAtLeast(dp(8)))
        } else {
            defaultLeft
        }
        val bottomMargin = if (hasCustomOffset && existingLp != null) {
            existingLp.bottomMargin.coerceIn(dp(8), (canvasHeight - dp(180)).coerceAtLeast(dp(8)))
        } else {
            dp(10)
        }
        cardShell.layoutParams = LayoutParams(
            cardWidth,
            LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.START
        ).apply {
            this.leftMargin = leftMargin
            this.bottomMargin = bottomMargin
        }
        val floatCornerPx = dp(26).toFloat()
        cardShell.background = if (isGlassThemeActive) {
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.TRANSPARENT)
                cornerRadius = floatCornerPx
            }
        } else null
        cardShell.outlineProvider = if (isGlassThemeActive) ViewOutlineProvider.BACKGROUND else null
        cardShell.clipToOutline = isGlassThemeActive
        glassBackdrop.setGlassEnabled(isGlassThemeActive, floatCornerPx)
        LiquidGlassSurface.applyGlassCardHost(
            host = cardShell,
            sourceGroup = if (isGlassThemeActive) glassBackdrop else null,
            palette = KeyboardThemePalette.forTheme(
                if (isGlassThemeActive) KeyboardTheme.LIQUID_GLASS else KeyboardTheme.MATERIAL_OBSIDIAN,
                context
            ),
            cornerRadiusDp = 26f,
            refractionHeightDp = 20f,
            refractionOffsetDp = 46f,
            blurRadius = 1.5f,
            dispersion = 0.80f,
            tintAlpha = 0.03f,
            insertGlassAtIndex = 1
        )
    }

    private fun moveFloatingCard(dx: Float, dy: Float) {
        if (!isLandscape) return
        val lp = cardShell.layoutParams as? LayoutParams ?: return
        val maxLeft = (width - cardShell.width - dp(8)).coerceAtLeast(dp(8))
        val maxBottom = (height - cardShell.height - dp(8)).coerceAtLeast(dp(8))
        hasCustomOffset = true
        lp.leftMargin = (lp.leftMargin + dx).roundToInt().coerceIn(dp(8), maxLeft)
        lp.bottomMargin = (lp.bottomMargin - dy).roundToInt().coerceIn(dp(8), maxBottom)
        cardShell.layoutParams = lp
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
