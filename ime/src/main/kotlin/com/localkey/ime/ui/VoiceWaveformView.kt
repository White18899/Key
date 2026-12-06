package com.localkey.ime.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Lightweight 30fps Canvas equalizer bar visualizer for live voice dictation.
 * Runs animation frames strictly while visible and active (zero background drain).
 */
class VoiceWaveformView(context: Context) : View(context) {

    private val barCount = 16
    private val barHeights = FloatArray(barCount) { 0.22f }
    private val barRect = RectF()
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#A8C7FA")
    }

    private var activeColor = Color.parseColor("#A8C7FA")
    private var idleColor = Color.parseColor("#475569")
    private var targetLevel = 0.08f
    private var smoothedLevel = 0.08f
    private var phase = 0f

    private var listening = false
    private var speaking = false
    private var transcribing = false
    private var animScheduled = false

    private val frameRunnable = Runnable {
        animScheduled = false
        if (visibility != VISIBLE || !isAttachedToWindow) return@Runnable
        if (!listening && !transcribing) return@Runnable

        phase += if (transcribing) 0.26f else if (speaking) 0.24f else 0.11f
        if (phase > (2f * PI).toFloat()) phase -= (2f * PI).toFloat()

        val desired = when {
            transcribing -> 0.55f
            speaking -> targetLevel.coerceIn(0.32f, 1.0f)
            else -> targetLevel.coerceIn(0.14f, 0.42f)
        }
        val attack = if (desired > smoothedLevel) 0.42f else 0.18f
        smoothedLevel += (desired - smoothedLevel) * attack

        val mid = (barCount - 1) * 0.5f
        for (i in 0 until barCount) {
            val centerWeight = 1f - (abs(i - mid) / (mid + 1.2f)) * 0.58f
            val wave = if (transcribing) {
                0.28f + 0.62f * abs(sin(phase - i * 0.42f))
            } else {
                val harmonic = 0.5f + 0.5f * sin(phase + i * 0.72f + (i % 3) * 0.4f)
                (0.18f + smoothedLevel * 0.82f * harmonic) * centerWeight
            }
            barHeights[i] += (wave.coerceIn(0.16f, 1.0f) - barHeights[i]) * 0.35f
        }
        invalidate()
        scheduleNextFrame()
    }

    fun setColors(active: Int, idle: Int) {
        activeColor = active
        idleColor = idle
        invalidate()
    }

    fun setMode(listening: Boolean, speaking: Boolean, transcribing: Boolean) {
        this.listening = listening
        this.speaking = speaking
        this.transcribing = transcribing
        if (!listening && !transcribing) {
            targetLevel = 0.08f
            smoothedLevel = 0.08f
            stopAnimation()
            for (i in 0 until barCount) {
                barHeights[i] = 0.2f + 0.14f * (1f - abs(i - 7.5f) / 8f)
            }
            invalidate()
        } else {
            scheduleNextFrame()
        }
    }

    fun pushAmplitude(rms: Float) {
        targetLevel = (rms * 14f).coerceIn(0.12f, 1.0f)
        if ((listening || transcribing) && !animScheduled) {
            scheduleNextFrame()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if ((listening || transcribing) && visibility == VISIBLE) {
            scheduleNextFrame()
        }
    }

    override fun onDetachedFromWindow() {
        stopAnimation()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE && (listening || transcribing)) {
            scheduleNextFrame()
        } else {
            stopAnimation()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width - paddingLeft - paddingRight
        val h = height - paddingTop - paddingBottom
        if (w <= 0 || h <= 0) return

        val slotW = w.toFloat() / barCount
        val barW = (slotW * 0.46f).coerceIn(3f, 8f)
        val radius = barW * 0.5f
        val cy = paddingTop + h * 0.5f

        barPaint.color = if (listening || transcribing) activeColor else idleColor

        for (i in 0 until barCount) {
            val fraction = barHeights[i].coerceIn(0.16f, 1f)
            val bh = (h * fraction).coerceAtLeast(barW)
            val cx = paddingLeft + slotW * (i + 0.5f)
            barRect.set(cx - barW * 0.5f, cy - bh * 0.5f, cx + barW * 0.5f, cy + bh * 0.5f)
            canvas.drawRoundRect(barRect, radius, radius, barPaint)
        }
    }

    private fun scheduleNextFrame() {
        if (!animScheduled && isAttachedToWindow && visibility == VISIBLE) {
            animScheduled = true
            postDelayed(frameRunnable, 32L)
        }
    }

    private fun stopAnimation() {
        animScheduled = false
        removeCallbacks(frameRunnable)
    }
}
