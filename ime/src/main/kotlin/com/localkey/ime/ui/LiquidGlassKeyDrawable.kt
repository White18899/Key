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
import java.lang.ref.WeakReference
import kotlin.math.min

/**
 * Plush optical Liquid Glass [Drawable] inspired by soft curved corner lighting:
 * - Zero hard wireframe borders or internal clipping lines
 * - On Android 13+ (API 33+) when bound to a [LiquidGlassBackdropCanvas], runs a single-pass
 *   AGSL [RuntimeShader] that samples, bends, magnifies, and prism-disperses real backdrop pixels
 *   around the rounded bevel rim (`sdRoundedRect`)
 * - Falls back smoothly to soft diffused smoked-crystal lighting for Live Blur or older APIs
 */
class LiquidGlassKeyDrawable(
    private val cornerRadiusPx: Float,
    private val isModifier: Boolean = false,
    private val isAccent: Boolean = false,
    private val isCardSurface: Boolean = false,
    private val pillCorners: Boolean = false,
    private val strokeOnly: Boolean = false,
    private val accentColor: Int = 0xFF90C2FF.toInt(),
    private val strokeWidthPx: Float = 2.4f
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
                isModifier -> intArrayOf(
                    Color.argb(56, 22, 22, 28),
                    Color.argb(34, 14, 14, 18),
                    Color.argb(46, 20, 20, 26)
                )
                else -> intArrayOf(
                    Color.argb(42, 255, 255, 255),
                    Color.argb(20, 245, 246, 250),
                    Color.argb(30, 232, 234, 240)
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
        val shader = backdrop.getBackdropShader() ?: return false
        if (!backdrop.computeOffsetFromBackdrop(host, viewOffset)) {
            return false
        }

        return drawAgslLens(canvas, radiusPx, shader, backdrop.getBackdropOpacity())
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawAgslLens(
        canvas: Canvas,
        radiusPx: Float,
        backdropShader: Shader,
        backdropOpacity: Float
    ): Boolean {
        val runtime = (agslShader as? RuntimeShader) ?: runCatching {
            RuntimeShader(KEY_REFRACTION_AGSL).also { agslShader = it }
        }.getOrElse {
            agslFailed = true
            return false
        }

        val halfW = boundsF.width() * 0.5f
        val halfH = boundsF.height() * 0.5f
        if (halfW <= 1f || halfH <= 1f) return false

        val minHalf = min(halfW, halfH)
        val rimWidth = when {
            isCardSurface -> min(minHalf * 0.65f, maxOf(radiusPx * 0.95f, 34f))
            else -> min(minHalf * 0.72f, maxOf(radiusPx * 0.85f, 24f))
        }
        val refractionPx = when {
            isCardSurface -> min(minHalf * 0.48f, 26f)
            else -> min(minHalf * 0.42f, 18f)
        }
        val dispersionPx = if (isCardSurface) 4.2f else 3.0f

        runtime.setInputShader("uBackdrop", backdropShader)
        runtime.setFloatUniform("uCenter", boundsF.centerX(), boundsF.centerY())
        runtime.setFloatUniform("uHalfSize", halfW, halfH)
        runtime.setFloatUniform("uViewOffset", viewOffset[0], viewOffset[1])
        runtime.setFloatUniform("uCornerRadius", radiusPx)
        runtime.setFloatUniform("uRimWidth", maxOf(rimWidth, 8f))
        runtime.setFloatUniform("uRefractionPx", refractionPx)
        runtime.setFloatUniform("uDispersionPx", dispersionPx)

        val tintAlpha = when {
            isCardSurface -> 0.40f
            isModifier -> 0.44f
            else -> 0.34f
        }
        runtime.setFloatUniform("uTint", 0.04f, 0.05f, 0.07f, tintAlpha)
        runtime.setFloatUniform("uPressed", if (isPressedState) 1f else 0f)
        runtime.setFloatUniform("uBackdropAlpha", backdropOpacity.coerceIn(0.25f, 1f))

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

    companion object {
        private const val KEY_REFRACTION_AGSL = """
            uniform shader uBackdrop;
            uniform float2 uCenter;
            uniform float2 uHalfSize;
            uniform float2 uViewOffset;
            uniform float uCornerRadius;
            uniform float uRimWidth;
            uniform float uRefractionPx;
            uniform float uDispersionPx;
            uniform float4 uTint;
            uniform float uPressed;
            uniform float uBackdropAlpha;

            half4 main(float2 fragCoord) {
                float2 p = fragCoord - uCenter;
                float2 q = abs(p) - (uHalfSize - uCornerRadius);
                float2 maxQ = max(q, float2(0.0));
                float qLen = length(maxQ);
                float d = qLen + min(max(q.x, q.y), 0.0) - uCornerRadius;

                float aa = clamp(0.5 - d, 0.0, 1.0);
                if (aa <= 0.0) {
                    return half4(0.0);
                }

                float2 g = (qLen > 0.001)
                    ? (maxQ / qLen)
                    : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
                float2 s = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);
                float2 n = s * g;

                float distInside = max(-d, 0.0);
                float edgeT = clamp(1.0 - distInside / uRimWidth, 0.0, 1.0);
                float curve = edgeT * edgeT * (3.0 - 2.0 * edgeT);

                float2 baseCoord = fragCoord + uViewOffset;
                float2 refractedCoord = baseCoord - n * (curve * uRefractionPx);
                float2 disp = n * (curve * uDispersionPx);

                half rSample = uBackdrop.eval(refractedCoord + disp).r;
                half gSample = uBackdrop.eval(refractedCoord).g;
                half bSample = uBackdrop.eval(refractedCoord - disp).b;
                half3 glassBg = half3(rSample, gSample, bSample);

                // Subtle contrast lift + translucent smoked-crystal dome veil for legible white labels
                half3 domeTint = half3(uTint.rgb);
                half3 col = mix(glassBg, domeTint, half(uTint.a));

                // Diagonal corner specular catchlight (top-left warm/white + bottom-right whisper)
                float topLeftCatch = clamp(dot(n, float2(-0.707, -0.707)), 0.0, 1.0);
                float bottomRightCatch = clamp(dot(n, float2(0.707, 0.707)), 0.0, 1.0);
                float rimBand = pow(edgeT, 1.75);
                float specular = rimBand * (0.14 + 0.34 * topLeftCatch + 0.22 * bottomRightCatch);
                col += half3(specular);

                // Bright frosted feedback lift on key press
                col = mix(col, half3(0.86, 0.92, 1.0), half(uPressed * 0.44));

                float finalAlpha = clamp(mix(0.45, 0.96, uBackdropAlpha) + specular * 0.25, 0.0, 1.0) * aa;
                return half4(col * finalAlpha, finalAlpha);
            }
        """
    }
}
