package com.localkey.ime.ui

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
 * Custom zero-allocation optical glass [Drawable] giving keys, capsules, popups, and cards
 * soft curved corners, translucent crystal depth, convex upper meniscus shine, and directional
 * Fresnel + chromatic rim highlights matching Apple / QmDeve Liquid Glass surfaces.
 */
class LiquidGlassKeyDrawable(
    private val cornerRadiusPx: Float,
    private val isModifier: Boolean = false,
    private val isAccent: Boolean = false,
    private val isCardSurface: Boolean = false,
    private val pillCorners: Boolean = false,
    private val accentColor: Int = 0xFF90C2FF.toInt(),
    strokeWidthPx: Float = 2.6f
) : Drawable() {

    private var isPressedState = false
    private val boundsF = RectF()
    private val sheenRectF = RectF()
    private val clipPath = Path()
    private val sheenPath = Path()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeWidthPx
    }
    private val prismPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = maxOf(strokeWidthPx * 0.52f, 1f)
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

        val inset = rimPaint.strokeWidth * 0.55f
        boundsF.set(
            bounds.left + inset,
            bounds.top + inset,
            bounds.right - inset,
            bounds.bottom - inset
        )

        val r = effectiveRadius(boundsF.width(), boundsF.height())
        clipPath.reset()
        clipPath.addRoundRect(boundsF, r, r, Path.Direction.CW)

        // Convex top meniscus gloss over upper ~38% of droplet
        val sheenInset = rimPaint.strokeWidth * 1.15f
        sheenRectF.set(
            boundsF.left + sheenInset,
            boundsF.top + sheenInset,
            boundsF.right - sheenInset,
            boundsF.top + boundsF.height() * 0.44f
        )
        val sr = (r - sheenInset).coerceAtLeast(2f)
        sheenPath.reset()
        sheenPath.addRoundRect(sheenRectF, sr, sr, Path.Direction.CW)

        val l = boundsF.left
        val t = boundsF.top
        val ri = boundsF.right
        val b = boundsF.bottom

        fillPaint.shader = LinearGradient(
            l, t, l, b,
            when {
                isAccent -> {
                    val cr = Color.red(accentColor)
                    val cg = Color.green(accentColor)
                    val cb = Color.blue(accentColor)
                    intArrayOf(
                        Color.argb(218, minOf(cr + 28, 255), minOf(cg + 22, 255), 255),
                        Color.argb(176, cr, cg, cb),
                        Color.argb(198, (cr * 0.85f).toInt(), (cg * 0.90f).toInt(), cb)
                    )
                }
                isCardSurface -> intArrayOf(
                    Color.argb(122, 24, 34, 56),
                    Color.argb(98, 15, 22, 38),
                    Color.argb(114, 20, 30, 50)
                )
                isModifier -> intArrayOf(
                    Color.argb(74, 154, 194, 248),
                    Color.argb(38, 108, 154, 226),
                    Color.argb(58, 138, 182, 246)
                )
                else -> intArrayOf(
                    Color.argb(66, 255, 255, 255),
                    Color.argb(28, 218, 234, 255),
                    Color.argb(50, 178, 212, 255)
                )
            },
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )

        pressedPaint.shader = LinearGradient(
            l, t, l, b,
            intArrayOf(
                Color.argb(138, 255, 255, 255),
                Color.argb(96, 192, 226, 255),
                Color.argb(118, 158, 206, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )

        sheenPaint.shader = LinearGradient(
            l, sheenRectF.top, l, sheenRectF.bottom,
            intArrayOf(
                Color.argb(if (isCardSurface) 44 else if (isAccent) 88 else 72, 255, 255, 255),
                Color.argb(12, 235, 246, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )

        // Directional Fresnel catch light: luminous top-left specular -> clear mid -> soft aqua bottom-right bounce
        rimPaint.shader = LinearGradient(
            l, t, ri, b,
            intArrayOf(
                Color.argb(if (isAccent) 235 else 218, 255, 255, 255),
                Color.argb(92, 212, 234, 255),
                Color.argb(28, 190, 222, 255),
                Color.argb(96, 168, 214, 255),
                Color.argb(176, 216, 238, 255)
            ),
            floatArrayOf(0f, 0.26f, 0.52f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )

        // Subtle chromatic edge dispersion fringe (cyan top-left -> soft violet-blue bottom-right)
        prismPaint.shader = LinearGradient(
            l, t, ri, b,
            intArrayOf(
                Color.argb(72, 130, 234, 255),
                Color.TRANSPARENT,
                Color.argb(54, 186, 152, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        if (bounds.width() <= 1 || bounds.height() <= 1) return
        val r = effectiveRadius(boundsF.width(), boundsF.height())

        canvas.drawRoundRect(boundsF, r, r, fillPaint)
        if (isPressedState) {
            canvas.drawRoundRect(boundsF, r, r, pressedPaint)
        }

        val save = canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawPath(sheenPath, sheenPaint)
        canvas.restoreToCount(save)

        val insetPrism = rimPaint.strokeWidth * 0.85f
        val pr = (r - insetPrism).coerceAtLeast(1f)
        canvas.drawRoundRect(
            boundsF.left + insetPrism,
            boundsF.top + insetPrism,
            boundsF.right - insetPrism,
            boundsF.bottom - insetPrism,
            pr,
            pr,
            prismPaint
        )
        canvas.drawRoundRect(boundsF, r, r, rimPaint)

        if (isPressedState) {
            rimPaint.alpha = 255
            canvas.drawRoundRect(boundsF, r, r, rimPaint)
        }
    }

    private fun effectiveRadius(w: Float, h: Float): Float =
        if (pillCorners) {
            min(w, h) * 0.5f
        } else {
            min(cornerRadiusPx, min(w, h) * 0.48f)
        }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        rimPaint.alpha = alpha
        sheenPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        rimPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
