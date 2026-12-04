package com.localkey.ime.layout

enum class KeyboardPage {
    QWERTY,
    SYMBOLS_1,
    SYMBOLS_2,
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

data class EmojiCategory(
    val id: String,
    val label: String,
    val emojis: List<String>
)

object KeyboardLayouts {

    private fun charKey(
        ch: String,
        hint: String? = null,
        alts: List<String> = emptyList(),
        weight: Float = 1f
    ) = KeySpec(id = ch, label = ch, hint = hint, alternates = alts, weight = weight, role = KeyRole.CHAR)

    val qwertyRows: List<List<KeySpec>> = listOf(
        listOf(
            charKey("q", "1", listOf("1")),
            charKey("w", "2", listOf("2")),
            charKey("e", "3", listOf("3", "é", "è", "ê", "ë")),
            charKey("r", "4", listOf("4")),
            charKey("t", "5", listOf("5")),
            charKey("y", "6", listOf("6", "ý", "ÿ")),
            charKey("u", "7", listOf("7", "ú", "ù", "û", "ü")),
            charKey("i", "8", listOf("8", "í", "ì", "î", "ï")),
            charKey("o", "9", listOf("9", "ó", "ò", "ô", "ö", "ø")),
            charKey("p", "0", listOf("0"))
        ),
        listOf(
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
        listOf(
            KeySpec("SHIFT", "⇧", weight = 1.45f, role = KeyRole.SHIFT),
            charKey("z", null, listOf("ž", "ź", "ż")),
            charKey("x"),
            charKey("c", null, listOf("ç", "ć", "č")),
            charKey("v"),
            charKey("b"),
            charKey("n", null, listOf("ñ", "ń")),
            charKey("m"),
            KeySpec("DEL", "⌫", weight = 1.45f, role = KeyRole.DELETE)
        ),
        listOf(
            KeySpec("MODE_SYM", "?123", weight = 1.35f, role = KeyRole.MODE_SYMBOLS),
            KeySpec("EMOJI", "☺", weight = 1.0f, role = KeyRole.MODE_EMOJI),
            KeySpec("COMMA", ",", weight = 0.9f, role = KeyRole.COMMA),
            KeySpec("SPACE", "LocalKey", weight = 4.0f, role = KeyRole.SPACE),
            KeySpec("PERIOD", ".", alternates = listOf(",", "?", "!", ":", ";", "'", "\"", "/"), weight = 0.9f, role = KeyRole.PERIOD),
            KeySpec("ENTER", "↵", weight = 1.5f, role = KeyRole.ENTER)
        )
    )

    val symbols1Rows: List<List<KeySpec>> = listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").map { charKey(it) },
        listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/").map {
            when (it) {
                "$" -> charKey("$", alts = listOf("₹", "€", "£", "¥"))
                else -> charKey(it)
            }
        },
        listOf(
            KeySpec("MODE_SYM_ALT", "=\\<", weight = 1.45f, role = KeyRole.MODE_SYMBOLS_ALT),
            charKey("*"),
            charKey("\""),
            charKey("'"),
            charKey(":"),
            charKey(";"),
            charKey("!"),
            charKey("?"),
            KeySpec("DEL", "⌫", weight = 1.45f, role = KeyRole.DELETE)
        ),
        listOf(
            KeySpec("MODE_ABC", "ABC", weight = 1.35f, role = KeyRole.MODE_ABC),
            KeySpec("EMOJI", "☺", weight = 1.0f, role = KeyRole.MODE_EMOJI),
            charKey(",", weight = 0.9f),
            KeySpec("SPACE", "Space", weight = 4.0f, role = KeyRole.SPACE),
            charKey(".", weight = 0.9f),
            KeySpec("ENTER", "↵", weight = 1.5f, role = KeyRole.ENTER)
        )
    )

    val symbols2Rows: List<List<KeySpec>> = listOf(
        listOf("~", "`", "|", "•", "√", "π", "÷", "×", "§", "Δ").map { charKey(it) },
        listOf("₹", "€", "£", "¥", "^", "°", "=", "{", "}", "\\").map { charKey(it) },
        listOf(
            KeySpec("MODE_SYM", "?123", weight = 1.45f, role = KeyRole.MODE_SYMBOLS),
            charKey("%"),
            charKey("©"),
            charKey("®"),
            charKey("™"),
            charKey("✓"),
            charKey("["),
            charKey("]"),
            KeySpec("DEL", "⌫", weight = 1.45f, role = KeyRole.DELETE)
        ),
        listOf(
            KeySpec("MODE_ABC", "ABC", weight = 1.35f, role = KeyRole.MODE_ABC),
            charKey("<", weight = 1.0f),
            charKey(">", weight = 0.9f),
            KeySpec("SPACE", "Space", weight = 4.0f, role = KeyRole.SPACE),
            charKey(".", weight = 0.9f),
            KeySpec("ENTER", "↵", weight = 1.5f, role = KeyRole.ENTER)
        )
    )

    val emojiCategories: List<EmojiCategory> = listOf(
        EmojiCategory(
            id = "smileys",
            label = "😀",
            emojis = listOf(
                "😀", "😁", "😂", "🤣", "😊", "😇", "🙂", "😉",
                "😍", "🥰", "😘", "😋", "😎", "🤩", "🥳", "🤔",
                "🤨", "😐", "🙄", "😌", "😴", "😅", "😭", "😤",
                "🤯", "😳", "🥺", "😬", "🫠", "🫡", "🤗", "🤭"
            )
        ),
        EmojiCategory(
            id = "gestures",
            label = "👍",
            emojis = listOf(
                "👍", "👎", "👌", "🤌", "✌️", "🤞", "🤟", "🤘",
                "👏", "🙌", "🤝", "🙏", "💪", "🫶", "👋", "🤚",
                "☝️", "👆", "👇", "👈", "👉", "✍️", "👀", "🧠"
            )
        ),
        EmojiCategory(
            id = "hearts",
            label = "❤️",
            emojis = listOf(
                "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍",
                "💔", "❤️‍🔥", "💕", "💖", "✨", "🔥", "⭐", "🌟",
                "💯", "🎉", "🎊", "🏆", "✅", "❌", "⚡", "💡"
            )
        ),
        EmojiCategory(
            id = "tech",
            label = "📱",
            emojis = listOf(
                "📱", "💻", "⌨️", "🤖", "🎙️", "🔊", "🔒", "🛡️",
                "📄", "📌", "📅", "⏰", "🚀", "☕", "🍕", "🎵",
                "🎧", "📷", "🌍", "🏠", "🚗", "✈️", "🇮🇳", "🇯🇵"
            )
        )
    )
}
