package com.localkey.ime.ui

import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import java.util.WeakHashMap

/**
 * Lightweight 120 Hz RenderNode transition coordinator (`alpha` + `translationY` only)
 * for IME overlay sheets and keyboard page swaps.
 *
 * Uses native RenderNode properties directly (avoiding both per-frame `requestLayout()`
 * loops and redundant `withLayer()` offscreen FBO allocations over `VitroGlassView` shaders).
 */
object SmoothSheetAnimator {

    private val EASE_OUT = PathInterpolator(0.2f, 0f, 0f, 1f)
    private val EASE_IN = PathInterpolator(0.4f, 0f, 1f, 1f)

    private const val PANEL_OPEN_MS = 145L
    private const val PANEL_CLOSE_MS = 110L
    private const val PANEL_CROSSFADE_MS = 100L
    private const val PAGE_SWAP_IN_MS = 135L
    private const val PAGE_SWAP_OUT_MS = 90L
    private const val STRIP_FADE_MS = 100L

    private class PanelState(
        var targetVisible: Boolean = false
    )

    private class PageSwapState(
        var activeOutgoing: View? = null
    )

    private val panelStates = WeakHashMap<View, PanelState>()
    private val pageSwapStates = WeakHashMap<FrameLayout, PageSwapState>()

    fun isPanelVisible(view: View): Boolean =
        panelStates[view]?.targetVisible ?: (view.visibility == View.VISIBLE)

    /**
     * Smoothly reveals or dismisses an inline IME sheet (`AiPreviewTabView`, `TtsStatusTabView`,
     * `VttStatusTabView`, `inlineSearchBar`, `transientBanner`) with zero layout thrashing.
     */
    fun animatePanelVisibility(
        view: View,
        show: Boolean,
        @Suppress("UNUSED_PARAMETER") widthHintPx: Int,
        slidePx: Float,
        contentToFade: View? = null,
        animateContentCrossfade: Boolean = false,
        onHidden: (() -> Unit)? = null
    ) {
        val state = panelStates.getOrPut(view) { PanelState(targetVisible = view.visibility == View.VISIBLE) }
        val wasTargetVisible = state.targetVisible

        if (!show) {
            if (!wasTargetVisible && view.visibility == View.GONE) {
                onHidden?.invoke()
                return
            }
            state.targetVisible = false
            view.animate().cancel()

            if (!view.isLaidOut || view.windowToken == null) {
                view.visibility = View.GONE
                resetTransform(view)
                onHidden?.invoke()
                return
            }

            view.animate()
                .alpha(0f)
                .translationY(-slidePx * 0.7f)
                .setDuration(PANEL_CLOSE_MS)
                .setInterpolator(EASE_IN)
                .withLayer()
                .withEndAction {
                    if (!state.targetVisible) {
                        view.visibility = View.GONE
                        resetTransform(view)
                        onHidden?.invoke()
                    }
                }
                .start()
            return
        }

        state.targetVisible = true
        restoreWrapContentHeight(view)

        if (view.windowToken == null) {
            view.animate().cancel()
            view.visibility = View.VISIBLE
            resetTransform(view)
            return
        }

        val wasHidden = !wasTargetVisible || view.visibility == View.GONE
        if (wasHidden) {
            view.animate().cancel()
            view.visibility = View.VISIBLE
            view.alpha = 0f
            view.translationY = -slidePx
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(PANEL_OPEN_MS)
                .setInterpolator(EASE_OUT)
                .withLayer()
                .start()
        } else if (animateContentCrossfade) {
            val targetFade = contentToFade ?: view
            targetFade.animate().cancel()
            targetFade.alpha = 0.68f
            targetFade.translationY = -slidePx * 0.35f
            targetFade.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(PANEL_CROSSFADE_MS)
                .setInterpolator(EASE_OUT)
                .withLayer()
                .start()
        } else {
            view.animate().cancel()
            resetTransform(view)
        }
    }

    /**
     * Zero-relayout cross-fade + vertical glide for keyboard page swaps
     * (`QWERTY <-> CLIPBOARD <-> EMOJI <-> VOICE <-> SYMBOLS`).
     */
    fun swapPage(
        container: FrameLayout,
        newContent: View,
        animatePageTransition: Boolean,
        animateSubCrossfade: Boolean,
        directionUp: Boolean,
        slidePx: Float
    ) {
        val state = pageSwapStates.getOrPut(container) { PageSwapState() }
        state.activeOutgoing?.animate()?.cancel()
        restoreWrapContentHeight(container)

        val canAnimate = (animatePageTransition || animateSubCrossfade) &&
            container.isLaidOut &&
            container.width > 0 &&
            container.childCount > 0

        if (!canAnimate) {
            state.activeOutgoing = null
            container.removeAllViews()
            container.addView(newContent)
            return
        }

        if (!animatePageTransition && animateSubCrossfade) {
            container.removeAllViews()
            newContent.alpha = 0.62f
            container.addView(newContent)
            newContent.animate()
                .alpha(1f)
                .setDuration(100L)
                .setInterpolator(EASE_OUT)
                .withLayer()
                .start()
            return
        }

        while (container.childCount > 1) {
            container.removeViewAt(0)
        }
        val outgoing = container.getChildAt(0)
        if (outgoing === newContent) {
            state.activeOutgoing = null
            resetTransform(newContent)
            return
        }
        state.activeOutgoing = outgoing
        outgoing.animate().cancel()

        val inOffset = if (directionUp) slidePx * 0.7f else -slidePx * 0.5f
        val outOffset = if (directionUp) -slidePx * 0.45f else slidePx * 0.5f

        newContent.alpha = 0f
        newContent.translationY = inOffset
        container.addView(newContent)

        outgoing.animate()
            .alpha(0f)
            .translationY(outOffset)
            .setDuration(PAGE_SWAP_OUT_MS)
            .setInterpolator(EASE_IN)
            .withLayer()
            .withEndAction {
                if (outgoing.parent === container) {
                    container.removeView(outgoing)
                }
                if (state.activeOutgoing === outgoing) {
                    state.activeOutgoing = null
                }
            }
            .start()

        newContent.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(PAGE_SWAP_IN_MS)
            .setInterpolator(EASE_OUT)
            .withLayer()
            .start()
    }

    /**
     * Quick fade when switching top strip modes.
     */
    fun fadeTopStrip(strip: View) {
        if (!strip.isLaidOut || strip.windowToken == null) return
        strip.animate().cancel()
        strip.alpha = 0.65f
        strip.animate()
            .alpha(1f)
            .setDuration(STRIP_FADE_MS)
            .setInterpolator(EASE_OUT)
            .withLayer()
            .start()
    }

    private fun resetTransform(view: View) {
        view.alpha = 1f
        view.translationY = 0f
    }

    private fun restoreWrapContentHeight(view: View) {
        val lp = view.layoutParams ?: return
        if (lp.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            view.layoutParams = lp
        }
    }
}
