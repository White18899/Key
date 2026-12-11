package com.localkey.ime.layout

import android.text.InputType
import android.view.inputmethod.EditorInfo

enum class KeyboardPage {
    QWERTY,
    SYMBOLS_1,
    SYMBOLS_2,
    NUMPAD,
    EMOJI,
    CLIPBOARD,
    VOICE
}

enum class ShiftState {
    OFF,
    SINGLE,
    CAPS_LOCK;

    fun isUpper(): Boolean = this != OFF
}

enum class EnterAction {
    RETURN,
    SEND,
    SEARCH,
    DONE,
    NEXT;

    companion object {
        fun fromEditorInfo(info: EditorInfo?): EnterAction {
            if (info == null) return RETURN
            if ((info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) return RETURN
            return when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
                EditorInfo.IME_ACTION_SEND -> SEND
                EditorInfo.IME_ACTION_SEARCH -> SEARCH
                EditorInfo.IME_ACTION_DONE -> DONE
                EditorInfo.IME_ACTION_NEXT -> NEXT
                else -> RETURN
            }
        }
    }
}

enum class KeyRole {
    CHAR,
    SHIFT,
    DELETE,
    MODE_SYMBOLS,
    MODE_ABC,
    MODE_SYMBOLS_ALT,
    MODE_EMOJI,
    COMMA,
    PERIOD,
    SPACE,
    ENTER
}

data class KeySpec(
    val id: String,
    val label: String,
    val hint: String? = null,
    val alternates: List<String> = emptyList(),
    val weight: Float = 1f,
    val role: KeyRole = KeyRole.CHAR
)

data class KeyRowSpec(
    val keys: List<KeySpec>,
    val horizontalInsetWeight: Float = 0f
)

object KeyboardLayouts {

    private fun charKey(
        ch: String,
        hint: String? = null,
        alts: List<String> = emptyList(),
        weight: Float = 1f
    ) = KeySpec(id = ch, label = ch, hint = hint, alternates = alts, weight = weight, role = KeyRole.CHAR)

    val numberRow: KeyRowSpec = KeyRowSpec(
        keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map { charKey(it) }
    )

    fun qwertyRows(includeNumberRow: Boolean): List<KeyRowSpec> {
        val showHints = !includeNumberRow
        val letterRows = listOf(
            KeyRowSpec(
                keys = listOf(
                    charKey("q", if (showHints) "1" else null, listOf("1")),
                    charKey("w", if (showHints) "2" else null, listOf("2")),
                    charKey("e", if (showHints) "3" else null, listOf("3", "é", "è", "ê", "ë")),
                    charKey("r", if (showHints) "4" else null, listOf("4")),
                    charKey("t", if (showHints) "5" else null, listOf("5")),
                    charKey("y", if (showHints) "6" else null, listOf("6", "ý", "ÿ")),
                    charKey("u", if (showHints) "7" else null, listOf("7", "ú", "ù", "û", "ü")),
                    charKey("i", if (showHints) "8" else null, listOf("8", "í", "ì", "î", "ï")),
                    charKey("o", if (showHints) "9" else null, listOf("9", "ó", "ò", "ô", "ö", "ø")),
                    charKey("p", if (showHints) "0" else null, listOf("0"))
                )
            ),
            // Centered 9-key Gboard proportions (adaptive hitbox still extends into the 0.5u side margins for A & L)
            KeyRowSpec(
                keys = listOf(
                    charKey("a", null, listOf("à", "á", "â", "ä", "ã", "å", "æ")),
                    charKey("s", null, listOf("ß", "ś", "š")),
                    charKey("d", null, listOf("ð")),
                    charKey("f"),
                    charKey("g"),
                    charKey("h"),
                    charKey("j"),
                    charKey("k"),
                    charKey("l", null, listOf("ł"))
                ),
                horizontalInsetWeight = 0.5f
            ),
            KeyRowSpec(
                keys = listOf(
                    KeySpec("SHIFT", "", weight = 1.28f, role = KeyRole.SHIFT),
                    charKey("z", null, listOf("ž", "ź", "ż")),
                    charKey("x"),
                    charKey("c", null, listOf("ç", "ć", "č")),
                    charKey("v"),
                    charKey("b"),
                    charKey("n", null, listOf("ñ", "ń")),
                    charKey("m"),
                    KeySpec("DEL", "", weight = 1.28f, role = KeyRole.DELETE)
                )
            ),
            KeyRowSpec(
                keys = listOf(
                    KeySpec("MODE_SYM", "?123", weight = 1.25f, role = KeyRole.MODE_SYMBOLS),
                    KeySpec("EMOJI", "", weight = 0.95f, role = KeyRole.MODE_EMOJI),
                    KeySpec("COMMA", ",", weight = 0.85f, role = KeyRole.COMMA),
                    KeySpec("SPACE", "LocalKey", weight = 4.5f, role = KeyRole.SPACE),
                    KeySpec("PERIOD", ".", alternates = listOf(",", "?", "!", ":", ";", "'", "\"", "/"), weight = 0.95f, role = KeyRole.PERIOD),
                    KeySpec("ENTER", "", weight = 1.5f, role = KeyRole.ENTER)
                )
            )
        )
        return if (includeNumberRow) listOf(numberRow) + letterRows else letterRows
    }

