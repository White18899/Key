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

    /**
     * Disables auto-correction in passwords, URLs, email fields, or fields that
     * explicitly request no suggestions, while still allowing read-only dictionary
     * autocorrection during manual incognito chat sessions.
     */
    fun shouldDisableAutoCorrect(editorInfo: EditorInfo?): Boolean {
        if (editorInfo == null) return false
        val inputClass = editorInfo.inputType and InputType.TYPE_MASK_CLASS
        val variation = editorInfo.inputType and InputType.TYPE_MASK_VARIATION
        val flags = editorInfo.inputType and InputType.TYPE_MASK_FLAGS
        if (inputClass == InputType.TYPE_CLASS_NUMBER || inputClass == InputType.TYPE_CLASS_PHONE) {
            return true
        }
        if (inputClass == InputType.TYPE_CLASS_TEXT) {
            if ((flags and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0) return true
            return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_URI
        }
        return false
    }
}
