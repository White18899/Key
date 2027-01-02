package com.localkey.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

internal val LocalTeFeedback = compositionLocalOf { TeTactileController.NoOp }

internal class TeTactileController private constructor(
    private val soundPool: SoundPool?,
    private val vibrator: Vibrator?,
    private val audioManager: AudioManager?
) {
    @Volatile
    private var clickId: Int = 0

    @Volatile
    private var tickId: Int = 0

    @Volatile
    private var toggleId: Int = 0

    @Volatile
    private var loaded: Boolean = false

    private var lastSliderTimeNs: Long = 0L

    internal suspend fun prepareSounds(cacheDir: File) {
        val pool = soundPool ?: return
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(cacheDir, "te_tactile").apply { mkdirs() }
                val clickFile = File(dir, "click.wav")
                val tickFile = File(dir, "tick.wav")
                val toggleFile = File(dir, "toggle.wav")

                if (!clickFile.exists() || clickFile.length() < 100L) {
                    writeWav(clickFile, synthesizeClickPcm(durationMs = 12, primaryHz = 960.0, bodyHz = 270.0, decay = 360.0))
                }
                if (!tickFile.exists() || tickFile.length() < 100L) {
                    writeWav(tickFile, synthesizeClickPcm(durationMs = 6, primaryHz = 1620.0, bodyHz = 430.0, decay = 650.0))
                }
                if (!toggleFile.exists() || toggleFile.length() < 100L) {
                    writeWav(toggleFile, synthesizeClickPcm(durationMs = 14, primaryHz = 1240.0, bodyHz = 310.0, decay = 310.0))
                }

                clickId = pool.load(clickFile.absolutePath, 1)
                tickId = pool.load(tickFile.absolutePath, 1)
                toggleId = pool.load(toggleFile.absolutePath, 1)
                loaded = true
            }
        }
    }

    fun tab(view: View) {
        vibratePredefinedOrOneShot(
            view = view,
            predefinedEffect = VibrationEffect.EFFECT_CLICK,
            fallbackMs = 11L,
            fallbackAmp = 85,
            fallbackHapticConstant = HapticFeedbackConstants.CONTEXT_CLICK
        )
        play(clickId, volume = 0.42f, rate = 0.96f)
    }

    fun tap(view: View) {
        vibratePredefinedOrOneShot(
            view = view,
            predefinedEffect = VibrationEffect.EFFECT_CLICK,
            fallbackMs = 10L,
            fallbackAmp = 80,
            fallbackHapticConstant = HapticFeedbackConstants.KEYBOARD_TAP
        )
        play(clickId, volume = 0.38f, rate = 1.0f)
    }

    fun toggle(view: View, turnedOn: Boolean) {
        vibratePredefinedOrOneShot(
            view = view,
            predefinedEffect = VibrationEffect.EFFECT_CLICK,
            fallbackMs = 12L,
            fallbackAmp = 95,
            fallbackHapticConstant = HapticFeedbackConstants.KEYBOARD_TAP
        )
        play(toggleId, volume = 0.42f, rate = if (turnedOn) 1.12f else 0.86f)
    }

    fun sliderTick(view: View) {
        val now = System.nanoTime()
        if (now - lastSliderTimeNs < 16_000_000L) return
        lastSliderTimeNs = now

        vibratePredefinedOrOneShot(
            view = view,
            predefinedEffect = VibrationEffect.EFFECT_TICK,
            fallbackMs = 6L,
            fallbackAmp = 55,
            fallbackHapticConstant = HapticFeedbackConstants.CLOCK_TICK
        )
        play(tickId, volume = 0.28f, rate = 1.0f)
    }

    private fun play(soundId: Int, volume: Float, rate: Float) {
        val pool = soundPool ?: return
        if (!loaded || soundId == 0) return
        if (audioManager?.ringerMode == AudioManager.RINGER_MODE_SILENT) return
        pool.play(soundId, volume, volume, 1, 0, rate)
    }

    private fun vibratePredefinedOrOneShot(
        view: View,
        predefinedEffect: Int,
        fallbackMs: Long,
        fallbackAmp: Int,
        fallbackHapticConstant: Int
    ) {
        val vib = vibrator
        if (vib == null || !vib.hasVibrator()) {
            view.performHapticFeedback(fallbackHapticConstant)
            return
        }
        runCatching {
            val usePredefined = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                vib.areAllEffectsSupported(predefinedEffect) != Vibrator.VIBRATION_EFFECT_SUPPORT_NO
            } else {
                true
            }
            val effect = if (usePredefined) {
                VibrationEffect.createPredefined(predefinedEffect)
            } else {
                VibrationEffect.createOneShot(fallbackMs, fallbackAmp)
            }
            vib.vibrate(effect)
        }.onFailure {
            view.performHapticFeedback(fallbackHapticConstant)
        }
    }

    fun release() {
        runCatching { soundPool?.release() }
    }

    companion object {
        val NoOp = TeTactileController(null, null, null)

        fun create(context: Context): TeTactileController {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val pool = SoundPool.Builder()
                .setMaxStreams(4)
                .setAudioAttributes(attrs)
                .build()
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            }
            val am = context.getSystemService(AudioManager::class.java)
            return TeTactileController(pool, vib, am)
        }

        private fun synthesizeClickPcm(
            durationMs: Int,
            primaryHz: Double,
            bodyHz: Double,
            decay: Double
        ): ShortArray {
            val sampleRate = 48_000
            val count = (sampleRate * durationMs) / 1000
            val out = ShortArray(count)
            val attackSamples = (sampleRate * 0.0005).roundToInt().coerceAtLeast(1)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate.toDouble()
                val attack = if (i < attackSamples) i.toDouble() / attackSamples.toDouble() else 1.0
                val release = if (i > count - 36) (count - i).toDouble() / 36.0 else 1.0
                val env = exp(-t * decay) * attack * release
                val sample = 0.45 * sin(2.0 * PI * primaryHz * t) + 0.55 * sin(2.0 * PI * bodyHz * t)
                out[i] = (sample * env * 28000.0).roundToInt().coerceIn(-32767, 32767).toShort()
            }
            return out
        }

        private fun writeWav(dest: File, samples: ShortArray) {
            val sampleRate = 48_000
            val dataSize = samples.size * 2
            val byteOut = ByteArrayOutputStream(44 + dataSize)
            fun writeIntLe(v: Int) {
                byteOut.write(v and 0xFF)
                byteOut.write((v shr 8) and 0xFF)
                byteOut.write((v shr 16) and 0xFF)
                byteOut.write((v shr 24) and 0xFF)
            }
            fun writeShortLe(v: Int) {
                byteOut.write(v and 0xFF)
                byteOut.write((v shr 8) and 0xFF)
            }
            byteOut.write("RIFF".toByteArray(Charsets.US_ASCII))
            writeIntLe(36 + dataSize)
            byteOut.write("WAVEfmt ".toByteArray(Charsets.US_ASCII))
            writeIntLe(16)
            writeShortLe(1) // PCM
            writeShortLe(1) // Mono
            writeIntLe(sampleRate)
            writeIntLe(sampleRate * 2)
            writeShortLe(2)
            writeShortLe(16)
            byteOut.write("data".toByteArray(Charsets.US_ASCII))
            writeIntLe(dataSize)
            for (s in samples) {
                writeShortLe(s.toInt())
            }
            FileOutputStream(dest).use { it.write(byteOut.toByteArray()) }
        }
    }
}

@Composable
internal fun rememberTeTactileController(): TeTactileController {
    val context = LocalContext.current
    val controller = remember { TeTactileController.create(context.applicationContext) }
    LaunchedEffect(controller) {
        controller.prepareSounds(context.cacheDir)
    }
    DisposableEffect(controller) {
        onDispose { controller.release() }
    }
    return controller
}
