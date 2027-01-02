package com.localkey.ime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.localkey.ime.ui.vitro.VitroGlass
import com.localkey.ime.ui.vitro.VitroGlassView
import com.localkey.storage.ime.GlassBackdropMode
import java.io.File
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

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
 * Optical backdrop layer mounted behind the IME foreground when
 * [com.localkey.storage.ime.KeyboardTheme.LIQUID_GLASS] is active.
 *
 * Generates and caches a crisp [Bitmap] + [BitmapShader] for the active [GlassBackdropMode]
 * (Botanical, Aurora, Custom Photo, or Live App Blur) so both outer [LiquidGlassView] docks and
 * individual [LiquidGlassKeyDrawable] keys refract, magnify, and prism-disperse the exact same pixels.
 */
@SuppressLint("ViewConstructor")
class LiquidGlassBackdropCanvas(context: Context) : FrameLayout(context) {

    private var cornerRadiusPx: Float = 0f
    private var bottomCornerRadiusPx: Float = 0f
    private var backdropMode: GlassBackdropMode = GlassBackdropMode.CRYSTAL_BOTANICAL
    private var backdropOpacity: Float = 0.85f
    private var customPhotoFile: File? = File(context.filesDir, CUSTOM_PHOTO_FILENAME)
    private var backdropRevision: Long = 0L
    private var blurEnabled: Boolean = true
    private var whiteBgContrast: Boolean = false
    private var systemBlurActive: Boolean = true

    private val clipPath = Path()
    private val clipRect = RectF()
    private val backdropLoc = IntArray(2)
    private val targetLoc = IntArray(2)

    private val backdropLayer = BackdropRenderLayer(context)

