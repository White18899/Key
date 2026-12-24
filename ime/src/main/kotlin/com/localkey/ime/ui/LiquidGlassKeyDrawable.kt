package com.localkey.ime.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.math.min

/**
 * Clean optical Liquid Glass [Drawable] for keys, capsules, popups, and cards:
 * crystal-clear translucent center, soft rounded silhouette, subtle outer contrast halo,
 * and a single crisp directional Fresnel rim without internal banding lines.
 */
class LiquidGlassKeyDrawable(
    private val cornerRadiusPx: Float,
    private val isModifier: Boolean = false,
    private val isAccent: Boolean = false,
    private val isCardSurface: Boolean = false,
    private val pillCorners: Boolean = false,
    private val strokeOnly: Boolean = false,
    private val accentColor: Int = 0xFF90C2FF.toInt(),
    strokeWidthPx: Float = 2.2f
) : Drawable() {

    private var isPressedState = false
    private val outerHaloRectF = RectF()
    private val boundsF = RectF()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = maxOf(strokeWidthPx * 0.7f, 1.2f)
        color = Color.argb(46, 6, 12, 24)
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeWidthPx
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

        val inset = rimPaint.strokeWidth * 0.65f
        boundsF.set(
            bounds.left + inset,
            bounds.top + inset,
            bounds.right - inset,
            bounds.bottom - inset
        )
        outerHaloRectF.set(
            bounds.left + haloPaint.strokeWidth * 0.45f,
            bounds.top + haloPaint.strokeWidth * 0.45f,
            bounds.right - haloPaint.strokeWidth * 0.45f,
            bounds.bottom - haloPaint.strokeWidth * 0.45f
        )

        val l = boundsF.left
        val t = boundsF.top
        val ri = boundsF.right
        val b = boundsF.bottom

        // Clear translucent crystal fill (no milky white fog, no sharp internal bands)
        fillPaint.shader = LinearGradient(
            l, t, l, b,
            when {
                isAccent -> {
                    val cr = Color.red(accentColor)
                    val cg = Color.green(accentColor)
                    val cb = Color.blue(accentColor)
                    intArrayOf(
                        Color.argb(188, minOf(cr + 24, 255), minOf(cg + 18, 255), 255),
                        Color.argb(148, cr, cg, cb),
                        Color.argb(172, (cr * 0.85f).toInt(), (cg * 0.90f).toInt(), cb)
                    )
                }
                isCardSurface -> intArrayOf(
                    Color.argb(96, 16, 24, 40),
                    Color.argb(74, 12, 18, 32),
                    Color.argb(88, 16, 24, 40)
                )
                isModifier -> intArrayOf(
                    Color.argb(56, 28, 42, 68),
                    Color.argb(32, 16, 26, 46),
                    Color.argb(46, 24, 38, 62)
                )
                else -> intArrayOf(
                    Color.argb(44, 255, 255, 255),
                    Color.argb(16, 224, 238, 255),
                    Color.argb(28, 186, 214, 255)
                )
            },
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )

        pressedPaint.shader = LinearGradient(
            l, t, l, b,
            intArrayOf(
                Color.argb(122, 255, 255, 255),
                Color.argb(84, 198, 228, 255),
                Color.argb(104, 168, 212, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )

        // Single clean Fresnel edge catch-light: crisp specular top-left & bottom-right bounce
        rimPaint.shader = LinearGradient(
            l, t, ri, b,
            intArrayOf(
                Color.argb(if (isAccent) 232 else 212, 255, 255, 255),
                Color.argb(74, 218, 238, 255),
                Color.argb(24, 190, 222, 255),
                Color.argb(84, 174, 220, 255),
                Color.argb(168, 224, 242, 255)
            ),
            floatArrayOf(0f, 0.25f, 0.52f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        if (bounds.width() <= 1 || bounds.height() <= 1) return
        val r = effectiveRadius(boundsF.width(), boundsF.height())
        val hr = effectiveRadius(outerHaloRectF.width(), outerHaloRectF.height())

        canvas.drawRoundRect(outerHaloRectF, hr, hr, haloPaint)
        if (!strokeOnly) {
            canvas.drawRoundRect(boundsF, r, r, fillPaint)
            if (isPressedState) {
                canvas.drawRoundRect(boundsF, r, r, pressedPaint)
            }
        }
        canvas.drawRoundRect(boundsF, r, r, rimPaint)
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
        haloPaint.alpha = alpha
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
