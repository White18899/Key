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
import java.lang.ref.WeakReference
import kotlin.math.min

/**
 * Clean, natural frosted-glass keycap [Drawable] for [KeyboardThemePalette.isGlassTheme]:
 * - Uniform, subtle translucent fill + delicate top-to-bottom hairline rim (no harsh diagonal glare
 *   or bright corner rings on individual keys).
 * - Adapts fill density cleanly for [whiteBgContrast] (light/white apps), dark/wallpaper screens,
 *   and [LiquidGlassBackdropCanvas.isSystemBlurActive] thermal fallback states.
 */
class LiquidGlassKeyDrawable(
    private val cornerRadiusPx: Float,
    private val isModifier: Boolean = false,
    private val isAccent: Boolean = false,
    private val isCardSurface: Boolean = false,
    private val pillCorners: Boolean = false,
    private val strokeOnly: Boolean = false,
    private val accentColor: Int = 0xFF90C2FF.toInt(),
    private val strokeWidthPx: Float = 2.0f,
    private val whiteBgContrast: Boolean = false
) : Drawable() {

    private var isPressedState = false
    private val boundsF = RectF()
    private var lastAlphaScale = 255

    private var hostRef: WeakReference<ViewWrapper>? = null
    private var backdropRef: WeakReference<LiquidGlassBackdropCanvas>? = null

    private val dropShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(24, 0, 0, 0)
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val hairlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = maxOf(strokeWidthPx * 0.65f, 1.4f)
    }

    // Lightweight holder avoids unused import/field warnings while keeping API compat
    private class ViewWrapper

    fun attachBackdrop(
        @Suppress("UNUSED_PARAMETER") host: android.view.View,
        backdrop: LiquidGlassBackdropCanvas?
    ) {
        backdropRef = backdrop?.let { WeakReference(it) }
        if (boundsF.bottom > boundsF.top) {
            rebuildShaders()
        }
        invalidateSelf()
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

        val inset = if (strokeOnly) 1.2f else 0.75f
        boundsF.set(
            bounds.left + inset,
            bounds.top + inset,
            bounds.right - inset,
            bounds.bottom - inset
        )
        rebuildShaders()
    }

    private fun rebuildShaders() {
        val l = boundsF.left
        val t = boundsF.top
        val b = boundsF.bottom
        if (b <= t) return

        val backdrop = backdropRef?.get()
        val useWhiteBg = whiteBgContrast || (backdrop?.isWhiteBgContrast() == true)
        val frostedFallback = backdrop != null && backdrop.isBlurEnabled() && !backdrop.isSystemBlurActive()
        val op = backdrop?.getBackdropOpacity()?.coerceIn(0f, 1f) ?: 0.5f

        fillPaint.shader = LinearGradient(
            l, t, l, b,
            when {
                isAccent -> {
                    val cr = Color.red(accentColor)
                    val cg = Color.green(accentColor)
                    val cb = Color.blue(accentColor)
                    intArrayOf(
                        Color.argb(198, minOf(cr + 14, 255), minOf(cg + 12, 255), 255),
                        Color.argb(176, cr, cg, cb)
                    )
                }
                useWhiteBg -> when {
                    isCardSurface -> intArrayOf(Color.argb(148, 22, 25, 34), Color.argb(136, 16, 18, 26))
                    isModifier -> intArrayOf(Color.argb(142, 22, 24, 32), Color.argb(128, 16, 18, 26))
                    else -> intArrayOf(Color.argb(114, 26, 28, 36), Color.argb(102, 20, 22, 30))
                }
                frostedFallback -> when {
                    isCardSurface -> intArrayOf(Color.argb(126, 24, 27, 36), Color.argb(114, 18, 20, 28))
                    isModifier -> intArrayOf(Color.argb(108, 26, 29, 38), Color.argb(96, 20, 22, 30))
                    else -> intArrayOf(Color.argb(82, 32, 35, 44), Color.argb(72, 24, 27, 36))
                }
                else -> {
                    val boost = (op * 24f).toInt()
                    when {
                        isCardSurface -> intArrayOf(
                            Color.argb(78 + boost, 22, 24, 32),
                            Color.argb(66 + boost, 16, 18, 24)
                        )
                        isModifier -> intArrayOf(
                            Color.argb(62 + boost, 24, 27, 35),
                            Color.argb(52 + boost, 18, 20, 28)
                        )
                        else -> intArrayOf(
                            Color.argb(46 + (boost / 2), 255, 255, 255),
                            Color.argb(34 + (boost / 2), 235, 238, 246)
                        )
                    }
                }
            },
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )

        pressedPaint.shader = LinearGradient(
            l, t, l, b,
            intArrayOf(
                Color.argb(108, 255, 255, 255),
                Color.argb(84, 220, 236, 255)
            ),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )

        val topRimAlpha = when {
            isAccent -> 96
            useWhiteBg -> 74
            else -> 58
        }
        val bottomRimAlpha = when {
            isAccent -> 38
            useWhiteBg -> 32
            else -> 22
        }
        hairlinePaint.shader = LinearGradient(
            l, t, l, b,
            intArrayOf(
                Color.argb(topRimAlpha, 255, 255, 255),
                Color.argb(bottomRimAlpha, 255, 255, 255)
            ),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        if (bounds.width() <= 1 || bounds.height() <= 1) return
        if (fillPaint.shader == null) {
            rebuildShaders()
        }
        val r = effectiveRadius(boundsF.width(), boundsF.height())

        if (!strokeOnly) {
            canvas.save()
            canvas.translate(0f, strokeWidthPx * 0.5f)
            canvas.drawRoundRect(boundsF, r, r, dropShadowPaint)
            canvas.restore()

            canvas.drawRoundRect(boundsF, r, r, fillPaint)
            if (isPressedState) {
                canvas.drawRoundRect(boundsF, r, r, pressedPaint)
            }
        }
        canvas.drawRoundRect(boundsF, r, r, hairlinePaint)
    }

    private fun effectiveRadius(w: Float, h: Float): Float =
        if (pillCorners) {
            min(w, h) * 0.5f
        } else {
            min(cornerRadiusPx, min(w, h) * 0.45f)
        }

    override fun setAlpha(alpha: Int) {
        lastAlphaScale = alpha
        fillPaint.alpha = alpha
        hairlinePaint.alpha = alpha
        dropShadowPaint.alpha = (alpha * 0.095f).toInt()
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        hairlinePaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