    init {
        setBackgroundColor(Color.TRANSPARENT)
        visibility = View.GONE
        addView(backdropLayer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun setGlassEnabled(
        enabled: Boolean,
        floatingCornerPx: Float = 0f,
        bottomCornerPx: Float = floatingCornerPx
    ) {
        cornerRadiusPx = floatingCornerPx
        bottomCornerRadiusPx = bottomCornerPx
        visibility = if (enabled) View.VISIBLE else View.GONE
        if (!enabled) {
            backdropLayer.releaseCaches()
        }
        invalidate()
    }

    fun setBackdropConfig(
        mode: GlassBackdropMode,
        opacity: Float,
        revision: Long,
        blur: Boolean = blurEnabled,
        whiteBg: Boolean = whiteBgContrast,
        systemBlur: Boolean = systemBlurActive,
        photoFile: File = File(context.filesDir, CUSTOM_PHOTO_FILENAME)
    ) {
        val clampedOpacity = opacity.coerceIn(0.0f, 1.0f)
        val changed = mode != backdropMode ||
            clampedOpacity != backdropOpacity ||
            revision != backdropRevision ||
            blur != blurEnabled ||
            whiteBg != whiteBgContrast ||
            systemBlur != systemBlurActive ||
            photoFile.absolutePath != customPhotoFile?.absolutePath
        backdropMode = mode
        backdropOpacity = clampedOpacity
        backdropRevision = revision
        blurEnabled = blur
        whiteBgContrast = whiteBg
        systemBlurActive = systemBlur
        customPhotoFile = photoFile
        if (changed) {
            backdropLayer.updateConfig(
                nextMode = mode,
                nextOpacity = clampedOpacity,
                nextPhotoFile = photoFile,
                nextRevision = revision,
                nextBlurEnabled = blur,
                nextSystemBlurActive = systemBlur
            )
            invalidate()
        }
    }

    fun getBackdropShader(): Shader? =
        if (visibility == View.VISIBLE) backdropLayer.cachedShader else null

    fun getBackdropOpacity(): Float = backdropOpacity

    fun getBackdropMode(): GlassBackdropMode = backdropMode

    fun isBlurEnabled(): Boolean = blurEnabled

    fun isWhiteBgContrast(): Boolean = whiteBgContrast

    fun isSystemBlurActive(): Boolean = systemBlurActive

    /**
     * Computes `(targetViewWinXY - backdropWinXY)` into [outOffset] with zero allocations.
     * Returns `true` when both views are attached and sized.
     */
    fun computeOffsetFromBackdrop(targetView: View, outOffset: FloatArray): Boolean {
        if (width <= 0 || height <= 0 || !isAttachedToWindow || !targetView.isAttachedToWindow) {
            return false
        }
        getLocationInWindow(backdropLoc)
        targetView.getLocationInWindow(targetLoc)
        outOffset[0] = (targetLoc[0] - backdropLoc[0]).toFloat()
        outOffset[1] = (targetLoc[1] - backdropLoc[1]).toFloat()
        return true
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
        if ((cornerRadiusPx > 0f || bottomCornerRadiusPx > 0f) && width > 0 && height > 0) {
            clipRect.set(0f, 0f, width.toFloat(), height.toFloat())
            clipPath.reset()
            clipPath.addRoundRect(
                clipRect,
                floatArrayOf(
                    cornerRadiusPx, cornerRadiusPx,
                    cornerRadiusPx, cornerRadiusPx,
                    bottomCornerRadiusPx, bottomCornerRadiusPx,
                    bottomCornerRadiusPx, bottomCornerRadiusPx
                ),
                Path.Direction.CW
            )
            val save = canvas.save()
            canvas.clipPath(clipPath)
            super.dispatchDraw(canvas)
            canvas.restoreToCount(save)
        } else {
            super.dispatchDraw(canvas)
        }
    }

    private class BackdropRenderLayer(context: Context) : View(context) {
        private var mode: GlassBackdropMode = GlassBackdropMode.CRYSTAL_BOTANICAL
        private var opacity: Float = 0.85f
        private var photoFile: File? = null
        private var revision: Long = 0L
        private var blurEnabled: Boolean = true
        private var systemBlurActive: Boolean = true

        private var cachedBitmap: Bitmap? = null
        var cachedShader: BitmapShader? = null
            private set

        private var builtW = 0
        private var builtH = 0
        private var builtMode: GlassBackdropMode? = null
        private var builtRevision = -1L

        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val liveScrimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val liveEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun updateConfig(
            nextMode: GlassBackdropMode,
            nextOpacity: Float,
            nextPhotoFile: File?,
            nextRevision: Long,
            nextBlurEnabled: Boolean,
            nextSystemBlurActive: Boolean
        ) {
            val needRebuild = nextMode != builtMode || nextRevision != builtRevision
            mode = nextMode
            opacity = nextOpacity
            photoFile = nextPhotoFile
            revision = nextRevision
            blurEnabled = nextBlurEnabled
            systemBlurActive = nextSystemBlurActive
            if (needRebuild && width > 0 && height > 0) {
                rebuildArtwork(width, height)
            }
            invalidate()
        }

        fun releaseCaches() {
            cachedShader = null
            cachedBitmap?.recycle()
            cachedBitmap = null
            builtW = 0
            builtH = 0
            builtMode = null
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
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w <= 0 || h <= 0) return

            liveScrimPaint.shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(
                    Color.rgb(12, 13, 18),
                    Color.rgb(9, 10, 14),
                    Color.rgb(7, 8, 12)
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            liveEdgePaint.shader = LinearGradient(
                0f, 0f, w.toFloat(), h * 0.22f,
                intArrayOf(Color.rgb(255, 255, 255), Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )

            if (w != builtW || h != builtH || mode != builtMode || revision != builtRevision) {
                rebuildArtwork(w, h)
            }
        }

        private fun rebuildArtwork(w: Int, h: Int) {
            if (w <= 0 || h <= 0) return
            builtW = w
            builtH = h
            builtMode = mode
            builtRevision = revision

            if (mode == GlassBackdropMode.LIVE_APP_BLUR) {
                cachedShader = null
                cachedBitmap?.recycle()
                cachedBitmap = null
                return
            }

            val bmp = cachedBitmap?.takeIf { !it.isRecycled && it.width == w && it.height == h }
                ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                    cachedBitmap?.recycle()
                    cachedBitmap = it
                }
            val c = Canvas(bmp)

            when (mode) {
                GlassBackdropMode.CUSTOM_PHOTO -> {
                    val drawn = drawCustomPhoto(c, w, h, photoFile)
                    if (!drawn) {
                        drawBotanicalArtwork(c, w.toFloat(), h.toFloat())
                    }
                }
                GlassBackdropMode.PRISM_AURORA -> drawAuroraArtwork(c, w.toFloat(), h.toFloat())
                GlassBackdropMode.CRYSTAL_BOTANICAL -> drawBotanicalArtwork(c, w.toFloat(), h.toFloat())
                GlassBackdropMode.LIVE_APP_BLUR -> Unit
            }

            // Mirror tiling ensures edge refraction on outer keys & dock rims bends real adjacent
            // petals/branches instead of smearing 1px flat border stripes.
            cachedShader = BitmapShader(bmp, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR)
        }

        private fun drawCustomPhoto(canvas: Canvas, w: Int, h: Int, file: File?): Boolean {
            if (file == null || !file.exists() || !file.canRead()) return false
            return runCatching {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
                if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return false

                var sampleSize = 1
                while ((boundsOpts.outWidth / sampleSize) > w * 2 &&
                    (boundsOpts.outHeight / sampleSize) > h * 2
                ) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val src = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return false
                try {
                    val scale = max(w.toFloat() / src.width.toFloat(), h.toFloat() / src.height.toFloat())
                    val dx = (w - src.width * scale) * 0.5f
                    val dy = (h - src.height * scale) * 0.5f
                    val matrix = Matrix().apply {
                        setScale(scale, scale)
                        postTranslate(dx, dy)
                    }
                    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    canvas.drawColor(Color.rgb(12, 14, 18))
                    canvas.drawBitmap(src, matrix, p)
                } finally {
                    src.recycle()
                }
                true
            }.getOrDefault(false)
        }

        private fun drawBotanicalArtwork(canvas: Canvas, w: Float, h: Float) {
            val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, w, h,
                    intArrayOf(
                        Color.rgb(18, 25, 31),
                        Color.rgb(34, 46, 52),
                        Color.rgb(24, 33, 38),
                        Color.rgb(12, 16, 20)
                    ),
                    floatArrayOf(0f, 0.34f, 0.72f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w, h, skyPaint)

            // Soft horizon twilight glow for depth
            val mistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w * 0.36f, h * 0.42f, max(w, h) * 0.68f,
                    intArrayOf(
                        Color.argb(120, 96, 114, 120),
                        Color.argb(54, 58, 72, 78),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w, h, mistPaint)

            val branchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = Color.rgb(10, 14, 15)
            }

            fun strokeBranch(x0: Float, y0: Float, cx: Float, cy: Float, x1: Float, y1: Float, widthPx: Float) {
                branchPaint.strokeWidth = widthPx
                val path = Path().apply {
                    moveTo(x0, y0)
                    quadTo(cx, cy, x1, y1)
                }
                canvas.drawPath(path, branchPaint)
            }

            // Organic sweeping boughs & fine twigs
            strokeBranch(-w * 0.04f, h * 0.28f, w * 0.26f, h * 0.14f, w * 0.60f, h * 0.28f, min(w, h) * 0.030f)
            strokeBranch(w * 0.22f, h * 0.18f, w * 0.33f, h * 0.48f, w * 0.50f, h * 0.88f, min(w, h) * 0.018f)
            strokeBranch(w * 1.04f, h * 0.16f, w * 0.72f, h * 0.34f, w * 0.42f, h * 0.58f, min(w, h) * 0.026f)
            strokeBranch(w * 0.68f, h * 0.36f, w * 0.84f, h * 0.66f, w * 0.98f, h * 0.94f, min(w, h) * 0.020f)
            strokeBranch(w * 0.02f, h * 0.96f, w * 0.26f, h * 0.74f, w * 0.64f, h * 0.78f, min(w, h) * 0.016f)

            val wirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.0f
                color = Color.argb(145, 14, 19, 23)
            }
            canvas.drawLine(0f, h * 0.16f, w, h * 0.04f, wirePaint)
            canvas.drawLine(0f, h * 0.44f, w, h * 0.22f, wirePaint)

            // Delicate foliage leaves
            val leafPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            val leafSpots = floatArrayOf(
                0.08f, 0.18f, 0.9f, 0.19f, 0.30f, 0.8f, 0.31f, 0.14f, 0.95f,
                0.45f, 0.26f, 0.85f, 0.58f, 0.15f, 0.9f, 0.76f, 0.22f, 1.0f,
                0.90f, 0.18f, 0.85f, 0.13f, 0.68f, 0.9f, 0.32f, 0.56f, 0.8f,
                0.52f, 0.62f, 0.9f, 0.72f, 0.54f, 0.95f, 0.89f, 0.68f, 0.9f,
                0.22f, 0.86f, 0.95f, 0.48f, 0.88f, 0.85f, 0.80f, 0.85f, 1.0f
            )
            for (i in leafSpots.indices step 3) {
                val cx = leafSpots[i] * w
                val cy = leafSpots[i + 1] * h
                val scale = leafSpots[i + 2]
                val rx = min(w, h) * 0.032f * scale
                val ry = rx * 0.36f
                leafPaint.color = if ((i / 3) % 2 == 0) Color.argb(190, 26, 48, 36) else Color.argb(175, 18, 34, 26)
                for (angle in -38..38 step 38) {
                    val rad = Math.toRadians(angle.toDouble() + (i * 17))
                    val px = cx + cos(rad).toFloat() * rx * 0.6f
                    val py = cy + sin(rad).toFloat() * rx * 0.6f
                    canvas.save()
                    canvas.translate(px, py)
                    canvas.rotate(angle.toFloat() + (i * 19f))
                    canvas.drawOval(-rx, -ry, rx, ry, leafPaint)
                    canvas.restore()
                }
            }

            // Delicate crimson-ember blossom clusters (varied sizes, soft shaded petals)
            val blossomPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            val blossoms = floatArrayOf(
                0.05f, 0.14f, 0.85f, 0.11f, 0.22f, 0.65f, 0.18f, 0.26f, 0.95f,
                0.27f, 0.12f, 0.70f, 0.36f, 0.19f, 0.80f, 0.48f, 0.28f, 0.90f,
                0.57f, 0.16f, 0.75f, 0.66f, 0.24f, 0.95f, 0.81f, 0.14f, 0.85f,
                0.92f, 0.27f, 0.90f, 0.10f, 0.48f, 0.85f, 0.22f, 0.44f, 0.70f,
                0.39f, 0.54f, 0.95f, 0.54f, 0.46f, 0.75f, 0.74f, 0.42f, 0.90f,
                0.88f, 0.52f, 0.80f, 0.08f, 0.82f, 0.90f, 0.24f, 0.74f, 0.75f,
                0.38f, 0.84f, 0.85f, 0.56f, 0.78f, 0.70f, 0.70f, 0.88f, 0.90f,
                0.86f, 0.76f, 0.95f, 0.94f, 0.88f, 0.80f
            )
            for (i in blossoms.indices step 3) {
                val fx = blossoms[i] * w
                val fy = blossoms[i + 1] * h
                val s = blossoms[i + 2]
                val r = min(w, h) * 0.025f * s
                for (pIdx in 0 until 5) {
                    val deg = pIdx * 72f + (i * 13f)
                    val rad = Math.toRadians(deg.toDouble())
                    val px = fx + cos(rad).toFloat() * r * 0.75f
                    val py = fy + sin(rad).toFloat() * r * 0.75f
                    blossomPaint.shader = RadialGradient(
                        px, py, r * 0.75f,
                        intArrayOf(
                            Color.argb(215, 210, 52, 48),
                            Color.argb(185, 138, 22, 28),
                            Color.argb(40, 88, 12, 18)
                        ),
                        floatArrayOf(0f, 0.65f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawCircle(px, py, r * 0.70f, blossomPaint)
                }
                blossomPaint.shader = null
                blossomPaint.color = Color.argb(175, 232, 178, 86)
                canvas.drawCircle(fx, fy, r * 0.22f, blossomPaint)
            }
        }

        private fun drawAuroraArtwork(canvas: Canvas, w: Float, h: Float) {
            val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, w, h,
                    intArrayOf(
                        Color.rgb(11, 14, 24),
                        Color.rgb(18, 22, 36),
                        Color.rgb(12, 16, 26)
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w, h, basePaint)

            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val orbs = arrayOf(
                floatArrayOf(0.18f, 0.25f, 0.48f) to intArrayOf(Color.argb(190, 22, 196, 232), Color.TRANSPARENT),
                floatArrayOf(0.76f, 0.28f, 0.50f) to intArrayOf(Color.argb(195, 138, 76, 255), Color.TRANSPARENT),
                floatArrayOf(0.50f, 0.78f, 0.52f) to intArrayOf(Color.argb(180, 242, 74, 128), Color.TRANSPARENT),
                floatArrayOf(0.88f, 0.82f, 0.42f) to intArrayOf(Color.argb(165, 56, 217, 169), Color.TRANSPARENT)
            )
            orbs.forEach { (geom, colors) ->
                val cx = geom[0] * w
                val cy = geom[1] * h
                val r = geom[2] * max(w, h)
                glowPaint.shader = RadialGradient(cx, cy, r, colors, floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, w, h, glowPaint)
            }

            // Crisp diagonal prism ribbons & specular sparks so refracted key rims shimmer clearly
            val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            ribbonPaint.strokeWidth = min(w, h) * 0.042f
            ribbonPaint.shader = LinearGradient(
                0f, h * 0.75f, w, h * 0.15f,
                intArrayOf(Color.argb(180, 64, 224, 208), Color.argb(210, 175, 122, 255), Color.argb(190, 255, 118, 168)),
                null,
                Shader.TileMode.CLAMP
            )
            val path1 = Path().apply {
                moveTo(-w * 0.05f, h * 0.72f)
                cubicTo(w * 0.28f, h * 0.30f, w * 0.68f, h * 0.76f, w * 1.05f, h * 0.22f)
            }
            canvas.drawPath(path1, ribbonPaint)

            ribbonPaint.strokeWidth = min(w, h) * 0.024f
            ribbonPaint.shader = LinearGradient(
                0f, h * 0.20f, w, h * 0.85f,
                intArrayOf(Color.argb(150, 255, 196, 120), Color.argb(195, 120, 228, 255)),
                null,
                Shader.TileMode.CLAMP
            )
            val path2 = Path().apply {
                moveTo(-w * 0.05f, h * 0.24f)
                cubicTo(w * 0.35f, h * 0.64f, w * 0.65f, h * 0.16f, w * 1.05f, h * 0.78f)
            }
            canvas.drawPath(path2, ribbonPaint)

            val bokehPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            val sparks = floatArrayOf(
                0.10f, 0.18f, 12f, 0.27f, 0.64f, 16f, 0.44f, 0.34f, 14f,
                0.62f, 0.22f, 18f, 0.79f, 0.54f, 15f, 0.91f, 0.36f, 13f,
                0.16f, 0.86f, 14f, 0.55f, 0.82f, 17f, 0.84f, 0.88f, 15f
            )
            for (i in sparks.indices step 3) {
                bokehPaint.color = Color.argb(155, 255, 255, 255)
                canvas.drawCircle(sparks[i] * w, sparks[i + 1] * h, sparks[i + 2], bokehPaint)
                bokehPaint.color = Color.argb(55, 255, 255, 255)
                canvas.drawCircle(sparks[i] * w, sparks[i + 1] * h, sparks[i + 2] * 2.2f, bokehPaint)
            }
        }

        override fun onDraw(canvas: Canvas) {
            if (width <= 0 || height <= 0) return
            val frostedFallback = blurEnabled && !systemBlurActive
            if (mode == GlassBackdropMode.LIVE_APP_BLUR || cachedBitmap == null) {
                val userScrimAlpha = (opacity.coerceIn(0f, 1f) * 205f).toInt().coerceIn(0, 205)
                val scrimAlpha = if (frostedFallback) maxOf(userScrimAlpha, 234) else userScrimAlpha
                if (scrimAlpha > 0) {
                    liveScrimPaint.alpha = scrimAlpha
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), liveScrimPaint)
                }
                liveEdgePaint.alpha = (10 + opacity.coerceIn(0f, 1f) * 18f).toInt()
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), liveEdgePaint)
                return
            }
            val bmp = cachedBitmap ?: return
            if (!bmp.isRecycled) {
                val alphaInt = (opacity.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
                if (frostedFallback && alphaInt < 234) {
                    liveScrimPaint.alpha = 234
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), liveScrimPaint)
                }
                if (alphaInt > 0) {
                    bitmapPaint.alpha = alphaInt
                    canvas.drawBitmap(bmp, 0f, 0f, bitmapPaint)
                }
            }
        }
    }

    companion object {
        const val CUSTOM_PHOTO_FILENAME = "liquid_glass_backdrop.jpg"
    }
}

