package com.localkey.ime.security

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InputSecurityGuardTest {

    @Test
    fun detectsPasswordAndIncognitoFields() {
        val passwordField = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val pinField = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        val incognitoTab = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        }
        val normalChat = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE
        }

        assertTrue(InputSecurityGuard.isSensitiveInput(passwordField, manualIncognito = false))
        assertTrue(InputSecurityGuard.isSensitiveInput(pinField, manualIncognito = false))
        assertTrue(InputSecurityGuard.isSensitiveInput(incognitoTab, manualIncognito = false))
        assertTrue(InputSecurityGuard.isSensitiveInput(normalChat, manualIncognito = true))
        assertFalse(InputSecurityGuard.isSensitiveInput(normalChat, manualIncognito = false))
    }
}
