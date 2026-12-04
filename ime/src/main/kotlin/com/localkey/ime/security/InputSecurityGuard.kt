package com.localkey.ime.security

import android.text.InputType
import android.view.inputmethod.EditorInfo

/**
 * Enforces strict exclusion of sensitive fields (passwords, OTPs, incognito tabs)
 * from local history storage, N-gram learning, and AI context inspection.
 */
object InputSecurityGuard {

    fun isSensitiveInput(editorInfo: EditorInfo?, manualIncognito: Boolean): Boolean {
        if (manualIncognito || editorInfo == null) return manualIncognito

        val imeOptions = editorInfo.imeOptions
        if ((imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0) {
            return true
        }

        val inputClass = editorInfo.inputType and InputType.TYPE_MASK_CLASS
        val variation = editorInfo.inputType and InputType.TYPE_MASK_VARIATION

        return when (inputClass) {
            InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }
}
