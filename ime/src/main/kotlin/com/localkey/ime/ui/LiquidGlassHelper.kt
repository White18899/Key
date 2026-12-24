package com.localkey.ime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.qmdeve.liquidglass.widget.LiquidGlassView

/**
 * [FrameLayout] whose measured size is dictated strictly by [sizingChild] so background
 * [LiquidGlassView] / shader layers always match exact foreground dimensions and never inflate
 * `WRAP_CONTENT` rows or the IME window height.
 */
@SuppressLint("ViewConstructor")
class ForegroundSizedFrameLayout(
    context: Context,
    private val sizingChild: View
) : FrameLayout(context) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (sizingChild.visibility == View.GONE) {
            setMeasuredDimension(0, 0)
            return
        }
        measureChildWithMargins(sizingChild, widthMeasureSpec, 0, heightMeasureSpec, 0)
        val lp = sizingChild.layoutParams as? MarginLayoutParams
        val targetW = (sizingChild.measuredWidth + (lp?.leftMargin ?: 0) + (lp?.rightMargin ?: 0) +
            paddingLeft + paddingRight).coerceAtLeast(suggestedMinimumWidth)
        val targetH = (sizingChild.measuredHeight + (lp?.topMargin ?: 0) + (lp?.bottomMargin ?: 0) +
            paddingTop + paddingBottom).coerceAtLeast(suggestedMinimumHeight)
        val resolvedW = resolveSize(targetW, widthMeasureSpec)
        val resolvedH = resolveSize(targetH, heightMeasureSpec)
        setMeasuredDimension(resolvedW, resolvedH)

        val exactW = MeasureSpec.makeMeasureSpec(
            (resolvedW - paddingLeft - paddingRight).coerceAtLeast(0),
            MeasureSpec.EXACTLY
        )
        val exactH = MeasureSpec.makeMeasureSpec(
            (resolvedH - paddingTop - paddingBottom).coerceAtLeast(0),
            MeasureSpec.EXACTLY
        )
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child !== sizingChild && child.visibility != View.GONE) {
                child.measure(exactW, exactH)
            }
        }
    }
}

/**
 * Static translucent aurora / caustic layer mounted behind the IME foreground when
 * [com.localkey.storage.ime.KeyboardTheme.LIQUID_GLASS] is active.
 */
@SuppressLint("ViewConstructor")
class LiquidGlassBackdropCanvas(context: Context) : FrameLayout(context) {

    private var cornerRadiusPx: Float = 0f
    private val clipPath = Path()
    private val clipRect = RectF()
    private val shimmerView = StaticAuroraLayer(context)

    init {
        setBackgroundColor(Color.TRANSPARENT)
        visibility = View.GONE
        addView(shimmerView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun setGlassEnabled(enabled: Boolean, floatingCornerPx: Float = 0f) {
        cornerRadiusPx = floatingCornerPx
        visibility = if (enabled) View.VISIBLE else View.GONE
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(widthMeasureSpec)
        } else {
            0
        }
        val h = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(heightMeasureSpec)
        } else {
            0
        }
        setMeasuredDimension(w, h)
        val exactW = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY)
        val exactH = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
        for (i in 0 until childCount) {
            getChildAt(i).measure(exactW, exactH)
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (cornerRadiusPx > 0f && width > 0 && height > 0) {
            clipRect.set(0f, 0f, width.toFloat(), height.toFloat())
            clipPath.reset()
            clipPath.addRoundRect(clipRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)
            val save = canvas.save()
            canvas.clipPath(clipPath)
            super.dispatchDraw(canvas)
            canvas.restoreToCount(save)
        } else {
            super.dispatchDraw(canvas)
        }
    }

    private class StaticAuroraLayer(context: Context) : View(context) {
        private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val orb1Paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val orb2Paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val w = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) {
                MeasureSpec.getSize(widthMeasureSpec)
            } else {
                0
            }
            val h = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
                MeasureSpec.getSize(heightMeasureSpec)
            } else {
                0
            }
            setMeasuredDimension(w, h)
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w <= 0 || h <= 0) return

            basePaint.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(
                    Color.argb(38, 18, 28, 48),
                    Color.argb(46, 12, 20, 36),
                    Color.argb(62, 10, 16, 30)
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )

            orb1Paint.shader = RadialGradient(
                w * 0.18f,
                h * 0.22f,
                maxOf(w, h) * 0.55f,
                intArrayOf(
                    Color.argb(72, 130, 194, 255),
                    Color.argb(26, 82, 148, 240),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )

            orb2Paint.shader = RadialGradient(
                w * 0.84f,
                h * 0.72f,
                maxOf(w, h) * 0.52f,
                intArrayOf(
                    Color.argb(64, 150, 232, 255),
                    Color.argb(24, 132, 152, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )

            ribbonPaint.shader = LinearGradient(
                0f, 0f, w.toFloat(), h * 0.42f,
                intArrayOf(
                    Color.argb(46, 245, 250, 255),
                    Color.argb(14, 200, 228, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.4f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        override fun onDraw(canvas: Canvas) {
            if (width <= 0 || height <= 0) return
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), basePaint)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), orb1Paint)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), orb2Paint)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), ribbonPaint)
        }
    }
}

/**
 * Wraps a foreground card or capsule with a live [LiquidGlassView] lens on Android 13+ (API 33+)
 * when [KeyboardThemePalette.isGlassTheme] is active and [sourceGroup] is provided.
 */
