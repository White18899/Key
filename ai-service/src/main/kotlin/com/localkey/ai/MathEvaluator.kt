package com.localkey.ai

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class MathEvalResult(
    val normalizedExpression: String,
    val value: Double,
    val formattedValue: String
)

/**
 * Deterministic offline math expression evaluator for instant (< 1ms) exact calculation
 * on expressions such as `15% of 240`, `(18 * 4.5) + sqrt(144)`, `2^10`, or `200 + 18%`.
 * Returns `null` for natural-language word problems so Qwen 3 can solve those instead.
 */
object MathEvaluator {

    private val PERCENT_OF_REGEX = Regex(
        """^\s*([-+]?\d+(?:\.\d+)?)\s*%\s*(?:of|\*)\s*([-+]?\d+(?:\.\d+)?)\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val PLUS_MINUS_PERCENT_REGEX = Regex(
        """^\s*([-+]?\d+(?:\.\d+)?)\s*([+-])\s*([-+]?\d+(?:\.\d+)?)\s*%\s*$"""
    )
    private val PURE_NUMBER_REGEX = Regex("""^\s*[-+]?\d+(?:\.\d+)?\s*$""")

    fun evaluate(rawQuery: String): MathEvalResult? {
        val cleaned = rawQuery.trim()
            .removePrefix("=")
            .removeSuffix("=")
            .replace('×', '*')
            .replace('÷', '/')
            .replace('−', '-')
            .replace(",", "")
            .trim()
        if (cleaned.isEmpty() || PURE_NUMBER_REGEX.matches(cleaned)) return null

        PERCENT_OF_REGEX.matchEntire(cleaned)?.let { m ->
            val pct = m.groupValues[1].toDoubleOrNull() ?: return null
            val base = m.groupValues[2].toDoubleOrNull() ?: return null
            val res = (pct / 100.0) * base
            return formatResult("${formatDouble(pct)}% of ${formatDouble(base)}", res)
        }

        PLUS_MINUS_PERCENT_REGEX.matchEntire(cleaned)?.let { m ->
            val base = m.groupValues[1].toDoubleOrNull() ?: return null
            val op = m.groupValues[2]
            val pct = m.groupValues[3].toDoubleOrNull() ?: return null
            val delta = base * (pct / 100.0)
            val res = if (op == "+") base + delta else base - delta
            return formatResult("${formatDouble(base)} $op ${formatDouble(pct)}%", res)
        }

        val parser = Parser(cleaned)
        val value = runCatching { parser.parseAll() }.getOrNull() ?: return null
        if (!value.isFinite()) return null
        return formatResult(cleaned, value)
    }

    private fun formatResult(expr: String, value: Double): MathEvalResult =
        MathEvalResult(
            normalizedExpression = expr,
            value = value,
            formattedValue = formatDouble(value)
        )

    fun formatDouble(value: Double): String {
        val roundedInt = round(value)
        if (abs(value - roundedInt) < 1e-10 && abs(value) < 1e15) {
            return roundedInt.toLong().toString()
        }
        return BigDecimal.valueOf(value)
            .setScale(8, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }

    private class Parser(private val input: String) {
        private var pos = 0

        fun parseAll(): Double? {
            val v = parseExpression() ?: return null
            skipSpaces()
            return if (pos == input.length) v else null
        }

        private fun parseExpression(): Double? {
            var left = parseTerm() ?: return null
            while (true) {
                skipSpaces()
                left = when {
                    match('+') -> left + (parseTerm() ?: return null)
                    match('-') -> left - (parseTerm() ?: return null)
                    else -> return left
                }
            }
        }

        private fun parseTerm(): Double? {
            var left = parsePower() ?: return null
            while (true) {
                skipSpaces()
                left = when {
                    match('*') -> left * (parsePower() ?: return null)
                    match('/') -> {
                        val denom = parsePower() ?: return null
                        if (abs(denom) < 1e-15) return null
                        left / denom
                    }
                    match('%') -> {
                        // Standalone percentage literal when not followed by operand, else modulo
                        skipSpaces()
                        if (pos < input.length && (input[pos].isDigit() || input[pos] == '(')) {
                            val rhs = parsePower() ?: return null
                            if (abs(rhs) < 1e-15) return null
                            left % rhs
                        } else {
                            left / 100.0
                        }
                    }
                    else -> return left
                }
            }
        }

        private fun parsePower(): Double? {
            val base = parseUnary() ?: return null
            skipSpaces()
            return if (match('^')) {
                val exp = parsePower() ?: return null
                base.pow(exp)
            } else {
                base
            }
        }

        private fun parseUnary(): Double? {
            skipSpaces()
            return when {
                match('+') -> parseUnary()
                match('-') -> parseUnary()?.let { -it }
                else -> parsePrimary()
            }
        }

        private fun parsePrimary(): Double? {
            skipSpaces()
            if (match('(')) {
                val inner = parseExpression() ?: return null
                skipSpaces()
                if (!match(')')) return null
                return inner
            }

            if (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) {
                val start = pos
                var seenDot = false
                while (pos < input.length) {
                    val c = input[pos]
                    if (c.isDigit()) {
                        pos++
                    } else if (c == '.' && !seenDot) {
                        seenDot = true
                        pos++
                    } else {
                        break
                    }
                }
                return input.substring(start, pos).toDoubleOrNull()
            }

            if (pos < input.length && input[pos].isLetter()) {
                val start = pos
                while (pos < input.length && input[pos].isLetter()) {
                    pos++
                }
                val ident = input.substring(start, pos).lowercase()
                skipSpaces()
                if (ident == "pi") return Math.PI
                if (ident == "e") return Math.E
                if (!match('(')) return null
                val arg = parseExpression() ?: return null
                skipSpaces()
                if (!match(')')) return null
                return when (ident) {
                    "sqrt" -> if (arg < 0) null else sqrt(arg)
                    "abs" -> abs(arg)
                    "sin" -> sin(Math.toRadians(arg))
                    "cos" -> cos(Math.toRadians(arg))
                    "tan" -> tan(Math.toRadians(arg))
                    "log" -> if (arg <= 0) null else log10(arg)
                    "ln" -> if (arg <= 0) null else ln(arg)
                    "round" -> round(arg)
                    else -> null
                }
            }

            return null
        }

        private fun skipSpaces() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        private fun match(ch: Char): Boolean {
            if (pos < input.length && input[pos] == ch) {
                pos++
                return true
            }
            return false
        }
    }
}
