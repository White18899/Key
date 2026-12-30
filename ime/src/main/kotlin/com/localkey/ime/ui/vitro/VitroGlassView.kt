package com.localkey.ime.ui.vitro

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.annotation.RequiresApi
import kotlin.math.ceil

/**
 * Android View renderer for `itshedimisawi/vitro` Liquid Glass:
 * - On Android 13+ (API 33+): drives two-pass separable Gaussian blur (`VitroShaders.BlurAcross`)
 *   chained into iOS 26 cubic-rim `VitroShaders.Material` via [RenderNode] + [RenderEffect], plus
 *   [VitroShaders.Shadow] drop shadow and interactive touch swell/glow.
 * - On pre-API 33 devices: draws a calibrated fallback capsule using [VitroGlassShade].
 */
@SuppressLint("ViewConstructor")
class VitroGlassView(
    context: Context,
    private var glass: VitroGlass = VitroGlass.Dock
) : View(context) {

    private var sourceGroup: ViewGroup? = null
    private var topCornerRadiusPx: Float = 0f
    private var bottomCornerRadiusPx: Float = 0f
    private var interactiveTouchEnabled: Boolean = false
    private var touchPressed: Boolean = false
    private var touchX: Float = 0f
    private var touchY: Float = 0f

    private val selfLoc = IntArray(2)
    private val sourceLoc = IntArray(2)

    private var impl: Any? = null

    private val fallbackBounds = RectF()
    private val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val fallbackRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    init {
        setWillNotDraw(false)
        setBackgroundColor(Color.TRANSPARENT)
    }

    fun bind(source: ViewGroup) {
        sourceGroup = source
        invalidate()
    }

    fun setGlass(next: VitroGlass) {
        if (glass != next) {
            glass = next
            invalidate()
        }
    }

    fun setCornerRadius(radiusPx: Float) {
        setCornerRadii(topPx = radiusPx, bottomPx = radiusPx)
    }

    fun setCornerRadii(topPx: Float, bottomPx: Float) {
        val nextTop = topPx.coerceAtLeast(0f)
        val nextBottom = bottomPx.coerceAtLeast(0f)
        if (topCornerRadiusPx != nextTop || bottomCornerRadiusPx != nextBottom) {
            topCornerRadiusPx = nextTop
            bottomCornerRadiusPx = nextBottom
            invalidate()
        }
    }

    fun setTouchEffectEnabled(enabled: Boolean) {
        interactiveTouchEnabled = enabled
        if (!enabled) {
            touchPressed = false
            invalidate()
        }
    }

    fun notifyTouchEvent(event: MotionEvent) {
        if (!interactiveTouchEnabled) return
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                touchPressed = true
                touchX = event.x
                touchY = event.y
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                touchPressed = false
                invalidate()
            }
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(widthMeasureSpec)
        } else {
            suggestedMinimumWidth
        }
        val h = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(heightMeasureSpec)
        } else {
            suggestedMinimumHeight
        }
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width
        val h = height
        if (w <= 1 || h <= 1 || glass.isIdentity) return

        val source = sourceGroup
        val liveExternalOnly = (source as? com.localkey.ime.ui.LiquidGlassBackdropCanvas)?.let {
            it.getBackdropShader() == null
        } ?: false
        val backdropOpacity = (source as? com.localkey.ime.ui.LiquidGlassBackdropCanvas)
            ?.getBackdropOpacity() ?: 1f
        val whiteBgContrast = (source as? com.localkey.ime.ui.LiquidGlassBackdropCanvas)
            ?.isWhiteBgContrast() ?: false
        val frostedFallback = (source as? com.localkey.ime.ui.LiquidGlassBackdropCanvas)?.let {
            it.isBlurEnabled() && !it.isSystemBlurActive()
        } ?: false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            canvas.isHardwareAccelerated
        ) {
            if (liveExternalOnly) {
                val api33 = (impl as? Api33Renderer) ?: Api33Renderer().also { impl = it }
                if (api33.drawLiveOverlay(
                        view = this,
                        canvas = canvas,
                        glass = glass,
                        topCornerRadiusPx = topCornerRadiusPx,
                        bottomCornerRadiusPx = bottomCornerRadiusPx,
                        backdropOpacity = backdropOpacity,
                        whiteBgContrast = whiteBgContrast,
                        frostedFallback = frostedFallback,
                        touchPressed = interactiveTouchEnabled && touchPressed,
                        touchX = touchX,
                        touchY = touchY
                    )
                ) {
                    return
                }
            } else if (source != null && source.width > 0 && source.height > 0) {
                val api33 = (impl as? Api33Renderer) ?: Api33Renderer().also { impl = it }
                if (api33.draw(
                        view = this,
                        canvas = canvas,
                        source = source,
                        glass = glass,
                        topCornerRadiusPx = topCornerRadiusPx,
                        bottomCornerRadiusPx = bottomCornerRadiusPx,
                        outputAlpha = backdropOpacity,
                        touchPressed = interactiveTouchEnabled && touchPressed,
                        touchX = touchX,
                        touchY = touchY,
                        selfLoc = selfLoc,
                        sourceLoc = sourceLoc
                    )
                ) {
                    return
                }
            }
        }

        drawFallback(canvas, w.toFloat(), h.toFloat(), liveExternalOnly, backdropOpacity)
    }

    private fun drawFallback(
        canvas: Canvas,
        w: Float,
        h: Float,
        liveExternalOnly: Boolean,
        backdropOpacity: Float
    ) {
        val shade = VitroGlassShade(
            saturation = glass.saturation,
            veil = glass.brightness.coerceIn(-1f, 1f),
            darkness = if (glass.appearance == VitroAppearance.Light) 0f else 1f,
            tintRed = Color.red(glass.tintColor) / 255f,
            tintGreen = Color.green(glass.tintColor) / 255f,
            tintBlue = Color.blue(glass.tintColor) / 255f,
            tintStrength = glass.tintAlpha * VitroOptics.TintStrength,
            dimming = glass.dimming.coerceIn(0f, 1f)
        )
        val rgb = floatArrayOf(0.11f, 0.12f, 0.15f)
        shade.through(rgb)
        fallbackBounds.set(0.5f, 0.5f, w - 0.5f, h - 0.5f)
        val fallbackAlpha = if (liveExternalOnly) {
            (backdropOpacity.coerceIn(0f, 1f) * 180f).toInt().coerceIn(8, 188)
        } else {
            (backdropOpacity.coerceIn(0f, 1f) * 210f).toInt().coerceIn(16, 220)
        }
        fallbackPaint.color = Color.argb(
            fallbackAlpha,
            (rgb[0] * 255f).toInt().coerceIn(0, 255),
            (rgb[1] * 255f).toInt().coerceIn(0, 255),
            (rgb[2] * 255f).toInt().coerceIn(0, 255)
        )
        if (bottomCornerRadiusPx <= 0.5f && topCornerRadiusPx > 0.5f) {
            val radii = floatArrayOf(
                topCornerRadiusPx, topCornerRadiusPx,
                topCornerRadiusPx, topCornerRadiusPx,
                0f, 0f, 0f, 0f
            )
            val path = android.graphics.Path().apply {
                addRoundRect(fallbackBounds, radii, android.graphics.Path.Direction.CW)
            }
            canvas.drawPath(path, fallbackPaint)
            fallbackRimPaint.strokeWidth = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                1f,
                resources.displayMetrics
            )
            fallbackRimPaint.color = Color.argb(
                (72 * glass.highlightIntensity).toInt().coerceIn(0, 140),
                255, 255, 255
            )
            canvas.drawPath(path, fallbackRimPaint)
            return
        }
        canvas.drawRoundRect(fallbackBounds, topCornerRadiusPx, topCornerRadiusPx, fallbackPaint)

        fallbackRimPaint.strokeWidth = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            1f,
            resources.displayMetrics
        )
        fallbackRimPaint.color = Color.argb(
            (72 * glass.highlightIntensity).toInt().coerceIn(0, 140),
            255,
            255,
            255
        )
        canvas.drawRoundRect(fallbackBounds, topCornerRadiusPx, topCornerRadiusPx, fallbackRimPaint)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private class Api33Renderer {
        private val backdropNode = RenderNode("vitro_backdrop_slice")
        private val effectNode = RenderNode("vitro_effect")
        private val blurTaps = VitroBlurTaps()

        private var acrossShader: RuntimeShader? = null
        private var materialShader: RuntimeShader? = null
        private var shadowShader: RuntimeShader? = null
        private var liveOverlayShader: RuntimeShader? = null
        private var shaderFailed = false

        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val liveOverlayPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun drawLiveOverlay(
            view: View,
            canvas: Canvas,
            glass: VitroGlass,
            topCornerRadiusPx: Float,
            bottomCornerRadiusPx: Float,
            backdropOpacity: Float,
            whiteBgContrast: Boolean,
            frostedFallback: Boolean,
            touchPressed: Boolean,
            touchX: Float,
            touchY: Float
        ): Boolean {
            if (shaderFailed) return false
            val live = liveOverlayShader ?: runCatching {
                RuntimeShader(VitroShaders.LiveOverlayMaterial).also { liveOverlayShader = it }
            }.getOrElse {
                shaderFailed = true
                return false
            }
            val dm = view.resources.displayMetrics
            val density = dm.density
            fun dpPx(dp: Float): Float =
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, dm)

            val w = view.width.toFloat()
            val h = view.height.toFloat()
            val halfW = w * 0.5f
            val halfH = h * 0.5f
            if (halfW <= 1f || halfH <= 1f) return false

            val maxR = minOf(halfW, halfH)
            val rTop = minOf(topCornerRadiusPx, maxR)
            val rBottom = minOf(bottomCornerRadiusPx, maxR)
            val light = VitroOptics.lightDirection(glass.lightAngle)
            val op = backdropOpacity.coerceIn(0f, 1f)
            val tintAlpha = when {
                whiteBgContrast -> (0.30f + op * 0.50f + glass.tintAlpha * 0.22f).coerceIn(0.28f, 0.88f)
                frostedFallback -> (0.24f + op * 0.48f + glass.tintAlpha * 0.18f).coerceIn(0.24f, 0.82f)
                else -> (0.015f + op * 0.58f + glass.tintAlpha * 0.18f).coerceIn(0.015f, 0.78f)
            }
            val tx = if (touchPressed) touchX - halfW else 0f
            val ty = if (touchPressed) touchY - halfH else 0f

            live.setFloatUniform("uCenter", halfW, halfH)
            live.setFloatUniform("uHalfSize", halfW, halfH)
            live.setFloatUniform("uCornerRadii", rTop, rTop, rBottom, rBottom)
            live.setFloatUniform("uBevel", maxOf(dpPx(glass.refractionHeightDp), 8f))
            live.setFloatUniform("uDispersion", glass.dispersion)
            live.setFloatUniform("uDensity", density)
            live.setFloatUniform("uLight", light.first, light.second)
            live.setFloatUniform("uHighlight", glass.highlightIntensity)
            live.setFloatUniform(
                "uTint",
                if (glass.tintAlpha > 0.01f) Color.red(glass.tintColor) / 255f else 0.04f,
                if (glass.tintAlpha > 0.01f) Color.green(glass.tintColor) / 255f else 0.05f,
                if (glass.tintAlpha > 0.01f) Color.blue(glass.tintColor) / 255f else 0.07f,
                tintAlpha
            )
            live.setFloatUniform("uGlow", if (touchPressed) VitroOptics.PressGlow + 0.16f else 0f)
            live.setFloatUniform("uTouchOffset", tx, ty)
            live.setFloatUniform("uBottomShade", if (whiteBgContrast) 0.14f else 0f)

            liveOverlayPaint.shader = live
            canvas.drawRect(0f, 0f, w, h, liveOverlayPaint)
            return true
        }

        private val frames = FloatArray(VitroShaders.MaxShapes * 4)
        private val corners = FloatArray(VitroShaders.MaxShapes * 4)
        private val grows = FloatArray(VitroShaders.MaxShapes * 4)
        private val clips = FloatArray(VitroShaders.MaxShapes * 4)
        private val traits = FloatArray(VitroShaders.MaxShapes * 4)
        private val tints = FloatArray(VitroShaders.MaxShapes * 4)

        fun draw(
            view: View,
            canvas: Canvas,
            source: ViewGroup,
            glass: VitroGlass,
            topCornerRadiusPx: Float,
            bottomCornerRadiusPx: Float,
            outputAlpha: Float,
            touchPressed: Boolean,
            touchX: Float,
            touchY: Float,
            selfLoc: IntArray,
            sourceLoc: IntArray
        ): Boolean {
            if (shaderFailed) return false
            val mat = materialShader ?: runCatching {
                RuntimeShader(VitroShaders.Material).also { materialShader = it }
            }.getOrElse {
                shaderFailed = true
                return false
            }
            val across = acrossShader ?: runCatching {
                RuntimeShader(VitroShaders.BlurAcross).also { acrossShader = it }
            }.getOrElse {
                shaderFailed = true
                return false
            }
            val shad = shadowShader ?: runCatching {
                RuntimeShader(VitroShaders.Shadow).also { shadowShader = it }
            }.getOrElse {
                shaderFailed = true
                return false
            }

            val dm = view.resources.displayMetrics
            val density = dm.density
            fun dpPx(dp: Float): Float =
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, dm)

            val w = view.width
            val h = view.height
            view.getLocationInWindow(selfLoc)
            source.getLocationInWindow(sourceLoc)
            val dx = (selfLoc[0] - sourceLoc[0]).toFloat()
            val dy = (selfLoc[1] - sourceLoc[1]).toFloat()

            // Record source backdrop translated into local bounds
            backdropNode.setPosition(0, 0, w, h)
            val bgCanvas = backdropNode.beginRecording(w, h)
            bgCanvas.translate(-dx, -dy)
            source.draw(bgCanvas)
            backdropNode.endRecording()

            val halfW = w * 0.5f
            val halfH = h * 0.5f
            val maxR = minOf(halfW, halfH)
            val rTop = minOf(topCornerRadiusPx, maxR)
            val rBottom = minOf(bottomCornerRadiusPx, maxR)
            val grow = if (touchPressed) 1.035f else 1f
            val glow = if (touchPressed) VitroOptics.PressGlow + 0.03f else 0f

            frames.fill(0f)
            corners.fill(0f)
            grows.fill(0f)
            clips.fill(0f)
            traits.fill(0f)
            tints.fill(0f)

            frames[0] = halfW
            frames[1] = halfH
            frames[2] = halfW
            frames[3] = halfH
            corners[0] = rTop
            corners[1] = rTop
            corners[2] = rBottom
            corners[3] = rBottom
            grows[0] = grow
            grows[1] = grow
            grows[2] = glass.shadowOpacity.coerceIn(0f, 1f)
            grows[3] = glow
            clips[0] = -OPEN_CLIP
            clips[1] = -OPEN_CLIP
            clips[2] = OPEN_CLIP
            clips[3] = OPEN_CLIP

            val darkAmount = when (glass.appearance) {
                VitroAppearance.Light -> 0f
                VitroAppearance.Dark, VitroAppearance.Automatic -> 1f
            }
            traits[0] = darkAmount
            traits[1] = glass.dimming.coerceIn(0f, 1f)
            traits[2] = (if (touchPressed) touchX else halfW) - halfW
            traits[3] = (if (touchPressed) touchY else halfH) - halfH

            tints[0] = Color.red(glass.tintColor) / 255f
            tints[1] = Color.green(glass.tintColor) / 255f
            tints[2] = Color.blue(glass.tintColor) / 255f
            tints[3] = glass.tintAlpha * VitroOptics.TintStrength

            val shadowRadiusPx = dpPx(glass.shadowRadiusDp)
            val shadowOffsetPx = dpPx(glass.shadowOffsetDp)

            if (glass.shadowOpacity > 0.005f && shadowRadiusPx > 0.5f) {
                shad.setShapeUniforms(density)
                shad.setFloatUniform("shadow", shadowRadiusPx, shadowOffsetPx)
                shadowPaint.shader = shad
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), shadowPaint)
            }

            val light = VitroOptics.lightDirection(glass.lightAngle)
            mat.setShapeUniforms(density)
            mat.setFloatUniform("traits", traits)
            mat.setFloatUniform("tints", tints)
            mat.setFloatUniform("bevel", dpPx(glass.refractionHeightDp))
            mat.setFloatUniform("depth", dpPx(glass.refractionAmountDp))
            mat.setFloatUniform("dispersion", glass.dispersion)
            mat.setFloatUniform("zoom", 1f / VitroOptics.shownScale(glass.magnification))
            mat.setFloatUniform("saturation", glass.saturation)
            mat.setFloatUniform("brightness", glass.brightness.coerceIn(-1f, 1f))
            mat.setFloatUniform("light", light.first, light.second)
            mat.setFloatUniform("highlight", glass.highlightIntensity)
            mat.setFloatUniform("shadow", shadowRadiusPx, shadowOffsetPx)
            mat.setFloatUniform("outputAlpha", outputAlpha)

            val blurPx = dpPx(glass.blurRadiusDp)
            val sigma = if (blurPx > 0f) VitroOptics.blurSigma(blurPx) else 0f
            val useShaderBlur = sigma > 0f && sigma <= VitroShaders.MaxBlurSigma
            blurTaps.prepare(if (useShaderBlur) sigma else 0f)
            mat.setBlurUniforms(w.toFloat(), h.toFloat())

            var effect = RenderEffect.createRuntimeShaderEffect(mat, VitroShaders.Backdrop)
            if (useShaderBlur) {
                across.setBlurUniforms(w.toFloat(), h.toFloat())
                val acrossEffect = RenderEffect.createRuntimeShaderEffect(across, VitroShaders.Content)
                effect = RenderEffect.createChainEffect(effect, acrossEffect)
            } else if (blurPx > 0f) {
                val platformBlur = RenderEffect.createBlurEffect(
                    ceil(blurPx),
                    ceil(blurPx),
                    Shader.TileMode.CLAMP
                )
                effect = RenderEffect.createChainEffect(effect, platformBlur)
            }

            effectNode.setPosition(0, 0, w, h)
            effectNode.setRenderEffect(effect)
            val effCanvas = effectNode.beginRecording(w, h)
            effCanvas.drawRenderNode(backdropNode)
            effectNode.endRecording()

            canvas.drawRenderNode(effectNode)
            return true
        }

        private fun RuntimeShader.setShapeUniforms(density: Float) {
            setFloatUniform("count", 1f)
            setFloatUniform("blend", 0f)
            setFloatUniform("frames", frames)
            setFloatUniform("corners", corners)
            setFloatUniform("grows", grows)
            setFloatUniform("clips", clips)
            setFloatUniform("density", density)
        }

        private fun RuntimeShader.setBlurUniforms(w: Float, h: Float) {
            setFloatUniform("blurCount", blurTaps.count.toFloat())
            setFloatUniform("blurCentre", blurTaps.centre)
            setFloatUniform("blurTaps", blurTaps.taps)
            setFloatUniform("viewSize", w, h)
        }
    }

    companion object {
        private const val OPEN_CLIP = 1_000_000f
    }
}
