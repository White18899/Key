package com.localkey.ai

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.localkey.storage.cache.TtsCacheCleaner
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Streams synthesized float32 PCM samples into Android AudioTrack (MODE_STREAM).
 * Supports both single-utterance playback and multi-segment gapless streaming sessions
 * without closing/reopening hardware audio between consecutive segments.
 */
class AudioTrackStreamer(
    private val ttsCacheDir: File,
    private val cacheCleaner: TtsCacheCleaner
) {
    private val playing = AtomicBoolean(false)
    @Volatile
    private var activeTrack: AudioTrack? = null
    private var activeSampleRate: Int = 0

    fun playFloatPcm(
        samples: FloatArray,
        sampleRate: Int,
        saveReplayCache: Boolean
    ) {
        stop()
        if (samples.isEmpty()) return
        try {
            writeChunk(samples, sampleRate, saveReplayCache) { playing.get() }
        } finally {
            endSession()
        }
    }

    fun beginSession() {
        stop()
        playing.set(true)
    }

    fun writeChunk(
        samples: FloatArray,
        sampleRate: Int,
        saveReplayCache: Boolean,
        shouldContinue: () -> Boolean
    ): Boolean {
        if (samples.isEmpty() || !playing.get() || !shouldContinue()) return false

        val pcm16 = ShortArray(samples.size) { idx ->
            (samples[idx].coerceIn(-1.0f, 1.0f) * 32767.0f).toInt().toShort()
        }
        if (saveReplayCache) {
            writeReplayPcm(pcm16)
        }

        val track = ensureTrack(sampleRate)
        var offset = 0
        val chunkShorts = 2048
        while (playing.get() && shouldContinue() && offset < pcm16.size) {
            val count = minOf(chunkShorts, pcm16.size - offset)
            val written = track.write(pcm16, offset, count)
            if (written <= 0) break
            offset += written
        }
        return offset >= pcm16.size
    }

    fun endSession() {
        playing.set(false)
        val track = activeTrack
        activeTrack = null
        activeSampleRate = 0
        if (track != null) {
            runCatching {
                track.stop()
                track.release()
            }
        }
    }

    fun stop() {
        playing.set(false)
        activeTrack?.let { track ->
            runCatching {
                track.pause()
                track.flush()
            }
        }
    }

    private fun ensureTrack(sampleRate: Int): AudioTrack {
        val current = activeTrack
        if (current != null && activeSampleRate == sampleRate) {
            return current
        }
        if (current != null) {
            runCatching {
                current.stop()
                current.release()
            }
        }
        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val created = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBufBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        created.play()
        activeTrack = created
        activeSampleRate = sampleRate
        return created
    }

    private fun writeReplayPcm(pcm16: ShortArray) {
        runCatching {
            ttsCacheDir.mkdirs()
            val outFile = File(ttsCacheDir, "replay_${System.currentTimeMillis()}.pcm")
            val bytes = ByteBuffer.allocate(pcm16.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            pcm16.forEach { bytes.putShort(it) }
            outFile.writeBytes(bytes.array())
            cacheCleaner.enforceLimits()
        }
    }
}
