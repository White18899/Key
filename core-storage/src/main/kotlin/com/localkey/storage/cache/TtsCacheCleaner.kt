package com.localkey.storage.cache

import java.io.File

/**
 * Enforces auto-clear rules for optional TTS replay audio in cacheDir/tts/.
 * Normal playback streams PCM directly to AudioTrack without touching disk.
 */
class TtsCacheCleaner(
    private val ttsCacheDir: File,
    private val maxBytes: Long = DEFAULT_MAX_BYTES,
    private val ttlMs: Long = DEFAULT_TTL_MS,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    /**
     * Deletes expired files first, then evicts oldest files until total size <= maxBytes.
     * Returns the count of deleted files.
     */
    fun enforceLimits(): Int {
        if (!ttsCacheDir.exists()) return 0
        val files = ttsCacheDir.listFiles()?.filter { it.isFile }?.toMutableList() ?: return 0
        val cutoff = nowProvider() - ttlMs
        var deleted = 0

        val remaining = mutableListOf<File>()
        for (file in files) {
            if (file.lastModified() < cutoff) {
                if (file.delete()) deleted++
            } else {
                remaining.add(file)
            }
        }

        var totalBytes = remaining.sumOf { it.length() }
        if (totalBytes <= maxBytes) return deleted

        remaining.sortBy { it.lastModified() }
        for (file in remaining) {
            if (totalBytes <= maxBytes) break
            val size = file.length()
            if (file.delete()) {
                totalBytes -= size
                deleted++
            }
        }
        return deleted
    }

    /**
     * Immediately deletes all cached TTS audio files (e.g. on screen off or manual panic clear).
     */
    fun clearAll(): Int {
        if (!ttsCacheDir.exists()) return 0
        var deleted = 0
        ttsCacheDir.listFiles()?.forEach { file ->
            if (file.isFile && file.delete()) deleted++
        }
        return deleted
    }

    fun currentSizeBytes(): Long {
        if (!ttsCacheDir.exists()) return 0L
        return ttsCacheDir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
    }

    companion object {
        const val DEFAULT_MAX_BYTES = 25L * 1024L * 1024L // 25 MB
        const val DEFAULT_TTL_MS = 15L * 60L * 1000L // 15 minutes
    }
}
