package com.localkey.ime.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

/**
 * Perceptual log-dB scrolling vocal envelope waveform visualizer.
 * Maps pre-AGC microphone RMS to adaptive dBFS so vocal highs, lows, and pauses
 * render truthfully without fake sine oscillation or linear clipping.
 */
class VoiceWaveformView(context: Context) : View(context) {

    private val barCount = 24
    private val historyLevels = FloatArray(barCount) { BASELINE_HEIGHT }
    private val displayHeights = FloatArray(barCount) { BASELINE_HEIGHT }
    private val barRect = RectF()
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#A8C7FA")
    }

    private var activeColor = Color.parseColor("#A8C7FA")
    private var idleColor = Color.parseColor("#475569")

    private var noiseFloorDb = -58f
    private var transcribingPhase = 0f

    private var listening = false
    private var speaking = false
    private var transcribing = false
    private var animScheduled = false

    private val frameRunnable = Runnable {
        animScheduled = false
        if (visibility != VISIBLE || !isAttachedToWindow) return@Runnable
        if (!listening && !transcribing) return@Runnable

        var needsMoreFrames = false
        if (transcribing) {
            transcribingPhase += 0.24f
            if (transcribingPhase > (2f * PI).toFloat()) transcribingPhase -= (2f * PI).toFloat()
            for (i in 0 until barCount) {
                val target = 0.2f + 0.45f * abs(sin(transcribingPhase - i * 0.34f))
                displayHeights[i] += (target - displayHeights[i]) * 0.35f
            }
            needsMoreFrames = true
        } else {
            for (i in 0 until barCount) {
                val diff = historyLevels[i] - displayHeights[i]
                if (abs(diff) > 0.008f) {
                    displayHeights[i] += diff * 0.52f
                    needsMoreFrames = true
                } else {
                    displayHeights[i] = historyLevels[i]
                }
            }
        }

        invalidate()
        if (needsMoreFrames || listening || transcribing) {
            scheduleNextFrame()
        }
    }

    fun setColors(active: Int, idle: Int) {
        activeColor = active
        idleColor = idle
        invalidate()
    }

    fun setMode(listening: Boolean, speaking: Boolean, transcribing: Boolean) {
        val startedListening = listening && !this.listening
        this.listening = listening
        this.speaking = speaking
        this.transcribing = transcribing
        if (startedListening) {
            noiseFloorDb = -58f
            for (i in 0 until barCount) {
                historyLevels[i] = BASELINE_HEIGHT
                displayHeights[i] = BASELINE_HEIGHT
            }
        }
        if (!listening && !transcribing) {
            stopAnimation()
            for (i in 0 until barCount) {
                historyLevels[i] = BASELINE_HEIGHT
                displayHeights[i] = BASELINE_HEIGHT
            }
            invalidate()
        } else {
            scheduleNextFrame()
        }
    }

    fun pushAmplitude(rms: Float) {
        if (!listening || transcribing) return
        val db = 20f * log10(rms.coerceAtLeast(1e-5f))

        // Adapt slowly toward ambient floor during quiet spans, respond fast to drops
        if (!speaking && db < -34f) {
            val rate = if (db < noiseFloorDb) 0.14f else 0.04f
            noiseFloorDb = (noiseFloorDb + (db - noiseFloorDb) * rate).coerceIn(-66f, -42f)
        } else if (db < noiseFloorDb) {
            noiseFloorDb = (noiseFloorDb + (db - noiseFloorDb) * 0.18f).coerceIn(-66f, -42f)
        }

        val ceilingDb = (noiseFloorDb + 34f).coerceAtLeast(-18f)
        val linearNorm = ((db - noiseFloorDb) / (ceilingDb - noiseFloorDb)).coerceIn(0f, 1f)
        val visualLevel = (BASELINE_HEIGHT + (1f - BASELINE_HEIGHT) * linearNorm.pow(1.22f))
            .coerceIn(BASELINE_HEIGHT, 1f)

        // Shift older envelope history left and append live syllable amplitude at right edge
        System.arraycopy(historyLevels, 1, historyLevels, 0, barCount - 1)
        historyLevels[barCount - 1] = visualLevel
        displayHeights[barCount - 1] = displayHeights[barCount - 1] +
            (visualLevel - displayHeights[barCount - 1]) * 0.65f

        invalidate()
        scheduleNextFrame()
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
        val barW = (slotW * 0.50f).coerceIn(2.5f, 6.5f)
        val radius = barW * 0.5f
        val cy = paddingTop + h * 0.5f

        barPaint.color = if (listening || transcribing) activeColor else idleColor

        for (i in 0 until barCount) {
            val fraction = displayHeights[i].coerceIn(BASELINE_HEIGHT, 1f)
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

    companion object {
        private const val BASELINE_HEIGHT = 0.12f
    }
}
