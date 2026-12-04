package com.localkey.ime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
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

    private var isLandscape = false
    private var hasCustomOffset = false

    init {
        setBackgroundColor(Color.TRANSPARENT)
        clipChildren = false
        clipToPadding = false
        addView(keyboardView)

        keyboardView.onFloatingDragDelta = { dx, dy ->
            moveFloatingCard(dx, dy)
        }
        keyboardView.onFloatingRecenter = {
            hasCustomOffset = false
            applyFloatingLayout()
        }
        applyFloatingLayout()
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
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            keyboardView.setFloatingMode(false)
            keyboardView.layoutParams = LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
            return
        }

        val canvasHeight = (dm.heightPixels * 0.90f).roundToInt().coerceAtLeast(dp(240))
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, canvasHeight)

        val cardWidth = minOf(dp(384), (dm.widthPixels * 0.56f).roundToInt()).coerceAtLeast(dp(290))
        keyboardView.setFloatingMode(true)
        val existingLp = keyboardView.layoutParams as? LayoutParams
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
        keyboardView.layoutParams = LayoutParams(
            cardWidth,
            LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.START
        ).apply {
            this.leftMargin = leftMargin
            this.bottomMargin = bottomMargin
        }
    }

    private fun moveFloatingCard(dx: Float, dy: Float) {
        if (!isLandscape) return
        val lp = keyboardView.layoutParams as? LayoutParams ?: return
        val maxLeft = (width - keyboardView.width - dp(8)).coerceAtLeast(dp(8))
        val maxBottom = (height - keyboardView.height - dp(8)).coerceAtLeast(dp(8))
        hasCustomOffset = true
        lp.leftMargin = (lp.leftMargin + dx).roundToInt().coerceIn(dp(8), maxLeft)
        lp.bottomMargin = (lp.bottomMargin - dy).roundToInt().coerceIn(dp(8), maxBottom)
        keyboardView.layoutParams = lp
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
