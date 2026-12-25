package com.localkey.ime.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import java.util.WeakHashMap
import kotlin.math.abs

/**
 * Coordinates 120 Hz spring-eased transitions for IME overlay sheets (AI, VTT, TTS, search/banners)
 * and keyboard page swaps (ABC <-> Clipboard <-> Emoji <-> Voice) while keeping WindowManager
 * WRAP_CONTENT sizing and SurfaceFlinger cross-window blur bounds synchronized on every frame.
 */
object SmoothSheetAnimator {

    private val EASE_OUT = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    private const val PANEL_OPEN_MS = 210L
    private const val PANEL_CLOSE_MS = 165L
    private const val PAGE_SWAP_IN_MS = 195L
    private const val PAGE_SWAP_OUT_MS = 140L
    private const val STRIP_FADE_MS = 135L

    private class PanelState(
        var targetVisible: Boolean = false,
        var animator: ValueAnimator? = null
    )

    private class PageSwapState(
        var heightAnimator: ValueAnimator? = null,
        var activeOutgoing: View? = null
    )

    private val panelStates = WeakHashMap<View, PanelState>()
    private val pageSwapStates = WeakHashMap<FrameLayout, PageSwapState>()

    fun isPanelVisible(view: View): Boolean =
        panelStates[view]?.targetVisible ?: (view.visibility == View.VISIBLE)

    /**
     * Smoothly expands/collapses an inline IME panel (AI deck, VTT bar, TTS bar, search bar, banner).
     * Never snaps window bounds abruptly: animates `layoutParams.height` on each frame so
     * [FloatingImeContainer] and IME cross-window blur stay pixel-locked to the visible dock.
     */
    fun animatePanelVisibility(
        view: View,
        show: Boolean,
        widthHintPx: Int,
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
            state.animator?.cancel()
            view.animate().cancel()

            val startHeight = currentVisibleHeight(view)
            if (!view.isLaidOut || startHeight <= 0 || view.windowToken == null) {
                view.visibility = View.GONE
                view.alpha = 1f
                view.translationY = 0f
                restoreWrapContentHeight(view)
                onHidden?.invoke()
                return
            }

            setExactHeight(view, startHeight)
            val anim = ValueAnimator.ofInt(startHeight, 0).apply {
                duration = PANEL_CLOSE_MS
                interpolator = EASE_OUT
                addUpdateListener { va ->
                    setExactHeight(view, va.animatedValue as Int)
                }
                addListener(object : AnimatorListenerAdapter() {
                    private var cancelled = false
                    override fun onAnimationCancel(animation: Animator) {
                        cancelled = true
                    }

                    override fun onAnimationEnd(animation: Animator) {
                        if (state.animator === animation) state.animator = null
                        if (!cancelled && !state.targetVisible) {
                            view.visibility = View.GONE
                            view.alpha = 1f
                            view.translationY = 0f
                            restoreWrapContentHeight(view)
                            onHidden?.invoke()
                        }
                    }
                })
            }
            state.animator = anim
            view.animate()
                .alpha(0f)
                .translationY(slidePx)
                .setDuration(PANEL_CLOSE_MS)
                .setInterpolator(EASE_OUT)
                .start()
            anim.start()
            return
        }

        // Opening or resizing while already visible
        state.targetVisible = true
        val measuredWidth = resolveWidth(view, widthHintPx)
        val lp = view.layoutParams ?: ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        view.layoutParams = lp

        if (measuredWidth <= 0 || view.windowToken == null) {
            state.animator?.cancel()
            view.animate().cancel()
            view.visibility = View.VISIBLE
            view.alpha = 1f
            view.translationY = 0f
            restoreWrapContentHeight(view)
            return
        }

        val wasActuallyHidden = !wasTargetVisible || view.visibility == View.GONE
        val startHeight = if (view.visibility == View.GONE) 0 else currentVisibleHeight(view)
        val targetHeight = measureDesiredHeight(view, measuredWidth)

        if (!wasActuallyHidden && abs(targetHeight - startHeight) <= 4) {
            // Same height already open: optional light crossfade on mode/status switch, no jitter
            if (animateContentCrossfade) {
                val targetFadeView = contentToFade ?: view
                targetFadeView.animate().cancel()
                targetFadeView.alpha = 0.68f
                targetFadeView.animate()
                    .alpha(1f)
                    .setDuration(STRIP_FADE_MS)
                    .setInterpolator(EASE_OUT)
                    .start()
            }
            return
        }

        state.animator?.cancel()
        view.animate().cancel()

        view.visibility = View.VISIBLE
        if (wasActuallyHidden) {
            view.alpha = 0f
            view.translationY = slidePx
        }
        setExactHeight(view, startHeight)

