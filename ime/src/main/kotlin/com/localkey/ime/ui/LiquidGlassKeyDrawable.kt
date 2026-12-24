package com.localkey.ime.ui

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.math.min

/**
 * Plush optical Liquid Glass [Drawable] inspired by soft curved corner lighting:
 * - Zero hard wireframe borders or internal clipping lines
 * - Soft diffused inner bevel light (focused on top-left & bottom-right curves)
 * - Gentle translucent smoked-crystal body with soft ambient drop glow
 */
class LiquidGlassKeyDrawable(
    private val cornerRadiusPx: Float,
    private val isModifier: Boolean = false,
    private val isAccent: Boolean = false,
    private val isCardSurface: Boolean = false,
    private val pillCorners: Boolean = false,
    private val strokeOnly: Boolean = false,
    private val accentColor: Int = 0xFF90C2FF.toInt(),
    strokeWidthPx: Float = 2.4f
) : Drawable() {

    private var isPressedState = false
    private val boundsF = RectF()
    private val clipPath = Path()

    private val dropGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(34, 4, 8, 16)
        maskFilter = BlurMaskFilter(maxOf(strokeWidthPx * 1.4f, 3f), BlurMaskFilter.Blur.NORMAL)
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    // Soft diffused inner light rim (blurred & clipped inside the rounded glass dome)
    private val softLightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = maxOf(strokeWidthPx * 2.2f, 5f)
        maskFilter = BlurMaskFilter(maxOf(strokeWidthPx * 1.35f, 3.2f), BlurMaskFilter.Blur.NORMAL)
    }

    // Ultra-delicate corner sheen whisper (high transparency so edges look softly curved, never wired)
    private val whisperRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = maxOf(strokeWidthPx * 0.52f, 1.1f)
    }

    override fun isStateful(): Boolean = true

    override fun onStateChange(state: IntArray): Boolean {
        val nextPressed = state.contains(android.R.attr.state_pressed)
        if (nextPressed != isPressedState) {
            isPressedState = nextPressed
            invalidateSelf()
            return true
        }
        return false
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        if (w <= 1f || h <= 1f) return

        val inset = if (strokeOnly) 1.5f else 1f
        boundsF.set(
            bounds.left + inset,
            bounds.top + inset,
            bounds.right - inset,
            bounds.bottom - inset
        )

        val r = effectiveRadius(boundsF.width(), boundsF.height())
        clipPath.reset()
        clipPath.addRoundRect(boundsF, r, r, Path.Direction.CW)

        val l = boundsF.left
        val t = boundsF.top
        val ri = boundsF.right
        val b = boundsF.bottom

        fillPaint.shader = LinearGradient(
            l, t, ri, b,
            when {
                isAccent -> {
                    val cr = Color.red(accentColor)
                    val cg = Color.green(accentColor)
                    val cb = Color.blue(accentColor)
                    intArrayOf(
                        Color.argb(148, minOf(cr + 22, 255), minOf(cg + 18, 255), 255),
                        Color.argb(112, cr, cg, cb),
                        Color.argb(136, (cr * 0.80f).toInt(), (cg * 0.88f).toInt(), cb)
                    )
                }
                isCardSurface -> intArrayOf(
                    Color.argb(104, 16, 22, 36),
                    Color.argb(82, 12, 16, 28),
                    Color.argb(96, 16, 22, 36)
                )
                isModifier -> intArrayOf(
                    Color.argb(58, 24, 34, 54),
                    Color.argb(34, 14, 20, 34),
                    Color.argb(48, 20, 30, 48)
                )
                else -> intArrayOf(
                    Color.argb(46, 255, 255, 255),
                    Color.argb(22, 232, 242, 255),
                    Color.argb(32, 196, 218, 248)
                )
            },
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )

        pressedPaint.shader = LinearGradient(
            l, t, l, b,
            intArrayOf(
                Color.argb(108, 255, 255, 255),
                Color.argb(72, 208, 234, 255),
                Color.argb(92, 180, 218, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )

        // Wide, soft corner light: bright pearlescent mist at top-left & bottom-right corners,
        // fading silently along the middle edges just like iOS/OriginOS Liquid Glass folders.
        softLightPaint.shader = LinearGradient(
            l, t, ri, b,
            intArrayOf(
                Color.argb(if (isAccent) 168 else if (strokeOnly) 125 else 142, 255, 255, 255),
                Color.argb(38, 226, 240, 255),
                Color.argb(6, 200, 224, 255),
                Color.argb(34, 188, 224, 255),
                Color.argb(if (strokeOnly) 96 else 112, 228, 244, 255)
            ),
            floatArrayOf(0f, 0.24f, 0.52f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )

        whisperRimPaint.shader = LinearGradient(
            l, t, ri, b,
            intArrayOf(
                Color.argb(if (strokeOnly) 115 else 96, 255, 255, 255),
                Color.argb(16, 255, 255, 255),
                Color.TRANSPARENT,
                Color.argb(14, 210, 235, 255),
                Color.argb(if (strokeOnly) 85 else 72, 220, 240, 255)
            ),
            floatArrayOf(0f, 0.22f, 0.52f, 0.80f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        if (bounds.width() <= 1 || bounds.height() <= 1) return
        val r = effectiveRadius(boundsF.width(), boundsF.height())

        if (!strokeOnly) {
            canvas.drawRoundRect(boundsF, r, r, dropGlowPaint)
            canvas.drawRoundRect(boundsF, r, r, fillPaint)
            if (isPressedState) {
                canvas.drawRoundRect(boundsF, r, r, pressedPaint)
            }
        }

        val save = canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawRoundRect(boundsF, r, r, softLightPaint)
        canvas.restoreToCount(save)

        canvas.drawRoundRect(boundsF, r, r, whisperRimPaint)
    }

    private fun effectiveRadius(w: Float, h: Float): Float =
        if (pillCorners) {
            min(w, h) * 0.5f
        } else {
            min(cornerRadiusPx, min(w, h) * 0.48f)
        }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        softLightPaint.alpha = alpha
        whisperRimPaint.alpha = alpha
        dropGlowPaint.alpha = (alpha * 0.14f).toInt()
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        softLightPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
