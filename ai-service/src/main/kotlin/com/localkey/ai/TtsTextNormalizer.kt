package com.localkey.ai

/**
 * Normalizes input text before TTS phonemization (Kokoro-82M / Piper / fallback TTS)
 * so contractions, smart quotes, units, and pronounceable tech acronyms sound natural
 * instead of being spelled out letter-by-letter.
 */
object TtsTextNormalizer {

    private val PRONOUNCEABLE_ACRONYMS = mapOf(
        "RAM" to "ram",
        "VRAM" to "vee ram",
        "BIOS" to "bios",
        "OLED" to "oled",
        "AMOLED" to "amoled",
        "WIFI" to "wi fi",
        "WI-FI" to "wi fi",
        "GIF" to "gif",
        "ROM" to "rom",
        "SIM" to "sim",
        "PIN" to "pin",
        "LAN" to "lan",
        "WAN" to "wan",
        "NASA" to "nasa",
        "JSON" to "jason"
    )

    private val UNIT_EXPANSIONS = mapOf(
        "TB" to ("terabyte" to "terabytes"),
        "GB" to ("gigabyte" to "gigabytes"),
        "MB" to ("megabyte" to "megabytes"),
        "KB" to ("kilobyte" to "kilobytes"),
        "GHz" to ("gigahertz" to "gigahertz"),
        "MHz" to ("megahertz" to "megahertz"),
        "ms" to ("millisecond" to "milliseconds"),
        "fps" to ("frame per second" to "frames per second")
    )

    private val SPACED_CONTRACTION_REGEX = Regex(
        "\\b([A-Za-z]+)\\s*'\\s*(ll|re|ve|m|d|s|t)\\b",
        RegexOption.IGNORE_CASE
    )
    private val N_SPACE_T_REGEX = Regex("\\b([A-Za-z]+)\\s+n\\s*'\\s*t\\b", RegexOption.IGNORE_CASE)
    private val NUMBER_UNIT_REGEX = Regex(
        "\\b(\\d+(?:\\.\\d+)?)\\s*(TB|GB|MB|KB|GHz|MHz|ms|fps)\\b"
    )
    private val WI_FI_MIXED_REGEX = Regex("\\bWi-?Fi\\b", RegexOption.IGNORE_CASE)
    private val ACRONYM_REGEX = Regex("\\b(RAM|VRAM|BIOS|OLED|AMOLED|WIFI|GIF|ROM|SIM|PIN|LAN|WAN|NASA|JSON)\\b")
    private val CODE_TICK_REGEX = Regex("`([^`]+)`")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    fun normalizeTtsText(rawText: String): String {
        if (rawText.isBlank()) return ""

        var text = rawText.trim()

        // 1. Normalize curly quotes/apostrophes & dashes
        text = text
            .replace('\u2019', '\'')
            .replace('\u2018', '\'')
            .replace('\u201C', '"')
            .replace('\u201D', '"')
            .replace("\u2014", ", ")
            .replace("\u2013", ", ")

        // 2. Strip simple markdown ticks/asterisks
        text = CODE_TICK_REGEX.replace(text, "$1").replace("**", "")

        // 3. Collapse spaced contractions ("i ' ll" -> "I'll", "don ' t" -> "don't")
        text = N_SPACE_T_REGEX.replace(text) { m -> "${m.groupValues[1]}n't" }
        text = SPACED_CONTRACTION_REGEX.replace(text) { m ->
            val stem = m.groupValues[1]
            val suffix = m.groupValues[2].lowercase()
            val normalizedStem = if (stem.equals("i", ignoreCase = true)) "I" else stem
            "$normalizedStem'$suffix"
        }

        // 4. Normalize lowercase "i'll", "i'm", "i've", "i'd" -> "I'll", etc.
        text = Regex("\\bi'(ll|m|ve|d)\\b").replace(text) { m -> "I'${m.groupValues[1]}" }

        // 5. Expand number + storage/tech units ("23.6 GB" -> "23.6 gigabytes")
        text = NUMBER_UNIT_REGEX.replace(text) { m ->
            val numberStr = m.groupValues[1]
            val unitKey = m.groupValues[2]
            val pair = UNIT_EXPANSIONS[unitKey] ?: return@replace m.value
            val isSingular = numberStr == "1" || numberStr == "1.0"
            "$numberStr ${if (isSingular) pair.first else pair.second}"
        }

        // 6. Rewrite WiFi / Wi-Fi (mixed case) and uppercase pronounceable acronyms
        text = WI_FI_MIXED_REGEX.replace(text, "wi fi")
        text = ACRONYM_REGEX.replace(text) { m ->
            PRONOUNCEABLE_ACRONYMS[m.value] ?: m.value
        }

        // 7. Collapse extra spaces
        return MULTI_SPACE_REGEX.replace(text, " ").trim()
    }
}