    val symbols1Rows: List<KeyRowSpec> = listOf(
        numberRow,
        KeyRowSpec(
            keys = listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/").map {
                when (it) {
                    "$" -> charKey("$", alts = listOf("₹", "€", "£", "¥"))
                    else -> charKey(it)
                }
            }
        ),
        KeyRowSpec(
            keys = listOf(
                KeySpec("MODE_SYM_ALT", "=\\<", weight = 1.5f, role = KeyRole.MODE_SYMBOLS_ALT),
                charKey("*"),
                charKey("\""),
                charKey("'"),
                charKey(":"),
                charKey(";"),
                charKey("!"),
                charKey("?"),
                KeySpec("DEL", "", weight = 1.5f, role = KeyRole.DELETE)
            )
        ),
        KeyRowSpec(
            keys = listOf(
                KeySpec("MODE_ABC", "ABC", weight = 1.35f, role = KeyRole.MODE_ABC),
                KeySpec("EMOJI", "", weight = 1.0f, role = KeyRole.MODE_EMOJI),
                charKey(",", weight = 0.9f),
                KeySpec("SPACE", "Space", weight = 4.25f, role = KeyRole.SPACE),
                charKey(".", weight = 0.9f),
                KeySpec("ENTER", "", weight = 1.6f, role = KeyRole.ENTER)
            )
        )
    )

    val symbols2Rows: List<KeyRowSpec> = listOf(
        KeyRowSpec(keys = listOf("~", "`", "|", "•", "√", "π", "÷", "×", "§", "Δ").map { charKey(it) }),
        KeyRowSpec(keys = listOf("₹", "€", "£", "¥", "^", "°", "=", "{", "}", "\\").map { charKey(it) }),
        KeyRowSpec(
            keys = listOf(
                KeySpec("MODE_SYM", "?123", weight = 1.5f, role = KeyRole.MODE_SYMBOLS),
                charKey("%"),
                charKey("©"),
                charKey("®"),
                charKey("™"),
                charKey("✓"),
                charKey("["),
                charKey("]"),
                KeySpec("DEL", "", weight = 1.5f, role = KeyRole.DELETE)
            )
        ),
        KeyRowSpec(
            keys = listOf(
                KeySpec("MODE_ABC", "ABC", weight = 1.35f, role = KeyRole.MODE_ABC),
                charKey("<", weight = 1.0f),
                charKey(">", weight = 0.9f),
                KeySpec("SPACE", "Space", weight = 4.25f, role = KeyRole.SPACE),
                charKey(".", weight = 0.9f),
                KeySpec("ENTER", "", weight = 1.6f, role = KeyRole.ENTER)
            )
        )
    )

    val numpadRows: List<KeyRowSpec> = listOf(
        KeyRowSpec(
            keys = listOf(
                charKey("-", alts = listOf("(", ")", "/"), weight = 0.85f),
                charKey("1"),
                charKey("2"),
                charKey("3"),
                KeySpec("DEL", "", weight = 0.95f, role = KeyRole.DELETE)
            )
        ),
        KeyRowSpec(
            keys = listOf(
                charKey("+", weight = 0.85f),
                charKey("4"),
                charKey("5"),
                charKey("6"),
                KeySpec("SPACE", "Space", weight = 0.95f, role = KeyRole.SPACE)
            )
        ),
        KeyRowSpec(
            keys = listOf(
                charKey("*", alts = listOf("#", "/"), weight = 0.85f),
                charKey("7"),
                charKey("8"),
                charKey("9"),
                charKey("#", weight = 0.95f)
            )
        ),
        KeyRowSpec(
            keys = listOf(
                KeySpec("MODE_ABC", "ABC", weight = 0.85f, role = KeyRole.MODE_ABC),
                charKey(","),
                charKey("0", alts = listOf("+")),
                charKey("."),
                KeySpec("ENTER", "", weight = 0.95f, role = KeyRole.ENTER)
            )
        )
    )

    fun isNumericEditor(info: EditorInfo?): Boolean {
        if (info == null) return false
        val cls = info.inputType and InputType.TYPE_MASK_CLASS
        return cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE
    }
}
