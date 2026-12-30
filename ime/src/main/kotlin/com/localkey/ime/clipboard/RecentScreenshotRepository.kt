package com.localkey.ime.clipboard

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import android.view.inputmethod.EditorInfo
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.inputmethod.EditorInfoCompat
import java.io.File
import java.io.FileOutputStream

enum class ScreenshotAccessState {
    GRANTED,
    NEEDS_PERMISSION,
    HIDDEN_SENSITIVE
}

data class RecentScreenshot(
    val id: Long,
    val contentUri: Uri,
    val displayName: String,
    val mimeType: String,
    val dateAddedMs: Long
)

/**
 * Local-only MediaStore reader + thumbnail cache + FileProvider staging helper
 * for displaying and pasting recent device screenshots from the Clipboard sheet.
 */
object RecentScreenshotRepository {

    private const val SHARE_DIR = "shared_screenshots"
    private const val MAX_SHARED_CACHE_FILES = 12

    private val thumbCache = object : LruCache<Long, Bitmap>(16) {}

    fun hasMediaPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) ==
                PackageManager.PERMISSION_GRANTED
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun getCachedThumbnail(id: Long): Bitmap? = thumbCache.get(id)

    fun loadThumbnail(context: Context, shot: RecentScreenshot, targetPx: Int = 240): Bitmap? {
        thumbCache.get(shot.id)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        val bmp = runCatching {
            context.contentResolver.loadThumbnail(shot.contentUri, Size(targetPx, targetPx), null)
        }.getOrNull() ?: decodeSampledBitmap(context, shot.contentUri, targetPx)
        if (bmp != null && !bmp.isRecycled) {
            thumbCache.put(shot.id, bmp)
        }
        return bmp
    }

    fun queryRecentScreenshots(context: Context, limit: Int = 10): List<RecentScreenshot> {
        if (!hasMediaPermission(context)) return emptyList()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.DATE_ADDED
        )
        val selection = buildString {
            append("(")
            append("${MediaStore.Images.Media.BUCKET_DISPLAY_NAME} = ?")
            append(" OR ${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?")
            append(" OR ${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?")
            append(")")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                append(" AND ${MediaStore.Images.Media.IS_PENDING} = 0")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                append(" AND ${MediaStore.Images.Media.IS_TRASHED} = 0")
            }
        }
        val args = arrayOf("Screenshots", "%Screenshots%", "Screenshot%")
        val results = mutableListOf<RecentScreenshot>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                args,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val bucketCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val relCol = cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                val mimeCol = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
                val dateCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                while (cursor.moveToNext() && results.size < limit) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol).orEmpty()
                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol) else null
                    val rel = if (relCol >= 0) cursor.getString(relCol) else null
                    if (!isScreenshotMetadata(bucket, rel, name)) continue
                    val mime = (if (mimeCol >= 0) cursor.getString(mimeCol) else null)
                        ?.takeIf { it.startsWith("image/") } ?: "image/png"
                    val dateSec = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                    results.add(
                        RecentScreenshot(
                            id = id,
                            contentUri = ContentUris.withAppendedId(
                                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                                id
                            ),
                            displayName = name,
                            mimeType = mime,
                            dateAddedMs = dateSec * 1000L
                        )
                    )
                }
            }
        }
        return results
    }

    /**
     * Stages the MediaStore image into app-private cache and returns a FileProvider URI
     * so InputConnectionCompat.commitContent can safely grant temporary read permission.
     */
    fun prepareShareUri(context: Context, shot: RecentScreenshot): Uri? = runCatching {
        val dir = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
        pruneOldSharedFiles(dir)
        val ext = extensionForMime(shot.mimeType, shot.displayName)
        val outFile = File(dir, "shot_${shot.id}.$ext")
        if (!outFile.exists() || outFile.length() == 0L) {
            context.contentResolver.openInputStream(shot.contentUri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@runCatching null
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    }.getOrNull()

    fun supportsImageMime(editorInfo: EditorInfo?, mimeType: String): Boolean {
        if (editorInfo == null) return false
        return matchesAnyAcceptedMime(EditorInfoCompat.getContentMimeTypes(editorInfo), mimeType)
    }

    internal fun matchesAnyAcceptedMime(acceptedMimes: Array<out String>?, mimeType: String): Boolean {
        if (acceptedMimes.isNullOrEmpty()) return false
        val targetParts = mimeType.lowercase().substringBefore(';').trim().split('/')
        if (targetParts.size != 2) return false
        for (rawAccepted in acceptedMimes) {
            val accParts = rawAccepted.lowercase().substringBefore(';').trim().split('/')
            if (accParts.size != 2) continue
            val typeMatch = accParts[0] == "*" || accParts[0] == targetParts[0]
            val subMatch = accParts[1] == "*" || accParts[1] == targetParts[1]
            if (typeMatch && subMatch) return true
        }
        return false
    }

    internal fun isScreenshotMetadata(
        bucketDisplayName: String?,
        relativePath: String?,
        displayName: String?
    ): Boolean {
        if (bucketDisplayName.equals("Screenshots", ignoreCase = true)) return true
        if (!relativePath.isNullOrBlank() && relativePath.contains("Screenshots", ignoreCase = true)) return true
        if (!displayName.isNullOrBlank() && displayName.startsWith("Screenshot", ignoreCase = true)) return true
        return false
    }

    internal fun extensionForMime(mimeType: String, displayName: String = ""): String {
        val lowerMime = mimeType.lowercase()
        val lowerName = displayName.lowercase()
        return when {
            lowerMime.contains("png") || lowerName.endsWith(".png") -> "png"
            lowerMime.contains("webp") || lowerName.endsWith(".webp") -> "webp"
            else -> "jpg"
        }
    }

    private fun pruneOldSharedFiles(dir: File) {
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        if (files.size <= MAX_SHARED_CACHE_FILES) return
        files.drop(MAX_SHARED_CACHE_FILES).forEach { runCatching { it.delete() } }
    }

    private fun decodeSampledBitmap(context: Context, uri: Uri, targetPx: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxDim / (sample * 2) >= targetPx) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }.getOrNull()
}
