package com.localkey.storage.clipboard

import android.content.ClipData
import android.content.ClipDescription
import android.os.Build

/**
 * Filters out sensitive clipboard entries (password managers, OTPs, blank or oversized clips).
 */
object SensitiveClipboardFilter {

    private const val EXTRA_IS_SENSITIVE_COMPAT = "android.content.extra.IS_SENSITIVE"
    const val MAX_CLIP_CHARS = 32_768

    fun extractSafeText(clipData: ClipData?): String? {
        if (clipData == null || clipData.itemCount == 0) return null
        if (isMarkedSensitive(clipData.description)) return null
        val text = clipData.getItemAt(0)?.text?.toString() ?: return null
        return filterPlainText(text, isSensitiveFlag = false)
    }

    fun isMarkedSensitive(description: ClipDescription?): Boolean {
        val extras = description?.extras ?: return false
        val key = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ClipDescription.EXTRA_IS_SENSITIVE
        } else {
            EXTRA_IS_SENSITIVE_COMPAT
        }
        return extras.getBoolean(key, false) || extras.getBoolean(EXTRA_IS_SENSITIVE_COMPAT, false)
    }

    fun filterPlainText(text: String?, isSensitiveFlag: Boolean): String? {
        if (isSensitiveFlag || text.isNullOrBlank()) return null
        if (text.length > MAX_CLIP_CHARS) return null
        return text.trim()
    }
}
