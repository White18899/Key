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
 * Streams synthesized float32 PCM samples directly into Android AudioTrack (MODE_STREAM)
 * without writing anything to flash storage unless optional replay caching is enabled.
 */
class AudioTrackStreamer(
    private val ttsCacheDir: File,
    private val cacheCleaner: TtsCacheCleaner
) {
    private val playing = AtomicBoolean(false)
    @Volatile
    private var activeTrack: AudioTrack? = null

    fun playFloatPcm(
        samples: FloatArray,
        sampleRate: Int,
        saveReplayCache: Boolean
    ) {
        stop()
        if (samples.isEmpty()) return

        val pcm16 = ShortArray(samples.size) { idx ->
            (samples[idx].coerceIn(-1.0f, 1.0f) * 32767.0f).toInt().toShort()
        }

        if (saveReplayCache) {
            writeReplayPcm(pcm16)
        }

        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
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

        activeTrack = track
        playing.set(true)
        try {
            track.play()
            var offset = 0
            val chunkShorts = 2048
            while (playing.get() && offset < pcm16.size) {
                val count = minOf(chunkShorts, pcm16.size - offset)
                val written = track.write(pcm16, offset, count)
                if (written <= 0) break
                offset += written
            }
        } finally {
            playing.set(false)
            runCatching {
                track.stop()
                track.release()
            }
            if (activeTrack === track) {
                activeTrack = null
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
