package com.localkey.app.vitro

import android.graphics.Color as AndroidColor
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.localkey.ime.ui.vitro.VitroAppearance
import com.localkey.ime.ui.vitro.VitroBlurTaps
import com.localkey.ime.ui.vitro.VitroGlass
import com.localkey.ime.ui.vitro.VitroGlassShade
import com.localkey.ime.ui.vitro.VitroOptics
import com.localkey.ime.ui.vitro.VitroShaders
import kotlin.math.ceil
import kotlin.math.min

/**
 * Backdrop handle recorded by [Modifier.vitroBackdrop] and sampled by [Modifier.vitroGlassEffect].
 * Ported for Jetpack Compose (BOM 2025.02+) from `itshedimisawi/vitro`.
 */
@Stable
class VitroBackdropState internal constructor(
    internal val layer: GraphicsLayer
) {
    internal var originInRoot by mutableStateOf(Offset.Zero)
    internal var hasContent by mutableStateOf(false)
}

@Composable
fun rememberVitroBackdrop(): VitroBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { VitroBackdropState(layer) }
}

/**
 * Marks a composable layer beneath glass controls as the optical backdrop sampled by
 * [Modifier.vitroGlassEffect]. Must be attached to a sibling/background layer below the glass.
 */
fun Modifier.vitroBackdrop(backdrop: VitroBackdropState): Modifier = this
    .onGloballyPositioned { coords ->
        backdrop.originInRoot = coords.positionInRoot()
    }
    .drawWithContent {
        backdrop.layer.record {
            this@drawWithContent.drawContent()
        }
        backdrop.hasContent = true
        drawLayer(backdrop.layer)
    }

/**
 * Applies `itshedimisawi/vitro` Liquid Glass refraction, separable Gaussian blur, adaptive
 * light/dark tone veil, specular rim glints, shadow, and interactive press swell to any
 * Jetpack Compose component.
 */
fun Modifier.vitroGlassEffect(
    backdrop: VitroBackdropState,
    glass: VitroGlass = VitroGlass.Regular,
    cornerRadius: Dp = 20.dp,
    interactionSource: MutableInteractionSource? = null
): Modifier = composed {
    if (glass.isIdentity) return@composed this

    val density = LocalDensity.current
    val effectLayer = rememberGraphicsLayer()
    var originInRoot by remember { mutableStateOf(Offset.Zero) }
    var pointerTouch by remember { mutableStateOf(Offset.Zero) }
    var rawDown by remember { mutableStateOf(false) }

    val pressedFromSource = interactionSource?.collectIsPressedAsState()?.value ?: false
    val isPressed = glass.isInteractive && (rawDown || pressedFromSource)
    val pressProgress by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = spring(stiffness = 550f, dampingRatio = 0.78f),
        label = "vitro_press"
    )

    val holders = remember { VitroComposeHolders() }

    this
        .onGloballyPositioned { coords ->
            originInRoot = coords.positionInRoot()
        }
        .then(
            if (glass.isInteractive && interactionSource == null) {
                Modifier.pointerInput(glass.isInteractive) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull()
                            if (change != null) {
                                pointerTouch = change.position
                                rawDown = change.pressed
                            } else {
                                rawDown = false
                            }
                        }
                    }
                }
            } else {
                Modifier
            }
        )
        .drawWithCache {
            val radiusPx = with(density) { cornerRadius.toPx() }
            val shadowPaint = Paint().asFrameworkPaint().apply { isAntiAlias = true }
            val fallbackFill = Paint().asFrameworkPaint().apply { isAntiAlias = true }
            val fallbackRim = Paint().asFrameworkPaint().apply {
                isAntiAlias = true
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 1.2f * density.density
            }

            onDrawWithContent {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) {
                    drawContent()
                    return@onDrawWithContent
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backdrop.hasContent) {
                    val rendered = holders.drawApi33(
                        scope = this,
                        backdrop = backdrop,
                        effectLayer = effectLayer,
                        originInRoot = originInRoot,
                        glass = glass,
                        radiusPx = radiusPx,
                        pressProgress = pressProgress,
                        touchPos = pointerTouch,
                        densityPx = density.density,
                        dpToPx = { dpVal -> with(density) { dpVal.dp.toPx() } },
                        shadowPaint = shadowPaint
                    )
                    if (rendered) {
                        drawContent()
                        return@onDrawWithContent
                    }
                }

                // Fallback for pre-API 33 or before backdrop records
                val shade = VitroGlassShade(
                    saturation = glass.saturation,
                    veil = glass.brightness.coerceIn(-1f, 1f),
                    darkness = if (glass.appearance == VitroAppearance.Light) 0f else 1f,
                    tintRed = AndroidColor.red(glass.tintColor) / 255f,
                    tintGreen = AndroidColor.green(glass.tintColor) / 255f,
                    tintBlue = AndroidColor.blue(glass.tintColor) / 255f,
                    tintStrength = glass.tintAlpha * VitroOptics.TintStrength,
                    dimming = glass.dimming.coerceIn(0f, 1f)
                )
                val rgb = floatArrayOf(0.14f, 0.16f, 0.20f)
                shade.through(rgb)
                drawRoundRect(
                    color = Color(rgb[0], rgb[1], rgb[2], 0.72f),
                    cornerRadius = CornerRadius(radiusPx, radiusPx)
                )
                fallbackRim.color = AndroidColor.argb(90, 255, 255, 255)
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRoundRect(
                        0.5f, 0.5f, w - 0.5f, h - 0.5f,
                        radiusPx, radiusPx, fallbackRim
                    )
                }
                drawContent()
            }
        }
}