/**
 * Convenience helper attaching a [LiquidGlassBackdropCanvas] to any view whose background is a
 * [LiquidGlassKeyDrawable], enabling real-time AGSL pixel bending on API 33+.
 */
fun View.bindGlassOptics(backdrop: LiquidGlassBackdropCanvas?) {
    val bg = background
    if (bg is LiquidGlassKeyDrawable) {
        bg.attachBackdrop(this, backdrop)
    }
}

/**
 * Wraps a foreground card or capsule with a live [VitroGlassView] (`itshedimisawi/vitro` optics)
 * lens on Android 13+ (API 33+) when [KeyboardThemePalette.isGlassTheme] is active and [sourceGroup] is provided.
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
        refractionHeightDp: Float = 11f,
        refractionOffsetDp: Float = 22f,
        blurRadius: Float = 2.2f,
        dispersion: Float = 0.035f,
        tintAlpha: Float = 0.08f,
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
        val glassBlurOn = (sourceGroup as? LiquidGlassBackdropCanvas)?.isBlurEnabled() ?: true
        val effectiveBlurDp = if (glassBlurOn) blurRadius.coerceIn(0f, 8f) else 0f
        val preset = VitroGlass.HeroCapsule.copy(
            blurRadiusDp = effectiveBlurDp,
            refractionHeightDp = refractionHeightDp.coerceIn(4f, 24f),
            refractionAmountDp = refractionOffsetDp.coerceIn(8f, 38f),
            dispersion = dispersion.coerceIn(0f, 0.12f),
            tintAlpha = tintAlpha.coerceIn(0f, 0.5f),
            isInteractive = touchGlow
        )
        val glassView = buildGlassView(
            context = context,
            sourceGroup = sourceGroup,
            topCornerPx = cornerPx,
            bottomCornerPx = cornerPx,
            preset = preset,
            touchGlow = touchGlow
        )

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
        }
    }

    fun applyGlassCardHost(
        host: FrameLayout,
        sourceGroup: ViewGroup?,
        palette: KeyboardThemePalette,
        cornerRadiusDp: Float,
        bottomCornerRadiusDp: Float = cornerRadiusDp,
        refractionHeightDp: Float = 16f,
        refractionOffsetDp: Float = 28f,
        blurRadius: Float = 2.5f,
        dispersion: Float = 0.04f,
        tintAlpha: Float = 0.08f,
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
        val bottomCornerPx = dpPx(bottomCornerRadiusDp)
        val glassBackdrop = sourceGroup as? LiquidGlassBackdropCanvas
        val glassBlurOn = glassBackdrop?.isBlurEnabled() ?: true
        val frostedFallback = glassBlurOn && (glassBackdrop?.isSystemBlurActive() == false)
        val effectiveBlurDp = when {
            !glassBlurOn -> 0f
            frostedFallback -> maxOf(blurRadius, 4.5f).coerceIn(0f, 8f)
            else -> blurRadius.coerceIn(0f, 8f)
        }
        val effectiveTintAlpha = if (frostedFallback) maxOf(tintAlpha, 0.14f) else tintAlpha
        val preset = VitroGlass.Dock.copy(
            blurRadiusDp = effectiveBlurDp,
            refractionHeightDp = refractionHeightDp.coerceIn(6f, 28f),
            refractionAmountDp = refractionOffsetDp.coerceIn(10f, 40f),
            dispersion = dispersion.coerceIn(0f, 0.12f),
            tintAlpha = effectiveTintAlpha.coerceIn(0f, 0.5f)
        )

        oldRim?.let { host.removeView(it) }

        if (oldGlass is VitroGlassView) {
            oldGlass.apply {
                setCornerRadii(cornerPx, bottomCornerPx)
                setGlass(preset)
                bind(sourceGroup)
            }
            return
        }

        oldGlass?.let { host.removeView(it) }

        val glassView = buildGlassView(
            context = host.context,
            sourceGroup = sourceGroup,
            topCornerPx = cornerPx,
            bottomCornerPx = bottomCornerPx,
            preset = preset,
            touchGlow = false
        ).apply { tag = TAG_GLASS }

        host.addView(
            glassView,
            insertGlassAtIndex.coerceIn(0, host.childCount),
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
    }

    private fun buildGlassView(
        context: Context,
        sourceGroup: ViewGroup,
        topCornerPx: Float,
        bottomCornerPx: Float = topCornerPx,
        preset: VitroGlass,
        touchGlow: Boolean
    ): VitroGlassView =
        VitroGlassView(context, preset).apply {
            setCornerRadii(topCornerPx, bottomCornerPx)
            setTouchEffectEnabled(touchGlow)
            bind(sourceGroup)
        }
}
