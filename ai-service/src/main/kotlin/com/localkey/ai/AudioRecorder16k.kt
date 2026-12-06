package com.localkey.ai

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 16 kHz mono PCM16 audio capture yielding 512-sample (32 ms) normalized float32 frames
 * suitable for Silero VAD, Zipformer streaming, and Whisper small.
 */
class AudioRecorder16k {

    private val running = AtomicBoolean(false)

    @SuppressLint("MissingPermission")
    fun captureLoop(
        onFrame: (FloatArray) -> Boolean,
        onError: (String) -> Unit
    ) {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            onError("AudioRecord unsupported on this device")
            return
        }

        val bufferSize = maxOf(minBuf, FRAME_SAMPLES * 2 * 4)
        var selectedSource = MediaRecorder.AudioSource.VOICE_RECOGNITION
        var recorder = AudioRecord(
            selectedSource,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            selectedSource = MediaRecorder.AudioSource.MIC
            recorder = AudioRecord(
                selectedSource,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            onError("Microphone initialization failed (check RECORD_AUDIO permission)")
            return
        }

        Log.w("LocalKeyStt", "AudioRecorder16k started source=$selectedSource bufferBytes=$bufferSize")
        val pcmBuffer = ShortArray(FRAME_SAMPLES)
        var skippedWarmupFrames = 0
        running.set(true)
        try {
            recorder.startRecording()
            while (running.get()) {
                val read = recorder.read(pcmBuffer, 0, FRAME_SAMPLES, AudioRecord.READ_BLOCKING)
                if (read > 0) {
                    if (skippedWarmupFrames < WARMUP_SKIP_FRAMES) {
                        skippedWarmupFrames++
                        continue
                    }
                    val floats = FloatArray(read)
                    for (i in 0 until read) {
                        floats[i] = pcmBuffer[i] / 32768.0f
                    }
                    val keepGoing = onFrame(floats)
                    if (!keepGoing) break
                } else if (read < 0) {
                    onError("Microphone read error ($read)")
                    break
                }
            }
        } catch (t: Throwable) {
            onError(t.message ?: "Audio capture error")
        } finally {
            running.set(false)
            runCatching { recorder.stop() }
            recorder.release()
        }
    }

    fun stop() {
        running.set(false)
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val FRAME_SAMPLES = 512 // 32 ms window (matches Silero VAD)
        private const val WARMUP_SKIP_FRAMES = 2 // Skip initial hardware ADC pop (~64 ms)
    }
}