object LiquidGlassSurface {

    private const val TAG_GLASS = "localkey_glass_layer"
    private const val TAG_RIM = "localkey_glass_rim"

    fun wrapHeroSurface(
        context: Context,
        foreground: View,
        sourceGroup: ViewGroup?,
        palette: KeyboardThemePalette,
        cornerRadiusDp: Float,
        refractionHeightDp: Float = 14f,
        refractionOffsetDp: Float = 36f,
        blurRadius: Float = 16f,
        dispersion: Float = 0.55f,
        tintAlpha: Float = 0.14f,
        touchGlow: Boolean = false,
        wrapWidth: Boolean = false
    ): View {
        if (!palette.isGlassTheme ||
            sourceGroup == null ||
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        ) {
            return foreground
        }

        val dm = context.resources.displayMetrics
        fun dpPx(dp: Float): Float =
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, dm)

        val cornerPx = dpPx(cornerRadiusDp)
        val glassView = buildGlassView(
            context = context,
            sourceGroup = sourceGroup,
            cornerPx = cornerPx,
            refractionHeightPx = dpPx(refractionHeightDp),
            refractionOffsetPx = dpPx(refractionOffsetDp),
            blurRadius = blurRadius,
            dispersion = dispersion,
            tintAlpha = tintAlpha,
            touchGlow = touchGlow
        )
        val rimOverlay = buildRimOverlay(context, cornerPx, dpPx(1f))

        return ForegroundSizedFrameLayout(context, foreground).apply {
            clipToPadding = false
            clipChildren = true
            addView(
                glassView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            addView(
                foreground,
                FrameLayout.LayoutParams(
                    if (wrapWidth) FrameLayout.LayoutParams.WRAP_CONTENT else FrameLayout.LayoutParams.MATCH_PARENT,
                    if (wrapWidth) FrameLayout.LayoutParams.MATCH_PARENT else FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER_VERTICAL
                )
            )
            addView(
                rimOverlay,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }
    }

    fun applyGlassCardHost(
        host: FrameLayout,
        sourceGroup: ViewGroup?,
        palette: KeyboardThemePalette,
        cornerRadiusDp: Float,
        refractionHeightDp: Float = 14f,
        refractionOffsetDp: Float = 36f,
        blurRadius: Float = 16f,
        dispersion: Float = 0.55f,
        tintAlpha: Float = 0.14f,
        insertGlassAtIndex: Int = 0
    ) {
        val oldGlass = host.findViewWithTag<View>(TAG_GLASS)
        val oldRim = host.findViewWithTag<View>(TAG_RIM)
        if (!palette.isGlassTheme ||
            sourceGroup == null ||
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        ) {
            oldGlass?.let { host.removeView(it) }
            oldRim?.let { host.removeView(it) }
            return
        }

        val dm = host.context.resources.displayMetrics
        fun dpPx(dp: Float): Float =
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, dm)

        val cornerPx = dpPx(cornerRadiusDp)
        if (oldGlass is LiquidGlassView) {
            oldGlass.apply {
                setCornerRadius(cornerPx)
                setRefractionHeight(dpPx(refractionHeightDp))
                setRefractionOffset(dpPx(refractionOffsetDp))
                setBlurRadius(blurRadius)
                setDispersion(dispersion)
                setTintAlpha(tintAlpha)
                bind(sourceGroup)
            }
            return
        }

        oldGlass?.let { host.removeView(it) }
        oldRim?.let { host.removeView(it) }

        val glassView = buildGlassView(
            context = host.context,
            sourceGroup = sourceGroup,
            cornerPx = cornerPx,
            refractionHeightPx = dpPx(refractionHeightDp),
            refractionOffsetPx = dpPx(refractionOffsetDp),
            blurRadius = blurRadius,
            dispersion = dispersion,
            tintAlpha = tintAlpha,
            touchGlow = false
        ).apply { tag = TAG_GLASS }

        val rimOverlay = buildRimOverlay(host.context, cornerPx, dpPx(1.25f)).apply { tag = TAG_RIM }

        host.addView(
            glassView,
            insertGlassAtIndex.coerceIn(0, host.childCount),
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        host.addView(
            rimOverlay,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
    }

    private fun buildGlassView(
        context: Context,
        sourceGroup: ViewGroup,
        cornerPx: Float,
        refractionHeightPx: Float,
        refractionOffsetPx: Float,
        blurRadius: Float,
        dispersion: Float,
        tintAlpha: Float,
        touchGlow: Boolean
    ): LiquidGlassView =
        LiquidGlassView(context).apply {
            setCornerRadius(cornerPx)
            setRefractionHeight(refractionHeightPx)
            setRefractionOffset(refractionOffsetPx)
            setBlurRadius(blurRadius)
            setDispersion(dispersion)
            setTintColorRed(0.76f)
            setTintColorGreen(0.86f)
            setTintColorBlue(1.0f)
            setTintAlpha(tintAlpha)
            setDraggableEnabled(false)
            setElasticEnabled(false)
            setTouchEffectEnabled(touchGlow)
            bind(sourceGroup)
        }

    private fun buildRimOverlay(context: Context, cornerPx: Float, strokePx: Float): View =
        View(context).apply {
            isClickable = false
            isFocusable = false
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.TRANSPARENT)
                setStroke(
                    maxOf(strokePx.toInt(), 1),
                    Color.argb(110, 224, 240, 255)
                )
                cornerRadius = cornerPx
            }
        }
}
