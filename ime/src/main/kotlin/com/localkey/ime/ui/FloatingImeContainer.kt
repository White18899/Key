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
    private var floatingWindowX = 0
    private var floatingWindowY = 0
    private var floatingCardWidthPx = 0

    var onWindowBoundsChanged: ((widthPx: Int, xPx: Int, yPx: Int, isFloating: Boolean) -> Unit)? = null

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
        backdropOpacity: Float = 0.55f,
        backdropRevision: Long = 0L,
        blurEnabled: Boolean = true,
        whiteBgContrast: Boolean = false,
        systemBlurActive: Boolean = true
    ) {
        isGlassThemeActive = enabled
        glassBackdrop.setBackdropConfig(
            mode = backdropMode,
            opacity = backdropOpacity,
            revision = backdropRevision,
            blur = blurEnabled,
            whiteBg = whiteBgContrast,
            systemBlur = systemBlurActive
        )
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
                    cornerRadii = floatArrayOf(
                        cornerPx, cornerPx,
                        cornerPx, cornerPx,
                        0f, 0f, 0f, 0f
                    )
                }
                cardShell.outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: android.view.View, outline: android.graphics.Outline) {
                        val r = cornerPx.roundToInt()
                        outline.setRoundRect(0, 0, view.width, view.height + r, cornerPx)
                    }
                }
                cardShell.clipToOutline = true
                cardShell.elevation = dp(10).toFloat()
            } else {
                cardShell.background = null
                cardShell.clipToOutline = false
                cardShell.elevation = 0f
            }
            glassBackdrop.setGlassEnabled(isGlassThemeActive, cornerPx, bottomCornerPx = 0f)
            LiquidGlassSurface.applyGlassCardHost(
                host = cardShell,
                sourceGroup = if (isGlassThemeActive) glassBackdrop else null,
                palette = KeyboardThemePalette.forTheme(
                    if (isGlassThemeActive) KeyboardTheme.LIQUID_GLASS else KeyboardTheme.MATERIAL_OBSIDIAN,
                    context
                ),
                cornerRadiusDp = cornerDp,
                bottomCornerRadiusDp = 0f,
                refractionHeightDp = 16f,
                refractionOffsetDp = 28f,
                blurRadius = 2.5f,
                dispersion = 0.04f,
                tintAlpha = 0.05f,
                insertGlassAtIndex = 1
            )
            onWindowBoundsChanged?.invoke(LayoutParams.MATCH_PARENT, 0, 0, false)
            return
        }

        val targetWidth = minOf(dp(384), (dm.widthPixels * 0.56f).roundToInt()).coerceAtLeast(dp(290))
        floatingCardWidthPx = targetWidth
        keyboardView.setFloatingMode(true)
        if (!hasCustomOffset) {
            floatingWindowX = ((dm.widthPixels - targetWidth) / 2).coerceAtLeast(dp(8))
            floatingWindowY = dp(24)
        } else {
            val maxX = (dm.widthPixels - targetWidth - dp(8)).coerceAtLeast(dp(8))
            val maxY = (dm.heightPixels * 0.52f).roundToInt().coerceAtLeast(dp(44))
            floatingWindowX = floatingWindowX.coerceIn(dp(8), maxX)
            floatingWindowY = floatingWindowY.coerceIn(dp(32), maxY)
        }

        layoutParams = (layoutParams as? LayoutParams)?.apply {
            width = LayoutParams.MATCH_PARENT
            height = LayoutParams.WRAP_CONTENT
        } ?: LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

        cardShell.layoutParams = LayoutParams(
            LayoutParams.MATCH_PARENT,
            LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.START
        ).apply {
            setMargins(0, 0, 0, 0)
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
        cardShell.elevation = if (isGlassThemeActive) dp(10).toFloat() else 0f
        glassBackdrop.setGlassEnabled(isGlassThemeActive, floatCornerPx)
        LiquidGlassSurface.applyGlassCardHost(
            host = cardShell,
            sourceGroup = if (isGlassThemeActive) glassBackdrop else null,
            palette = KeyboardThemePalette.forTheme(
                if (isGlassThemeActive) KeyboardTheme.LIQUID_GLASS else KeyboardTheme.MATERIAL_OBSIDIAN,
                context
            ),
            cornerRadiusDp = 26f,
            refractionHeightDp = 15f,
            refractionOffsetDp = 26f,
            blurRadius = 2.5f,
            dispersion = 0.04f,
            tintAlpha = 0.05f,
            insertGlassAtIndex = 1
        )
        onWindowBoundsChanged?.invoke(targetWidth, floatingWindowX, floatingWindowY, true)
    }

    private fun moveFloatingCard(dx: Float, dy: Float) {
        if (!isLandscape || floatingCardWidthPx <= 0) return
        val dm = resources.displayMetrics
        val maxX = (dm.widthPixels - floatingCardWidthPx - dp(8)).coerceAtLeast(dp(8))
        val maxY = (dm.heightPixels * 0.52f).roundToInt().coerceAtLeast(dp(44))
        hasCustomOffset = true
        floatingWindowX = (floatingWindowX + dx).roundToInt().coerceIn(dp(8), maxX)
        floatingWindowY = (floatingWindowY - dy).roundToInt().coerceIn(dp(32), maxY)
        onWindowBoundsChanged?.invoke(floatingCardWidthPx, floatingWindowX, floatingWindowY, true)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