        val duration = if (wasActuallyHidden) PANEL_OPEN_MS else 170L
        val anim = ValueAnimator.ofInt(startHeight, targetHeight).apply {
            this.duration = duration
            interpolator = EASE_OUT
            addUpdateListener { va ->
                setExactHeight(view, va.animatedValue as Int)
            }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (state.animator === animation) state.animator = null
                    if (!cancelled && state.targetVisible) {
                        view.alpha = 1f
                        view.translationY = 0f
                        restoreWrapContentHeight(view)
                    }
                }
            })
        }
        state.animator = anim
        if (wasActuallyHidden) {
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(duration)
                .setInterpolator(EASE_OUT)
                .start()
        } else if (animateContentCrossfade) {
            val targetFadeView = contentToFade ?: view
            targetFadeView.alpha = 0.72f
            targetFadeView.animate()
                .alpha(1f)
                .setDuration(STRIP_FADE_MS)
                .setInterpolator(EASE_OUT)
                .start()
        }
        anim.start()
    }

    /**
     * Cross-fades and smoothly glides keyboard pages inside [container] (`QWERTY <-> CLIPBOARD <-> EMOJI <-> VOICE`)
     * while interpolating height so the glass dock never jumps abruptly.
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
        state.heightAnimator?.cancel()
        state.heightAnimator = null
        state.activeOutgoing?.animate()?.cancel()

        val canAnimate = (animatePageTransition || animateSubCrossfade) &&
            container.isLaidOut &&
            container.width > 0 &&
            container.childCount > 0

        if (!canAnimate) {
            state.activeOutgoing = null
            container.removeAllViews()
            restoreWrapContentHeight(container)
            container.addView(newContent)
            return
        }

        if (!animatePageTransition && animateSubCrossfade) {
            container.removeAllViews()
            restoreWrapContentHeight(container)
            newContent.alpha = 0.55f
            container.addView(newContent)
            newContent.animate()
                .alpha(1f)
                .setDuration(125L)
                .setInterpolator(EASE_OUT)
                .start()
            return
        }

        // Remove any older stacked views, keeping only the top outgoing child for cross-fade
        while (container.childCount > 1) {
            container.removeViewAt(0)
        }
        val outgoing = container.getChildAt(0)
        val startHeight = container.height.takeIf { it > 0 } ?: container.measuredHeight
        val targetHeight = measureDesiredHeight(newContent, container.width)

        state.activeOutgoing = outgoing
        outgoing.animate().cancel()

        val inOffset = if (directionUp) slidePx else -slidePx * 0.7f
        val outOffset = if (directionUp) -slidePx * 0.5f else slidePx * 0.75f

        newContent.alpha = 0f
        newContent.translationY = inOffset
        container.addView(newContent)

        if (abs(targetHeight - startHeight) > 4 && startHeight > 0 && targetHeight > 0) {
            setExactHeight(container, startHeight)
            val heightAnim = ValueAnimator.ofInt(startHeight, targetHeight).apply {
                duration = PAGE_SWAP_IN_MS
                interpolator = EASE_OUT
                addUpdateListener { va ->
                    setExactHeight(container, va.animatedValue as Int)
                }
                addListener(object : AnimatorListenerAdapter() {
                    private var cancelled = false
                    override fun onAnimationCancel(animation: Animator) {
                        cancelled = true
                    }

                    override fun onAnimationEnd(animation: Animator) {
                        if (state.heightAnimator === animation) state.heightAnimator = null
                        if (!cancelled) {
                            restoreWrapContentHeight(container)
                        }
                    }
                })
            }
            state.heightAnimator = heightAnim
            heightAnim.start()
        } else {
            restoreWrapContentHeight(container)
        }

        outgoing.animate()
            .alpha(0f)
            .translationY(outOffset)
            .setDuration(PAGE_SWAP_OUT_MS)
            .setInterpolator(EASE_OUT)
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
            .start()
    }

    /**
     * Gentle crossfade when the top bar switches structural modes (Idle <-> AI Drawer <-> Reply Capsule).
     */
    fun fadeTopStrip(strip: View) {
        if (!strip.isLaidOut || strip.windowToken == null) return
        strip.animate().cancel()
        strip.alpha = 0.52f
        strip.animate()
            .alpha(1f)
            .setDuration(STRIP_FADE_MS)
            .setInterpolator(EASE_OUT)
            .start()
    }

    private fun currentVisibleHeight(view: View): Int =
        when {
            view.height > 0 -> view.height
            view.layoutParams?.height ?: 0 > 0 -> view.layoutParams.height
            else -> view.measuredHeight
        }

    private fun resolveWidth(view: View, widthHintPx: Int): Int =
        when {
            view.width > 0 -> view.width
            (view.parent as? View)?.width ?: 0 > 0 -> (view.parent as View).width
            widthHintPx > 0 -> widthHintPx
            else -> view.resources.displayMetrics.widthPixels
        }

    private fun measureDesiredHeight(view: View, widthPx: Int): Int {
        val wSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        view.measure(wSpec, hSpec)
        return view.measuredHeight
    }

    private fun setExactHeight(view: View, heightPx: Int) {
        val lp = view.layoutParams ?: return
        if (lp.height != heightPx) {
            lp.height = heightPx
            view.layoutParams = lp
        }
    }

    private fun restoreWrapContentHeight(view: View) {
        val lp = view.layoutParams ?: return
        if (lp.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            view.layoutParams = lp
        }
    }
}
