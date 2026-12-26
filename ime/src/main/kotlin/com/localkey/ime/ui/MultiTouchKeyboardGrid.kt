package com.localkey.ime.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.localkey.ime.R
import com.localkey.ime.layout.AdaptiveHitboxTracker
import com.localkey.ime.layout.EnterAction
import com.localkey.ime.layout.GesturePathDecoder
import com.localkey.ime.layout.KeyRole
import com.localkey.ime.layout.KeyRowSpec
import com.localkey.ime.layout.KeySpec
import com.localkey.ime.layout.KeyboardInputController
import com.localkey.ime.layout.ShiftState
import com.localkey.storage.ime.KeyboardHeightPreset
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * Multi-touch keyboard grid supporting simultaneous two-thumb roll-over typing,
 * chorded Shift + key presses, spacebar horizontal cursor swipe, backspace hold/word-swipe,
 * and in-place Shift label updates without destroying child Views mid-touch.
 */
@SuppressLint("ViewConstructor")
class MultiTouchKeyboardGrid(
    context: Context,
    private val rows: List<KeyRowSpec>,
    private val isQwerty: Boolean,
    private val controller: KeyboardInputController,
    private val palette: KeyboardThemePalette,
    private val enterAction: EnterAction,
    private val keyTypeface: Typeface,
    private val callbacks: KeyboardCallbacks,
    private val compactHeight: Boolean = false,
    private val heightPreset: KeyboardHeightPreset = KeyboardHeightPreset.TALL,
    private val adaptiveTracker: AdaptiveHitboxTracker? = null,
    private val onCharTapPoint: ((Char, Float, Float) -> Unit)? = null,
    private val onSwipeCompleted: ((List<GesturePathDecoder.PathPoint>, Map<Char, Pair<Float, Float>>, Float) -> Unit)? = null,
    private val onShowKeyPreview: (anchor: View, glyph: String) -> Unit,
    private val onDismissKeyPreview: () -> Unit,
    private val onShowAlternates: (anchor: View, alternates: List<String>) -> Unit,
    private val onDismissAlternates: () -> Unit,
    private val glassBackdrop: LiquidGlassBackdropCanvas? = null
) : LinearLayout(context) {

    private data class KeyHolder(
        val spec: KeySpec,
        val rowView: LinearLayout,
        val container: FrameLayout,
        val labelView: TextView?,
        val iconView: ImageView?,
        val isNumberRow: Boolean
    )

    private data class PointerSession(
        val pointerId: Int,
        val startX: Float,
        val startY: Float,
        var lastX: Float,
        var lastY: Float,
        var currentKey: KeyHolder,
        var longPressTriggered: Boolean = false,
        var swipedOrDragged: Boolean = false,
        var repeatStarted: Boolean = false,
        var chordedShiftUsed: Boolean = false,
        var alreadyCommitted: Boolean = false,
        var isGliding: Boolean = false,
        var pendingRunnable: Runnable? = null
    )

    private val handler = Handler(Looper.getMainLooper())
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val keyHolders = mutableListOf<KeyHolder>()
    private val rowViews = mutableListOf<LinearLayout>()
    private var cachedKeyBounds: List<AdaptiveHitboxTracker.KeyBounds>? = null
    private val activePointers = LinkedHashMap<Int, PointerSession>()
    private val tempRect = Rect()
    private val activeGlidePoints = ArrayList<GesturePathDecoder.PathPoint>(64)
    private val fadeGlidePoints = ArrayList<GesturePathDecoder.PathPoint>(64)
    private var fadeAlphaMultiplier = 0f
    private var trailFadeRunnable: Runnable? = null
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    init {
        orientation = VERTICAL
        isMotionEventSplittingEnabled = true
        setWillNotDraw(false)
        buildRows()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (changed) {
            cachedKeyBounds = null
        }
    }

    override fun onDetachedFromWindow() {
        clearAllPointers()
        super.onDetachedFromWindow()
    }

    private fun charTextSizeSp(upper: Boolean, isNumberRow: Boolean): Float {
        val scale = if (compactHeight) 0.94f else heightPreset.fontScale
        return when {
            isNumberRow -> 19.5f * scale
            upper -> 23f * scale
            else -> 26.5f * scale
        }
    }

    fun syncShiftVisuals() {
        if (!isQwerty) return
        val upper = controller.shiftState.isUpper() || isChordedShiftHeld()
        keyHolders.forEach { holder ->
            when (holder.spec.role) {
                KeyRole.CHAR -> {
                    holder.labelView?.text = if (upper) holder.spec.label.uppercase() else holder.spec.label
                    if (!holder.isNumberRow) {
                        holder.labelView?.setTextSize(
                            TypedValue.COMPLEX_UNIT_SP,
                            charTextSizeSp(upper = upper, isNumberRow = false)
                        )
                    }
                }
                KeyRole.SHIFT -> {
                    applyShiftKeyAppearance(holder)
                }
                else -> {}
            }
        }
    }

    private fun applyShiftKeyAppearance(holder: KeyHolder) {
        val chorded = isChordedShiftHeld()
        val state = controller.shiftState
        val iconRes = when {
            state == ShiftState.CAPS_LOCK && !chorded -> R.drawable.ic_shift_locked
            state == ShiftState.SINGLE || chorded -> R.drawable.ic_shift_active
            else -> R.drawable.ic_shift
        }
        val isCapsLock = state == ShiftState.CAPS_LOCK && !chorded
        val isSingleUpper = (state == ShiftState.SINGLE || chorded) && !isCapsLock
        holder.iconView?.setImageResource(iconRes)
        holder.iconView?.setColorFilter(
            when {
                isCapsLock -> palette.accentOnColor
                isSingleUpper -> palette.accentHighlight
                else -> palette.textColor
            }
        )
        holder.iconView?.alpha = if (state == ShiftState.OFF && !chorded) 0.8f else 1.0f
        holder.container.background = palette.keyDrawable(
            isModifier = true,
            isAccent = isCapsLock,
            radiusPx = dp(if (palette.isGlassTheme) 16 else 6).toFloat(),
            lipPx = dp(1),
            pillCorners = palette.isGlassTheme
        )
        holder.container.bindGlassOptics(glassBackdrop)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_POINTER_DOWN -> {
                val index = event.actionIndex
                val pointerId = event.getPointerId(index)
                val x = event.getX(index)
                val y = event.getY(index)
                val hit = findKeyAt(x, y) ?: return true
                handlePointerDown(pointerId, x, y, hit)
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val pointerId = event.getPointerId(i)
                    val session = activePointers[pointerId] ?: continue
                    handlePointerMove(session, event.getX(i), event.getY(i))
                }
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_POINTER_UP -> {
                val index = event.actionIndex
                val pointerId = event.getPointerId(index)
                handlePointerUp(pointerId)
            }
            MotionEvent.ACTION_CANCEL -> {
                clearAllPointers()
            }
        }
        return true
    }

    private fun handlePointerDown(pointerId: Int, x: Float, y: Float, hit: KeyHolder) {
        onDismissAlternates()
        val wasEmpty = activePointers.isEmpty()
        flushPendingCharPointersOnRollover(incomingKey = hit.spec)
        hit.container.isPressed = true
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)

        if (wasEmpty && isQwerty && onSwipeCompleted != null && hit.spec.role == KeyRole.CHAR && !hit.isNumberRow) {
            trailFadeRunnable?.let { handler.removeCallbacks(it) }
            fadeGlidePoints.clear()
            fadeAlphaMultiplier = 0f
            activeGlidePoints.clear()
            activeGlidePoints.add(GesturePathDecoder.PathPoint(x, y, System.currentTimeMillis()))
        } else if (!wasEmpty && activePointers.values.none { it.isGliding }) {
            activeGlidePoints.clear()
        }

        val session = PointerSession(
            pointerId = pointerId,
            startX = x,
            startY = y,
            lastX = x,
            lastY = y,
            currentKey = hit
        )
        activePointers[pointerId] = session

        when (hit.spec.role) {
            KeyRole.CHAR -> {
                onShowKeyPreview(hit.container, resolvedCharLabel(hit.spec))
                if (hit.spec.alternates.isNotEmpty()) {
                    val runnable = Runnable {
                        session.longPressTriggered = true
                        onDismissKeyPreview()
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        onShowAlternates(hit.container, hit.spec.alternates)
                    }
                    session.pendingRunnable = runnable
                    handler.postDelayed(runnable, 320L)
                }
            }
            KeyRole.PERIOD -> {
                if (hit.spec.alternates.isNotEmpty()) {
                    val runnable = Runnable {
                        session.longPressTriggered = true
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        onShowAlternates(hit.container, hit.spec.alternates)
                    }
                    session.pendingRunnable = runnable
                    handler.postDelayed(runnable, 320L)
                }
            }
            KeyRole.SPACE -> {
                controller.resetCursorSwipe()
            }
            KeyRole.DELETE -> {
                val repeatRunnable = object : Runnable {
                    override fun run() {
                        if (!session.swipedOrDragged && activePointers.containsKey(pointerId)) {
                            session.repeatStarted = true
                            callbacks.onBackspace()
                            handler.postDelayed(this, 55L)
                        }
                    }
                }
                session.pendingRunnable = repeatRunnable
                handler.postDelayed(repeatRunnable, 360L)
            }
            KeyRole.SHIFT -> {
                syncShiftVisuals()
            }
            else -> {}
        }
    }

    private fun handlePointerMove(session: PointerSession, x: Float, y: Float) {
        when (session.currentKey.spec.role) {
            KeyRole.SPACE -> {
                val dx = x - session.lastX
                val spaceSwipeThreshold = maxOf(touchSlop * 2.2f, dp(22).toFloat())
                if (!session.swipedOrDragged && abs(x - session.startX) > spaceSwipeThreshold) {
                    session.swipedOrDragged = true
                }
                if (session.swipedOrDragged) {
                    val steps = controller.accumulateCursorSteps(dx, dp(12).toFloat())
                    if (steps != 0) callbacks.onMoveCursor(steps)
                }
                session.lastX = x
            }
            KeyRole.DELETE -> {
                if (!session.swipedOrDragged && (session.startX - x) > dp(34)) {
                    session.swipedOrDragged = true
                    session.pendingRunnable?.let { handler.removeCallbacks(it) }
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    callbacks.onBackspaceWord()
                }
            }
            KeyRole.CHAR -> {
                if (session.longPressTriggered) return
                session.lastX = x
                session.lastY = y
                val nowMs = System.currentTimeMillis()
                val distFromStart = hypot(x - session.startX, y - session.startY)

                if (!session.isGliding && isQwerty && onSwipeCompleted != null &&
                    !session.currentKey.isNumberRow && activePointers.size == 1
                ) {
                    val lastPt = activeGlidePoints.lastOrNull()
                    if (lastPt == null || hypot(x - lastPt.x, y - lastPt.y) >= dp(5)) {
                        activeGlidePoints.add(GesturePathDecoder.PathPoint(x, y, nowMs))
                    }
                    val glideThreshold = max(touchSlop * 2.0f, dp(22).toFloat())
                    val movedHit = if (distFromStart > dp(16)) findKeyAt(x, y) else null
                    val crossedToOtherChar = movedHit != null &&
                        movedHit !== session.currentKey &&
                        movedHit.spec.role == KeyRole.CHAR &&
                        !movedHit.isNumberRow
                    if (distFromStart > glideThreshold && (crossedToOtherChar || distFromStart > dp(34))) {
                        session.isGliding = true
                        session.pendingRunnable?.let { handler.removeCallbacks(it) }
                        session.pendingRunnable = null
                        session.currentKey.container.isPressed = false
                        onDismissKeyPreview()
                        invalidate()
                        return
                    }
                }

                if (session.isGliding) {
                    val lastPt = activeGlidePoints.lastOrNull()
                    if (lastPt == null || hypot(x - lastPt.x, y - lastPt.y) >= dp(4)) {
                        activeGlidePoints.add(GesturePathDecoder.PathPoint(x, y, nowMs))
                        invalidate()
                    }
                    return
                }

                val dragThreshold = max(touchSlop * 1.4f, dp(18).toFloat())
                if (distFromStart <= dragThreshold) return
                val movedHit = findKeyAt(x, y)
                if (movedHit != null && movedHit !== session.currentKey && movedHit.spec.role == KeyRole.CHAR) {
                    session.pendingRunnable?.let { handler.removeCallbacks(it) }
                    session.currentKey.container.isPressed = false
                    session.currentKey = movedHit
                    movedHit.container.isPressed = true
                    onShowKeyPreview(movedHit.container, resolvedCharLabel(movedHit.spec))
                }
            }
            else -> {}
        }
    }

    private fun handlePointerUp(pointerId: Int) {
        val session = activePointers.remove(pointerId) ?: return
        session.pendingRunnable?.let { handler.removeCallbacks(it) }
        session.currentKey.container.isPressed = false
        onDismissKeyPreview()

        val key = session.currentKey.spec
        when (key.role) {
            KeyRole.SPACE -> {
                if (!session.swipedOrDragged) callbacks.onSpaceTap()
                controller.resetCursorSwipe()
            }
            KeyRole.DELETE -> {
                if (!session.swipedOrDragged && !session.repeatStarted) {
                    callbacks.onBackspace()
                }
            }
            KeyRole.SHIFT -> {
                if (!session.chordedShiftUsed) {
                    callbacks.onShiftTap()
                } else {
                    syncShiftVisuals()
                }
            }
            else -> {
                if (session.isGliding) {
                    val lastPt = activeGlidePoints.lastOrNull()
                    if (lastPt == null || hypot(session.lastX - lastPt.x, session.lastY - lastPt.y) >= dp(3)) {
                        activeGlidePoints.add(GesturePathDecoder.PathPoint(session.lastX, session.lastY, System.currentTimeMillis()))
                    }
                    val pointsSnapshot = activeGlidePoints.toList()
                    startSwipeTrailFade(pointsSnapshot)
                    activeGlidePoints.clear()
                    val (centers, avgKeyWidthPx) = collectQwertyCharCenters()
                    if (pointsSnapshot.size >= 2 && centers.isNotEmpty()) {
                        onSwipeCompleted?.invoke(pointsSnapshot, centers, avgKeyWidthPx)
                    }
                } else if (!session.longPressTriggered && !session.alreadyCommitted) {
                    activeGlidePoints.clear()
                    markAnyHeldShiftAsUsed()
                    dispatchKeyAction(key, session.lastX, session.lastY)
                }
            }
        }
    }

    /**
     * When fast two-thumb typing overlaps (Finger 2 presses a key while Finger 1 is still
     * holding a letter/punctuation key), commit Finger 1 in exact press order so "th"
     * never reverses to "ht" and holding one key never blocks the second thumb.
     */
    private fun flushPendingCharPointersOnRollover(incomingKey: KeySpec) {
        if (incomingKey.role == KeyRole.SHIFT) return
        activePointers.values.forEach { prev ->
            val role = prev.currentKey.spec.role
            val isTextKey = role == KeyRole.CHAR || role == KeyRole.COMMA || role == KeyRole.PERIOD
            if (isTextKey && !prev.alreadyCommitted && !prev.longPressTriggered) {
                prev.pendingRunnable?.let { handler.removeCallbacks(it) }
                prev.pendingRunnable = null
                prev.alreadyCommitted = true
                prev.currentKey.container.isPressed = false
                markAnyHeldShiftAsUsed()
                dispatchKeyAction(prev.currentKey.spec, prev.lastX, prev.lastY)
            }
        }
    }

    private fun dispatchKeyAction(key: KeySpec, tapX: Float = 0f, tapY: Float = 0f) {
        when (key.role) {
            KeyRole.CHAR -> {
                val committed = resolvedCharLabel(key)
                committed.firstOrNull()?.let { onCharTapPoint?.invoke(it, tapX, tapY) }
                callbacks.onCommitChar(committed)
            }
            KeyRole.COMMA, KeyRole.PERIOD -> callbacks.onCommitChar(key.label)
            KeyRole.SHIFT -> callbacks.onShiftTap()
            KeyRole.MODE_SYMBOLS -> callbacks.onSwitchPage(com.localkey.ime.layout.KeyboardPage.SYMBOLS_1)
            KeyRole.MODE_SYMBOLS_ALT -> callbacks.onSwitchPage(com.localkey.ime.layout.KeyboardPage.SYMBOLS_2)
            KeyRole.MODE_ABC -> callbacks.onSwitchPage(com.localkey.ime.layout.KeyboardPage.QWERTY)
            KeyRole.MODE_EMOJI -> callbacks.onSwitchPage(com.localkey.ime.layout.KeyboardPage.EMOJI)
            KeyRole.ENTER -> callbacks.onEnter()
            KeyRole.SPACE -> callbacks.onSpaceTap()
            KeyRole.DELETE -> callbacks.onBackspace()
        }
    }

    private fun resolvedCharLabel(key: KeySpec): String {
        if (!isQwerty || key.role != KeyRole.CHAR) return key.label
        val upper = controller.shiftState.isUpper() || isChordedShiftHeld()
        return if (upper) key.label.uppercase() else key.label
    }

    private fun isChordedShiftHeld(): Boolean =
        activePointers.values.any { it.currentKey.spec.role == KeyRole.SHIFT }

    private fun markAnyHeldShiftAsUsed() {
        activePointers.values.forEach { session ->
            if (session.currentKey.spec.role == KeyRole.SHIFT) {
                session.chordedShiftUsed = true
            }
        }
    }

    private fun clearAllPointers() {
        activePointers.values.forEach { session ->
            session.pendingRunnable?.let { handler.removeCallbacks(it) }
            session.currentKey.container.isPressed = false
        }
        activePointers.clear()
        activeGlidePoints.clear()
        fadeGlidePoints.clear()
        trailFadeRunnable?.let { handler.removeCallbacks(it) }
        fadeAlphaMultiplier = 0f
        invalidate()
        onDismissKeyPreview()
        onDismissAlternates()
    }

    private fun startSwipeTrailFade(points: List<GesturePathDecoder.PathPoint>) {
        trailFadeRunnable?.let { handler.removeCallbacks(it) }
        fadeGlidePoints.clear()
        fadeGlidePoints.addAll(points)
        fadeAlphaMultiplier = 1.0f
        invalidate()
        val stepper = object : Runnable {
            override fun run() {
                fadeAlphaMultiplier -= 0.16f
                if (fadeAlphaMultiplier <= 0.02f) {
                    fadeAlphaMultiplier = 0f
                    fadeGlidePoints.clear()
                    invalidate()
                } else {
                    invalidate()
                    handler.postDelayed(this, 20L)
                }
            }
        }
        trailFadeRunnable = stepper
        handler.postDelayed(stepper, 35L)
    }

    private fun collectQwertyCharCenters(): Pair<Map<Char, Pair<Float, Float>>, Float> {
        val bounds = getOrBuildKeyBounds()
        val centers = LinkedHashMap<Char, Pair<Float, Float>>(26)
        var widthSum = 0f
        var widthCount = 0
        for (b in bounds) {
            if (b.role == KeyRole.CHAR && b.id.length == 1 && b.id[0] in 'a'..'z') {
                centers[b.id[0]] = b.centerX to b.centerY
                widthSum += b.width
                widthCount++
            }
        }
        val avgWidth = if (widthCount > 0) widthSum / widthCount else dp(36).toFloat()
        return centers to avgWidth
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        when {
            activeGlidePoints.size >= 2 -> drawTrail(canvas, activeGlidePoints, 1.0f)
            fadeGlidePoints.size >= 2 && fadeAlphaMultiplier > 0f -> drawTrail(canvas, fadeGlidePoints, fadeAlphaMultiplier)
        }
    }

    private fun drawTrail(canvas: Canvas, points: List<GesturePathDecoder.PathPoint>, alphaScale: Float) {
        val count = points.size
        if (count < 2) return
        val maxStrokePx = dpF(7f).toFloat()
        val minStrokePx = dpF(2.2f).toFloat()
        val baseColor = palette.accentHighlight
        val startIdx = max(0, count - 32)
        val span = (count - 1 - startIdx).coerceAtLeast(1)

        for (i in (startIdx + 1) until count) {
            val p0 = points[i - 1]
            val p1 = points[i]
            val t = (i - startIdx).toFloat() / span
            val alpha = ((0.14f + 0.72f * t) * alphaScale * 255f).toInt().coerceIn(0, 255)
            trailPaint.color = ColorUtils.setAlphaComponent(baseColor, alpha)
            trailPaint.strokeWidth = minStrokePx + (maxStrokePx - minStrokePx) * t
            canvas.drawLine(p0.x, p0.y, p1.x, p1.y, trailPaint)
        }
    }

    fun computeDeltaFromKeyCenterDp(intendedChar: Char, tapX: Float, tapY: Float): Pair<Float, Float>? {
        val target = keyHolders.firstOrNull {
            it.spec.role == KeyRole.CHAR && it.spec.label.equals(intendedChar.toString(), ignoreCase = true)
        } ?: return null
        val cx = target.rowView.left + (target.container.left + target.container.right) * 0.5f
        val cy = (target.rowView.top + target.rowView.bottom) * 0.5f
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        return ((tapX - cx) / density) to ((tapY - cy) / density)
    }

    private fun getOrBuildKeyBounds(): List<AdaptiveHitboxTracker.KeyBounds> {
        cachedKeyBounds?.let { return it }
        val built = keyHolders.mapIndexed { idx, holder ->
            val rIdx = rowViews.indexOf(holder.rowView).coerceAtLeast(0)
            AdaptiveHitboxTracker.KeyBounds(
                index = idx,
                id = holder.spec.id,
                role = holder.spec.role,
                rowIndex = rIdx,
                totalRows = rowViews.size,
                left = (holder.rowView.left + holder.container.left).toFloat(),
                top = (holder.rowView.top + holder.container.top).toFloat(),
                right = (holder.rowView.left + holder.container.right).toFloat(),
                bottom = (holder.rowView.top + holder.container.bottom).toFloat()
            )
        }
        if (built.isNotEmpty() && rowViews.firstOrNull()?.height ?: 0 > 0) {
            cachedKeyBounds = built
        }
        return built
    }

    private fun findKeyAt(x: Float, y: Float): KeyHolder? {
        if (adaptiveTracker != null && keyHolders.isNotEmpty()) {
            val idx = adaptiveTracker.resolveKeyIndex(
                x = x,
                y = y,
                keys = getOrBuildKeyBounds(),
                density = resources.displayMetrics.density,
                applyAdaptiveBias = isQwerty
            )
            if (idx != null && idx in keyHolders.indices) {
                return keyHolders[idx]
            }
        }

        val ix = x.toInt()
        val iy = y.toInt()
        for (holder in keyHolders) {
            val left = holder.rowView.left + holder.container.left
            val top = holder.rowView.top + holder.container.top
            val right = holder.rowView.left + holder.container.right
            val bottom = holder.rowView.top + holder.container.bottom
            tempRect.set(left, top, right, bottom)
            if (tempRect.contains(ix, iy)) return holder
        }

        // Forgiving nearest-key fallback for gaps between keys
        var best: KeyHolder? = null
        var bestDistSq = Float.MAX_VALUE
        for (holder in keyHolders) {
            val rowTop = holder.rowView.top
            val rowBottom = holder.rowView.bottom
            if (iy < rowTop - dp(6) || iy > rowBottom + dp(6)) continue
            val cx = holder.rowView.left + (holder.container.left + holder.container.right) * 0.5f
            val cy = (rowTop + rowBottom) * 0.5f
            val dx = x - cx
            val dy = y - cy
            val distSq = dx * dx + dy * dy
            if (distSq < bestDistSq) {
                bestDistSq = distSq
                best = holder
            }
        }
        return best
    }

    private fun buildRows() {
        cachedKeyBounds = null
        val keyHeightDp = when {
            compactHeight && rows.size >= 5 -> 33
            compactHeight -> 37
            rows.size >= 5 -> heightPreset.keyHeightDp
            else -> heightPreset.keyHeightDp + 3
        }
        val rowPadPx = dpF(if (compactHeight) 3f else if (palette.isGlassTheme) 4.8f else 4.5f)
        val keySideMarginPx = dpF(if (compactHeight) 2.25f else if (palette.isGlassTheme) 3.1f else 2.75f).coerceAtLeast(1)

        rows.forEachIndexed { rowIndex, rowSpec ->
            val rowLayout = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, rowPadPx, 0, rowPadPx)
            }
            if (rowSpec.horizontalInsetWeight > 0f) {
                rowLayout.addView(Space(context), LayoutParams(0, 1, rowSpec.horizontalInsetWeight))
            }

            val isNumberRow = rows.size >= 5 && rowIndex == 0
            val heightDp = when {
                isNumberRow && compactHeight -> 29
                isNumberRow -> heightPreset.numberRowHeightDp
                else -> keyHeightDp
            }
            val addShiftDelGap = rowSpec.keys.size == 9 &&
                rowSpec.keys.first().role == KeyRole.SHIFT &&
                rowSpec.keys.last().role == KeyRole.DELETE

            rowSpec.keys.forEachIndexed { keyIdx, key ->
                if (addShiftDelGap && keyIdx == rowSpec.keys.lastIndex) {
                    rowLayout.addView(Space(context), LayoutParams(0, 1, 0.22f))
                }
                val holder = buildKeyHolder(rowLayout, key, isNumberRow)
                keyHolders.add(holder)
                rowLayout.addView(
                    holder.container,
                    LayoutParams(0, dp(heightDp), key.weight).apply {
                        setMargins(keySideMarginPx, 0, keySideMarginPx, 0)
                    }
                )
                if (addShiftDelGap && keyIdx == 0) {
                    rowLayout.addView(Space(context), LayoutParams(0, 1, 0.22f))
                }
            }

            if (rowSpec.horizontalInsetWeight > 0f) {
                rowLayout.addView(Space(context), LayoutParams(0, 1, rowSpec.horizontalInsetWeight))
            }
            rowViews.add(rowLayout)
            addView(rowLayout)
        }
    }

    private fun buildKeyHolder(
        rowLayout: LinearLayout,
        key: KeySpec,
        isNumberRow: Boolean
    ): KeyHolder {
        val container = FrameLayout(context)
        val isModifier = key.role != KeyRole.CHAR && key.role != KeyRole.SPACE &&
            key.role != KeyRole.COMMA && key.role != KeyRole.PERIOD
        val isEnter = key.role == KeyRole.ENTER

        container.background = palette.keyDrawable(
            isModifier = isModifier,
            isAccent = isEnter || (key.role == KeyRole.SHIFT && controller.shiftState == ShiftState.CAPS_LOCK),
            radiusPx = dp(if (palette.isGlassTheme) 16 else 6).toFloat(),
            lipPx = dp(1),
            pillCorners = isEnter || (palette.isGlassTheme && (isModifier || key.role == KeyRole.SPACE))
        )
        container.bindGlassOptics(glassBackdrop)

        val iconRes = when (key.role) {
            KeyRole.SHIFT -> if (controller.shiftState == ShiftState.CAPS_LOCK) R.drawable.ic_shift_locked else R.drawable.ic_shift
            KeyRole.DELETE -> R.drawable.ic_backspace
            KeyRole.MODE_EMOJI -> R.drawable.ic_emoji
            KeyRole.ENTER -> when (enterAction) {
                EnterAction.SEND -> R.drawable.ic_enter_send
                EnterAction.SEARCH -> R.drawable.ic_search
                EnterAction.DONE -> R.drawable.ic_enter_done
                EnterAction.NEXT -> R.drawable.ic_enter_next
                EnterAction.RETURN -> R.drawable.ic_enter_return
            }
            else -> null
        }

        var labelView: TextView? = null
        var iconView: ImageView? = null

        if (iconRes != null) {
            val icon = ImageView(context).apply {
                setImageResource(iconRes)
                setColorFilter(if (isEnter) palette.accentOnColor else palette.textColor)
                scaleType = ImageView.ScaleType.CENTER_INSIDE
            }
            iconView = icon
            container.addView(icon, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
        } else {
            val tv = TextView(context).apply {
                text = if (isQwerty && key.role == KeyRole.CHAR && controller.shiftState.isUpper()) {
                    key.label.uppercase()
                } else {
                    key.label
                }
                setTextColor(if (key.role == KeyRole.SPACE) palette.mutedTextColor else palette.textColor)
                typeface = keyTypeface
                includeFontPadding = false
                letterSpacing = 0f
                gravity = Gravity.CENTER
                val sp = when {
                    key.role == KeyRole.SPACE -> 13f
                    isModifier -> 15f
                    else -> charTextSizeSp(upper = controller.shiftState.isUpper(), isNumberRow = isNumberRow)
                }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
                if (palette.isGlassTheme) {
                    val shadowColor = if (palette.whiteBgContrast) 0xA8000000.toInt() else 0x55000000
                    setShadowLayer(dpF(2.2f).toFloat(), 0f, dpF(0.8f).toFloat(), shadowColor)
                }
            }
            labelView = tv
            container.addView(
                tv,
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            )
        }

        if (key.hint != null) {
            val hintView = TextView(context).apply {
                text = key.hint
                typeface = keyTypeface
                includeFontPadding = false
                setTextColor(palette.mutedTextColor)
                alpha = if (palette.isGlassTheme && palette.whiteBgContrast) 0.88f else 0.68f
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                setPadding(0, dp(2), dp(4), 0)
                if (palette.isGlassTheme) {
                    val shadowColor = if (palette.whiteBgContrast) 0x96000000.toInt() else 0x48000000
                    setShadowLayer(dpF(1.5f).toFloat(), 0f, dpF(0.5f).toFloat(), shadowColor)
                }
            }
            container.addView(
                hintView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.END
                )
            )
        }

        val holder = KeyHolder(
            spec = key,
            rowView = rowLayout,
            container = container,
            labelView = labelView,
            iconView = iconView,
            isNumberRow = isNumberRow
        )
        if (key.role == KeyRole.SHIFT) {
            applyShiftKeyAppearance(holder)
        }
        return holder
    }

    private fun dpF(value: Float): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            resources.displayMetrics
        ).toInt()

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
