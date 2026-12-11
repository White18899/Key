package com.localkey.ime.clipboard

import android.content.ClipboardManager
import android.content.Context
import com.localkey.storage.clipboard.SensitiveClipboardFilter
import com.localkey.storage.history.HistoryEntryType
import com.localkey.storage.history.LocalHistoryRepository
import java.util.concurrent.ExecutorService

/**
 * Captures non-sensitive clipboard updates locally into compressed + encrypted SQLite storage.
 */
class ClipboardWatcher(
    context: Context,
    private val repository: LocalHistoryRepository,
    private val executor: ExecutorService,
    private val isSensitiveProvider: () -> Boolean,
    private val onClipCaptured: ((String, Boolean) -> Unit)? = null
) {
    private val clipboardManager =
        context.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

    private val listener = ClipboardManager.OnPrimaryClipChangedListener {
        val sensitive = isSensitiveProvider()
        val safeText = SensitiveClipboardFilter.extractSafeText(clipboardManager?.primaryClip)
            ?: return@OnPrimaryClipChangedListener
        executor.execute {
            repository.save(
                entryType = HistoryEntryType.CLIPBOARD,
                plainText = safeText,
                isSensitiveContext = sensitive
            )
            onClipCaptured?.invoke(safeText, sensitive)
        }
    }

    fun start() {
        clipboardManager?.addPrimaryClipChangedListener(listener)
    }

    fun stop() {
        clipboardManager?.removePrimaryClipChangedListener(listener)
    }
}