private class VitroComposeHolders {
    private val blurTaps = VitroBlurTaps()
    private var acrossShader: Any? = null
    private var materialShader: Any? = null
    private var shadowShader: Any? = null
    private var failed = false

    private val frames = FloatArray(VitroShaders.MaxShapes * 4)
    private val corners = FloatArray(VitroShaders.MaxShapes * 4)
    private val grows = FloatArray(VitroShaders.MaxShapes * 4)
    private val clips = FloatArray(VitroShaders.MaxShapes * 4)
    private val traits = FloatArray(VitroShaders.MaxShapes * 4)
    private val tints = FloatArray(VitroShaders.MaxShapes * 4)

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun drawApi33(
        scope: androidx.compose.ui.graphics.drawscope.DrawScope,
        backdrop: VitroBackdropState,
        effectLayer: GraphicsLayer,
        originInRoot: Offset,
        glass: VitroGlass,
        radiusPx: Float,
        pressProgress: Float,
        touchPos: Offset,
        densityPx: Float,
        dpToPx: (Float) -> Float,
        shadowPaint: android.graphics.Paint
    ): Boolean {
        if (failed) return false
        val mat = (materialShader as? RuntimeShader) ?: runCatching {
            RuntimeShader(VitroShaders.Material).also { materialShader = it }
        }.getOrElse { failed = true; return false }
        val across = (acrossShader as? RuntimeShader) ?: runCatching {
            RuntimeShader(VitroShaders.BlurAcross).also { acrossShader = it }
        }.getOrElse { failed = true; return false }
        val shad = (shadowShader as? RuntimeShader) ?: runCatching {
            RuntimeShader(VitroShaders.Shadow).also { shadowShader = it }
        }.getOrElse { failed = true; return false }

        val w = scope.size.width
        val h = scope.size.height
        val halfW = w * 0.5f
        val halfH = h * 0.5f
        val r = min(radiusPx, min(halfW, halfH))
        val grow = 1f + 0.04f * pressProgress
        val glow = (VitroOptics.PressGlow + 0.06f) * pressProgress

        frames.fill(0f); corners.fill(0f); grows.fill(0f)
        clips.fill(0f); traits.fill(0f); tints.fill(0f)

        frames[0] = halfW; frames[1] = halfH
        frames[2] = halfW; frames[3] = halfH
        corners[0] = r; corners[1] = r; corners[2] = r; corners[3] = r
        grows[0] = grow; grows[1] = grow
        grows[2] = glass.shadowOpacity.coerceIn(0f, 1f)
        grows[3] = glow
        clips[0] = -1_000_000f; clips[1] = -1_000_000f
        clips[2] = 1_000_000f; clips[3] = 1_000_000f

        traits[0] = if (glass.appearance == VitroAppearance.Light) 0f else 1f
        traits[1] = glass.dimming.coerceIn(0f, 1f)
        val tx = if (pressProgress > 0.01f && touchPos != Offset.Zero) touchPos.x else halfW
        val ty = if (pressProgress > 0.01f && touchPos != Offset.Zero) touchPos.y else halfH
        traits[2] = tx - halfW
        traits[3] = ty - halfH

        tints[0] = AndroidColor.red(glass.tintColor) / 255f
        tints[1] = AndroidColor.green(glass.tintColor) / 255f
        tints[2] = AndroidColor.blue(glass.tintColor) / 255f
        tints[3] = glass.tintAlpha * VitroOptics.TintStrength

        val shadowRadiusPx = dpToPx(glass.shadowRadiusDp)
        val shadowOffsetPx = dpToPx(glass.shadowOffsetDp)

        if (glass.shadowOpacity > 0.005f && shadowRadiusPx > 0.5f) {
            shad.setFloatUniform("count", 1f)
            shad.setFloatUniform("blend", 0f)
            shad.setFloatUniform("frames", frames)
            shad.setFloatUniform("corners", corners)
            shad.setFloatUniform("grows", grows)
            shad.setFloatUniform("clips", clips)
            shad.setFloatUniform("density", densityPx)
            shad.setFloatUniform("shadow", shadowRadiusPx, shadowOffsetPx)
            shadowPaint.shader = shad
            scope.drawIntoCanvas { c ->
                c.nativeCanvas.drawRect(0f, 0f, w, h, shadowPaint)
            }
        }

        val light = VitroOptics.lightDirection(glass.lightAngle)
        mat.setFloatUniform("count", 1f)
        mat.setFloatUniform("blend", 0f)
        mat.setFloatUniform("frames", frames)
        mat.setFloatUniform("corners", corners)
        mat.setFloatUniform("grows", grows)
        mat.setFloatUniform("clips", clips)
        mat.setFloatUniform("density", densityPx)
        mat.setFloatUniform("traits", traits)
        mat.setFloatUniform("tints", tints)
        mat.setFloatUniform("bevel", dpToPx(glass.refractionHeightDp))
        mat.setFloatUniform("depth", dpToPx(glass.refractionAmountDp))
        mat.setFloatUniform("dispersion", glass.dispersion)
        mat.setFloatUniform("zoom", 1f / VitroOptics.shownScale(glass.magnification))
        mat.setFloatUniform("saturation", glass.saturation)
        mat.setFloatUniform("brightness", glass.brightness.coerceIn(-1f, 1f))
        mat.setFloatUniform("light", light.first, light.second)
        mat.setFloatUniform("highlight", glass.highlightIntensity)
        mat.setFloatUniform("shadow", shadowRadiusPx, shadowOffsetPx)
        mat.setFloatUniform("outputAlpha", 1f)

        val blurPx = dpToPx(glass.blurRadiusDp)
        val sigma = if (blurPx > 0f) VitroOptics.blurSigma(blurPx) else 0f
        val useShaderBlur = sigma > 0f && sigma <= VitroShaders.MaxBlurSigma
        blurTaps.prepare(if (useShaderBlur) sigma else 0f)

        mat.setFloatUniform("blurCount", blurTaps.count.toFloat())
        mat.setFloatUniform("blurCentre", blurTaps.centre)
        mat.setFloatUniform("blurTaps", blurTaps.taps)
        mat.setFloatUniform("viewSize", w, h)

        var effect = RenderEffect.createRuntimeShaderEffect(mat, VitroShaders.Backdrop)
        if (useShaderBlur) {
            across.setFloatUniform("blurCount", blurTaps.count.toFloat())
            across.setFloatUniform("blurCentre", blurTaps.centre)
            across.setFloatUniform("blurTaps", blurTaps.taps)
            across.setFloatUniform("viewSize", w, h)
            val acrossEff = RenderEffect.createRuntimeShaderEffect(across, VitroShaders.Content)
            effect = RenderEffect.createChainEffect(effect, acrossEff)
        } else if (blurPx > 0f) {
            val platformBlur = RenderEffect.createBlurEffect(
                ceil(blurPx),
                ceil(blurPx),
                Shader.TileMode.CLAMP
            )
            effect = RenderEffect.createChainEffect(effect, platformBlur)
        }

        val dx = originInRoot.x - backdrop.originInRoot.x
        val dy = originInRoot.y - backdrop.originInRoot.y
        effectLayer.renderEffect = effect.asComposeRenderEffect()
        effectLayer.record(
            density = scope,
            layoutDirection = scope.layoutDirection,
            size = IntSize(ceil(w).toInt().coerceAtLeast(1), ceil(h).toInt().coerceAtLeast(1))
        ) {
            translate(-dx, -dy) {
                drawLayer(backdrop.layer)
            }
        }
        scope.clipRect(0f, 0f, w, h) {
            drawLayer(effectLayer)
        }
        return true
    }
}
