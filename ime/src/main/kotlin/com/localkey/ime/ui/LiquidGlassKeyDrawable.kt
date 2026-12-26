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
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.View
import androidx.annotation.RequiresApi
import com.localkey.ime.ui.vitro.VitroOptics
import com.localkey.ime.ui.vitro.VitroShaders
import java.lang.ref.WeakReference
import kotlin.math.min

/**
 * Optical Liquid Glass [Drawable] powered by `itshedimisawi/vitro` iOS 26 calibrated optics:
 * - On Android 13+ (API 33+) when bound to a [LiquidGlassBackdropCanvas], executes
 *   [VitroShaders.KeyMaterial] (`slope^3` cubic rim refraction, RGB chromatic dispersion,
 *   5-tap light Gaussian blur, `darkBend`, and luma-calibrated `DarkRim`/`LightRim` glints).
 * - Falls back smoothly to soft diffused smoked-crystal lighting for Live Blur or older APIs.
 */
class LiquidGlassKeyDrawable(
    private val cornerRadiusPx: Float,
    private val isModifier: Boolean = false,
    private val isAccent: Boolean = false,
    private val isCardSurface: Boolean = false,
    private val pillCorners: Boolean = false,
    private val strokeOnly: Boolean = false,
    private val accentColor: Int = 0xFF90C2FF.toInt(),
    private val strokeWidthPx: Float = 2.4f,
    private val whiteBgContrast: Boolean = false
) : Drawable() {

    private var isPressedState = false
    private val boundsF = RectF()
    private val clipPath = Path()

    private var hostRef: WeakReference<View>? = null
    private var backdropRef: WeakReference<LiquidGlassBackdropCanvas>? = null
    private val viewOffset = FloatArray(2)

    private val dropGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(36, 4, 8, 16)
        maskFilter = BlurMaskFilter(maxOf(strokeWidthPx * 1.4f, 3f), BlurMaskFilter.Blur.NORMAL)
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val opticalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val softLightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = maxOf(strokeWidthPx * 2.2f, 5f)
        maskFilter = BlurMaskFilter(maxOf(strokeWidthPx * 1.35f, 3.2f), BlurMaskFilter.Blur.NORMAL)
    }

    private val whisperRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = maxOf(strokeWidthPx * 0.52f, 1.1f)
    }

    private var agslShader: Any? = null
    private var liveAgslShader: Any? = null
    private var agslFailed = false

    fun attachBackdrop(host: View, backdrop: LiquidGlassBackdropCanvas?) {
        hostRef = WeakReference(host)
        backdropRef = backdrop?.let { WeakReference(it) }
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
                    Color.argb(96, 18, 18, 22),
                    Color.argb(74, 14, 14, 18),
                    Color.argb(88, 18, 18, 22)
                )
                isModifier -> if (whiteBgContrast) {
                    intArrayOf(
                        Color.argb(122, 18, 20, 26),
                        Color.argb(96, 14, 16, 22),
                        Color.argb(112, 18, 20, 26)
                    )
                } else {
                    intArrayOf(
                        Color.argb(56, 22, 22, 28),
                        Color.argb(34, 14, 14, 18),
                        Color.argb(46, 20, 20, 26)
                    )
                }
                else -> if (whiteBgContrast) {
                    intArrayOf(
                        Color.argb(96, 20, 22, 28),
                        Color.argb(72, 14, 16, 22),
                        Color.argb(86, 18, 20, 26)
                    )
                } else {
                    intArrayOf(
                        Color.argb(42, 255, 255, 255),
                        Color.argb(20, 245, 246, 250),
                        Color.argb(30, 232, 234, 240)
                    )
                }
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

        softLightPaint.shader = LinearGradient(
            l, t, ri, b,
            intArrayOf(
                Color.argb(if (isAccent) 168 else if (strokeOnly) 122 else 138, 255, 255, 255),
                Color.argb(36, 245, 246, 250),
                Color.argb(6, 235, 236, 240),
                Color.argb(32, 240, 242, 246),
                Color.argb(if (strokeOnly) 94 else 108, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.24f, 0.52f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )

        whisperRimPaint.shader = LinearGradient(
            l, t, ri, b,
            intArrayOf(
                Color.argb(if (strokeOnly) 110 else 92, 255, 255, 255),
                Color.argb(14, 255, 255, 255),
                Color.TRANSPARENT,
                Color.argb(12, 255, 255, 255),
                Color.argb(if (strokeOnly) 82 else 70, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.22f, 0.52f, 0.80f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        if (bounds.width() <= 1 || bounds.height() <= 1) return
        val r = effectiveRadius(boundsF.width(), boundsF.height())

        if (!strokeOnly && drawOpticalLensIfAvailable(canvas, r)) {
            return
        }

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

    private fun drawOpticalLensIfAvailable(canvas: Canvas, radiusPx: Float): Boolean {
        if (isAccent || agslFailed || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return false
        }
        val host = hostRef?.get() ?: return false
        val backdrop = backdropRef?.get() ?: return false
        val shader = backdrop.getBackdropShader()
        val opacity = backdrop.getBackdropOpacity()
        if (shader == null) {
            return drawVitroLiveOverlayLens(
                canvas = canvas,
                host = host,
                radiusPx = radiusPx,
                backdropOpacity = opacity,
                useWhiteBgContrast = whiteBgContrast || backdrop.isWhiteBgContrast()
            )
        }
        if (!backdrop.computeOffsetFromBackdrop(host, viewOffset)) {
            return false
        }

        return drawVitroKeyLens(
            canvas = canvas,
            host = host,
            radiusPx = radiusPx,
            backdropShader = shader,
            backdropOpacity = opacity,
            blurEnabled = backdrop.isBlurEnabled()
        )
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawVitroLiveOverlayLens(
        canvas: Canvas,
        host: View,
        radiusPx: Float,
        backdropOpacity: Float,
        useWhiteBgContrast: Boolean
    ): Boolean {
        val runtime = (liveAgslShader as? RuntimeShader) ?: runCatching {
            RuntimeShader(VitroShaders.LiveOverlayMaterial).also { liveAgslShader = it }
        }.getOrElse {
            agslFailed = true
            return false
        }

        val halfW = boundsF.width() * 0.5f
        val halfH = boundsF.height() * 0.5f
        if (halfW <= 1f || halfH <= 1f) return false

        val density = host.resources.displayMetrics.density
        val minHalf = min(halfW, halfH)
        val bevel = min(minHalf * 0.72f, (if (isCardSurface) 14f else 11f) * density)
        val light = VitroOptics.lightDirection(-45f)
        val op = backdropOpacity.coerceIn(0f, 1f)
        val keyTintAlpha = if (useWhiteBgContrast) {
            when {
                isCardSurface -> 0.56f + op * 0.28f
                isModifier -> 0.50f + op * 0.30f
                else -> 0.38f + op * 0.36f
            }.coerceIn(0.36f, 0.86f)
        } else {
            when {
                isCardSurface -> 0.08f + op * 0.52f
                isModifier -> 0.06f + op * 0.48f
                else -> 0.025f + op * 0.34f
            }.coerceIn(0.025f, 0.72f)
        }

        runtime.setFloatUniform("uCenter", boundsF.centerX(), boundsF.centerY())
        runtime.setFloatUniform("uHalfSize", halfW, halfH)
        runtime.setFloatUniform("uCornerRadius", radiusPx)
        runtime.setFloatUniform("uBevel", maxOf(bevel, 6f))
        runtime.setFloatUniform("uDispersion", if (isCardSurface) 0.045f else 0.035f)
        runtime.setFloatUniform("uDensity", density)
        runtime.setFloatUniform("uLight", light.first, light.second)
        runtime.setFloatUniform("uHighlight", if (isCardSurface) 0.94f else 0.98f)
        runtime.setFloatUniform("uTint", 0.06f, 0.07f, 0.10f, keyTintAlpha)
        runtime.setFloatUniform("uGlow", if (isPressedState) 0.28f else 0f)
        runtime.setFloatUniform("uTouchOffset", 0f, 0f)
        runtime.setFloatUniform("uBottomShade", 0f)

        opticalPaint.shader = runtime
        canvas.drawRoundRect(boundsF, radiusPx, radiusPx, dropGlowPaint)
        canvas.drawRoundRect(boundsF, radiusPx, radiusPx, opticalPaint)
        return true
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawVitroKeyLens(
        canvas: Canvas,
        host: View,
        radiusPx: Float,
        backdropShader: Shader,
        backdropOpacity: Float,
        blurEnabled: Boolean
    ): Boolean {
        val runtime = (agslShader as? RuntimeShader) ?: runCatching {
            RuntimeShader(VitroShaders.KeyMaterial).also { agslShader = it }
        }.getOrElse {
            agslFailed = true
            return false
        }

        val halfW = boundsF.width() * 0.5f
        val halfH = boundsF.height() * 0.5f
        if (halfW <= 1f || halfH <= 1f) return false

        val density = host.resources.displayMetrics.density
        val minHalf = min(halfW, halfH)
        val bevel = min(minHalf * 0.72f, (if (isCardSurface) 14f else 11f) * density)
        val depth = (if (isCardSurface) 22f else 18f) * density
        val blurStep = if (blurEnabled) (if (isCardSurface) 1.6f else 1.15f) * density else 0f
        val light = VitroOptics.lightDirection(-45f)

        runtime.setInputShader("uBackdrop", backdropShader)
        runtime.setFloatUniform("uCenter", boundsF.centerX(), boundsF.centerY())
        runtime.setFloatUniform("uHalfSize", halfW, halfH)
        runtime.setFloatUniform("uViewOffset", viewOffset[0], viewOffset[1])
        runtime.setFloatUniform("uCornerRadius", radiusPx)
        runtime.setFloatUniform("uBevel", maxOf(bevel, 6f))
        runtime.setFloatUniform("uDepth", depth)
        runtime.setFloatUniform("uDispersion", if (isCardSurface) 0.045f else 0.032f)
        runtime.setFloatUniform("uBlurStep", blurStep)
        runtime.setFloatUniform("uDensity", density)
        runtime.setFloatUniform("uSaturation", 1.10f)
        runtime.setFloatUniform("uBrightness", if (isCardSurface) 0.44f else 0.42f)
        runtime.setFloatUniform("uDark", 1f)
        runtime.setFloatUniform(
            "uDimming",
            when {
                isCardSurface -> 0.24f
                isModifier -> 0.26f
                else -> 0.14f
            }
        )
        runtime.setFloatUniform("uLight", light.first, light.second)
        runtime.setFloatUniform("uHighlight", if (isCardSurface) 0.92f else 0.96f)
        runtime.setFloatUniform(
            "uTint",
            0.04f,
            0.05f,
            0.08f,
            if (isModifier) 0.16f else 0.05f
        )
        runtime.setFloatUniform("uGlow", if (isPressedState) 0.22f else 0f)
        runtime.setFloatUniform("uBackdropAlpha", backdropOpacity.coerceIn(0f, 1f))

        opticalPaint.shader = runtime

        canvas.drawRoundRect(boundsF, radiusPx, radiusPx, dropGlowPaint)
        canvas.drawRoundRect(boundsF, radiusPx, radiusPx, opticalPaint)
        return true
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
        opticalPaint.alpha = alpha
        dropGlowPaint.alpha = (alpha * 0.14f).toInt()
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        softLightPaint.colorFilter = colorFilter
        opticalPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
