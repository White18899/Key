package com.localkey.ime.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardInputControllerTest {

    @Test
    fun shiftSupportsSingleTapAndDoubleTapCapsLock() {
        val controller = KeyboardInputController()
        // Initial state is SINGLE for start-of-sentence
        assertEquals(ShiftState.SINGLE, controller.shiftState)

        controller.onCharacterCommitted()
        assertEquals(ShiftState.OFF, controller.shiftState)

        assertEquals(ShiftState.SINGLE, controller.onShiftTap(nowMs = 1000L))
        assertEquals(ShiftState.CAPS_LOCK, controller.onShiftTap(nowMs = 1200L))

        controller.onCharacterCommitted()
        assertEquals(ShiftState.CAPS_LOCK, controller.shiftState)

        assertEquals(ShiftState.OFF, controller.onShiftTap(nowMs = 2000L))
    }

    @Test
    fun extractsCurrentAndPreviousWordsAccurately() {
        val midWord = KeyboardInputController.extractWordContext("Hello wor")
        assertEquals("Hello", midWord.previousWord)
        assertEquals("wor", midWord.currentWord)

        val afterSpace = KeyboardInputController.extractWordContext("Thank ")
        assertEquals("Thank", afterSpace.previousWord)
        assertEquals("", afterSpace.currentWord)

        val empty = KeyboardInputController.extractWordContext("")
        assertNull(empty.previousWord)
        assertEquals("", empty.currentWord)
    }

    @Test
    fun spacebarSwipeAccumulatesDiscreteCursorSteps() {
        val controller = KeyboardInputController()
        assertEquals(0, controller.accumulateCursorSteps(10f, 24f))
        assertEquals(1, controller.accumulateCursorSteps(16f, 24f))
        assertEquals(-1, controller.accumulateCursorSteps(-30f, 24f))
    }

    @Test
    fun detectsSentenceStartForAutoCapitalization() {
        assertTrue(KeyboardInputController.shouldAutoCapitalize(""))
        assertTrue(KeyboardInputController.shouldAutoCapitalize("Hello. "))
        assertTrue(KeyboardInputController.shouldAutoCapitalize("Hi!\n"))
        assertFalse(KeyboardInputController.shouldAutoCapitalize("Hello "))
    }

    @Test
    fun computesPreviousWordDeleteLength() {
        assertEquals(5, KeyboardInputController.previousWordDeleteCount("hello world"))
        assertEquals(6, KeyboardInputController.previousWordDeleteCount("hello "))
        assertEquals(0, KeyboardInputController.previousWordDeleteCount(""))
    }

    @Test
    fun extractsSlashQueriesAndPlansSmartFormattingSafely() {
        assertEquals("/ma", KeyboardInputController.extractSlashQuery("hey /ma"))
        assertEquals("/", KeyboardInputController.extractSlashQuery("/"))
        assertNull(KeyboardInputController.extractSlashQuery("hello world"))

        // Auto-pairing (), [], {}
        val pair = KeyboardInputController.planSmartCommit("(", "call", "", smartEnabled = true)
        assertEquals("(", pair?.commitText)
        assertEquals(")", pair?.trailingPairedSuffix)
        assertTrue(KeyboardInputController.isInsideEmptyAutoPair("(", ")"))

        // Compresses trailing space before punctuation
        val compressComma = KeyboardInputController.planSmartCommit(",", "hello ", "", smartEnabled = true)
        assertEquals(1, compressComma?.deleteBefore)
        assertEquals(", ", compressComma?.commitText)

        // Keeps URLs / numbers untouched on '.' and ','
        assertNull(KeyboardInputController.planSmartCommit(".", "example", "", smartEnabled = true))
        assertNull(KeyboardInputController.planSmartCommit(",", "100", "", smartEnabled = true))

        // Auto-space after '?' and ',' following letters
        assertEquals("? ", KeyboardInputController.planSmartCommit("?", "why", "", smartEnabled = true)?.commitText)
        assertEquals(", ", KeyboardInputController.planSmartCommit(",", "hey", "", smartEnabled = true)?.commitText)
    }
}
