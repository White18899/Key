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
 * Uses a single 30fps draw loop (zero duplicate invalidations) and a calibrated
 * 26 dB dynamic range tuned for mobile VOICE_RECOGNITION microphones.
 */
class VoiceWaveformView(context: Context) : View(context) {

    private val barCount = 18
    private val historyLevels = FloatArray(barCount) { BASELINE_HEIGHT }
    private val displayHeights = FloatArray(barCount) { BASELINE_HEIGHT }
    private val barRect = RectF()
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#A8C7FA")
    }

    private var activeColor = Color.parseColor("#A8C7FA")
    private var idleColor = Color.parseColor("#475569")

    private var noiseFloorDb = -62f
    private var transcribingPhase = 0f

    private var listening = false
    private var speaking = false
    private var transcribing = false
    private var animScheduled = false

    private val frameRunnable = Runnable {
        animScheduled = false
        if (visibility != VISIBLE || !isAttachedToWindow) return@Runnable
        if (!listening && !transcribing) return@Runnable

        if (transcribing) {
            transcribingPhase += 0.25f
            if (transcribingPhase > (2f * PI).toFloat()) transcribingPhase -= (2f * PI).toFloat()
            for (i in 0 until barCount) {
                val target = 0.22f + 0.52f * abs(sin(transcribingPhase - i * 0.42f))
                displayHeights[i] += (target - displayHeights[i]) * 0.36f
            }
        } else {
            for (i in 0 until barCount) {
                val diff = historyLevels[i] - displayHeights[i]
                if (abs(diff) > 0.008f) {
                    displayHeights[i] += diff * 0.48f
                } else {
                    displayHeights[i] = historyLevels[i]
                }
            }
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
        val startedListening = listening && !this.listening
        this.listening = listening
        this.speaking = speaking
        this.transcribing = transcribing
        if (startedListening) {
            noiseFloorDb = -62f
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

        if (!speaking && db < -38f) {
            val rate = if (db < noiseFloorDb) 0.16f else 0.03f
            noiseFloorDb = (noiseFloorDb + (db - noiseFloorDb) * rate).coerceIn(-68f, -46f)
        } else if (db < noiseFloorDb) {
            noiseFloorDb = (noiseFloorDb + (db - noiseFloorDb) * 0.20f).coerceIn(-68f, -46f)
        }

        val ceilingDb = (noiseFloorDb + 26f).coerceAtLeast(-26f)
        val linearNorm = ((db - noiseFloorDb) / (ceilingDb - noiseFloorDb)).coerceIn(0f, 1f)
        val visualLevel = (BASELINE_HEIGHT + (1f - BASELINE_HEIGHT) * linearNorm.pow(0.92f))
            .coerceIn(BASELINE_HEIGHT, 1f)

        System.arraycopy(historyLevels, 1, historyLevels, 0, barCount - 1)
        historyLevels[barCount - 1] = visualLevel
        // Let the single 30fps loop paint smoothly without duplicate invalidate bursts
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
        val barW = (slotW * 0.48f).coerceIn(3f, 7f)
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
        private const val BASELINE_HEIGHT = 0.16f
    }
}
