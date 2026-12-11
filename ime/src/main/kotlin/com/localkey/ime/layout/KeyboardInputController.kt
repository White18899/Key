package com.localkey.ime.layout

data class WordContext(
    val previousWord: String?,
    val currentWord: String
)

data class AutoCorrectUndo(
    val originalWord: String,
    val correctedWordWithTrailing: String
)

data class SmartCommitPlan(
    val deleteBefore: Int = 0,
    val commitText: String,
    val trailingPairedSuffix: String = ""
)

/**
 * Pure-Kotlin state machine for keyboard Shift/CapsLock, word context parsing,
 * spacebar cursor swipe stepping, and auto-correct undo tracking.
 */
class KeyboardInputController {

    var currentPage: KeyboardPage = KeyboardPage.QWERTY
        private set

    var shiftState: ShiftState = ShiftState.SINGLE
        private set

    var pendingUndo: AutoCorrectUndo? = null
        private set

    private var lastShiftTapMs: Long = 0L
    private var cursorPixelAccumulator: Float = 0f

    fun setPage(page: KeyboardPage) {
        currentPage = page
    }

    fun onShiftTap(nowMs: Long = System.currentTimeMillis()): ShiftState {
        val isDoubleTap = (nowMs - lastShiftTapMs) in 1..DOUBLE_TAP_WINDOW_MS
        lastShiftTapMs = nowMs

        shiftState = when {
            isDoubleTap -> ShiftState.CAPS_LOCK
            shiftState == ShiftState.OFF -> ShiftState.SINGLE
            else -> ShiftState.OFF
        }
        return shiftState
    }

    fun onCharacterCommitted() {
        pendingUndo = null
        if (shiftState == ShiftState.SINGLE) {
            shiftState = ShiftState.OFF
        }
    }

    fun onContextStart(textBeforeCursor: String?) {
        if (currentPage == KeyboardPage.QWERTY && shiftState != ShiftState.CAPS_LOCK) {
            shiftState = if (shouldAutoCapitalize(textBeforeCursor)) {
                ShiftState.SINGLE
            } else {
                ShiftState.OFF
            }
        }
    }

    fun recordAutoCorrect(originalWord: String, correctedWithTrailing: String) {
        pendingUndo = AutoCorrectUndo(originalWord, correctedWithTrailing)
    }

    fun consumeAutoCorrectUndo(): AutoCorrectUndo? {
        val undo = pendingUndo
        pendingUndo = null
        return undo
    }

    fun clearPendingUndo() {
        pendingUndo = null
    }

    fun resetCursorSwipe() {
        cursorPixelAccumulator = 0f
    }

    /**
     * Converts horizontal pixel delta on the spacebar into discrete cursor steps.
     * Positive = move right, negative = move left.
     */
    fun accumulateCursorSteps(deltaX: Float, stepThresholdPx: Float): Int {
        if (stepThresholdPx <= 0f) return 0
        cursorPixelAccumulator += deltaX
        val steps = (cursorPixelAccumulator / stepThresholdPx).toInt()
        if (steps != 0) {
            cursorPixelAccumulator -= steps * stepThresholdPx
        }
        return steps
    }

    companion object {
        private const val DOUBLE_TAP_WINDOW_MS = 350L

        fun shouldAutoCapitalize(textBeforeCursor: String?): Boolean {
            if (textBeforeCursor.isNullOrEmpty()) return true
            val trimmed = textBeforeCursor.trimEnd()
            if (trimmed.isEmpty()) return true
            val last = trimmed.last()
            return last == '.' || last == '!' || last == '?' || textBeforeCursor.endsWith("\n")
        }

        fun extractWordContext(textBeforeCursor: String): WordContext {
            if (textBeforeCursor.isEmpty()) return WordContext(null, "")

            var i = textBeforeCursor.length
            while (i > 0 && isWordChar(textBeforeCursor[i - 1])) {
                i--
            }
            val currentWord = textBeforeCursor.substring(i)

            var j = i
            while (j > 0 && !isWordChar(textBeforeCursor[j - 1])) {
                j--
            }
            var k = j
            while (k > 0 && isWordChar(textBeforeCursor[k - 1])) {
                k--
            }
            val previousWord = if (k < j) textBeforeCursor.substring(k, j) else null
            return WordContext(previousWord, currentWord)
        }

        fun previousWordDeleteCount(textBeforeCursor: String): Int {
            if (textBeforeCursor.isEmpty()) return 0
            var idx = textBeforeCursor.length
            while (idx > 0 && textBeforeCursor[idx - 1].isWhitespace()) {
                idx--
            }
            while (idx > 0 && isWordChar(textBeforeCursor[idx - 1])) {
                idx--
            }
            if (idx == textBeforeCursor.length) return 1
            return textBeforeCursor.length - idx
        }

        fun extractSlashQuery(textBeforeCursor: String): String? {
            if (textBeforeCursor.isEmpty()) return null
            var i = textBeforeCursor.length
            while (i > 0 && !textBeforeCursor[i - 1].isWhitespace()) {
                i--
            }
            val token = textBeforeCursor.substring(i)
            if (!token.startsWith("/") || token.length > 24) return null
            return token.lowercase()
        }

        fun isInsideEmptyAutoPair(beforeChar: String?, afterChar: String?): Boolean {
            if (beforeChar.isNullOrEmpty() || afterChar.isNullOrEmpty()) return false
            val b = beforeChar.last()
            val a = afterChar.first()
            return (b == '(' && a == ')') || (b == '[' && a == ']') || (b == '{' && a == '}')
        }

        fun planSmartCommit(
            typedText: String,
            textBeforeCursor: String,
            textAfterCursor: String,
            smartEnabled: Boolean
        ): SmartCommitPlan? {
            if (!smartEnabled || typedText.length != 1) return null
            val ch = typedText[0]

            // Auto-close (), [], {} when next character is empty/whitespace/closing-punct
            val closing = when (ch) {
                '(' -> ")"
                '[' -> "]"
                '{' -> "}"
                else -> null
            }
            if (closing != null) {
                val nextOk = textAfterCursor.isEmpty() ||
                    textAfterCursor[0].isWhitespace() ||
                    textAfterCursor[0] in ".,!?;:)]}"
                if (nextOk) {
                    return SmartCommitPlan(deleteBefore = 0, commitText = typedText, trailingPairedSuffix = closing)
                }
                return null
            }

            if (ch !in charArrayOf('.', ',', '!', '?', ';', ':')) return null

            // Compress single space before punctuation (e.g. "hello " + "," -> "hello, ")
            if (textBeforeCursor.length >= 2 && textBeforeCursor.last() == ' ') {
                val prevBeforeSpace = textBeforeCursor[textBeforeCursor.length - 2]
                if (prevBeforeSpace.isLetterOrDigit() || prevBeforeSpace in ")]}\"'") {
                    return SmartCommitPlan(deleteBefore = 1, commitText = "$ch ")
                }
            }

            val prev = textBeforeCursor.lastOrNull() ?: return null
            val nextAllowsAutoSpace = textAfterCursor.isEmpty() || textAfterCursor[0].isWhitespace()
            if (!nextAllowsAutoSpace) return null

            return when (ch) {
                '!', '?' -> if (prev.isLetter() || prev == ')') SmartCommitPlan(commitText = "$ch ") else null
                ',', ';' -> if (prev.isLetter()) SmartCommitPlan(commitText = "$ch ") else null
                else -> null // Keep '.' and ':' clean without trailing space for URLs/decimals/times
            }
        }

        private fun isWordChar(ch: Char): Boolean = ch.isLetterOrDigit() || ch == '\''
    }
}
