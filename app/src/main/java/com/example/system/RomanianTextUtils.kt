package com.example.system

import java.text.Normalizer
import kotlin.math.pow
import kotlin.math.sqrt

object RomanianTextUtils {

    /**
     * Generează o cheie de căutare fără diacritice și cu litere mici,
     * păstrând intact numele original pentru afișare (inclusiv emoji-uri și diacritice).
     */
    fun normalizeForSearch(input: String): String {
        val unified = input
            .replace('ş', 's').replace('Ş', 'S')
            .replace('ș', 's').replace('Ș', 'S')
            .replace('ţ', 't').replace('Ţ', 'T')
            .replace('ț', 't').replace('Ț', 'T')
        val decomposed = Normalizer.normalize(unified, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase()
            .trim()
    }

    /**
     * Evaluează expresii matematice simple sau în limba română (fără eval extern).
     * Returnează rezultatul formatat sau null dacă textul nu este un calcul valid.
     */
    fun tryEvaluateMath(rawInput: String): String? {
        val lower = normalizeForSearch(rawInput)
        val triggers = listOf("calculeaza", "cat face", "cat e", "cat este", "radical din")
        val hasTrigger = triggers.any { lower.startsWith(it) }
        val looksLikeExpr = Regex("^[0-9\\s+\\-*/^().,%]+$").matches(rawInput.trim()) &&
            rawInput.any { it in "+-*/^%" }

        if (!hasTrigger && !looksLikeExpr) return null

        var expr = lower
            .removePrefix("calculeaza")
            .removePrefix("cat face")
            .removePrefix("cat este")
            .removePrefix("cat e")
            .replace("plus", "+")
            .replace("minus", "-")
            .replace("inmultit cu", "*")
            .replace("ori", "*")
            .replace("impartit la", "/")
            .replace("la puterea", "^")
            .replace("radical din", "sqrt ")
            .replace("×", "*")
            .replace("÷", "/")
            .replace("=", "")
            .replace("?", "")
            .trim()

        // Suport pentru "15% din 380"
        val percentOfMatch = Regex("([0-9]+(?:[.,][0-9]+)?)\\s*%\\s*din\\s*([0-9]+(?:[.,][0-9]+)?)").find(expr)
        if (percentOfMatch != null) {
            val pct = percentOfMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
            val base = percentOfMatch.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return null
            val result = (pct / 100.0) * base
            return formatNumber(result)
        }

        // Suport pentru "sqrt 144"
        var invalidSqrt = false
        expr = expr.replace(Regex("sqrt\\s*(-?[0-9]+(?:[.,][0-9]+)?)")) { m ->
            val v = m.groupValues[1].replace(',', '.').toDoubleOrNull()
            if (v != null && v >= 0) {
                sqrt(v).toString()
            } else {
                invalidSqrt = true
                ""
            }
        }
        if (invalidSqrt) return null

        expr = expr.replace(',', '.').replace(" ", "")
        if (expr.isBlank() || !Regex("^[0-9+\\-*/^().%]+$").matches(expr)) return null

        // Înlocuim X% cu (X/100)
        expr = expr.replace(Regex("([0-9]+(?:\\.[0-9]+)?)%"), "($1/100)")

        return try {
            val value = ExpressionParser(expr).parse()
            if (value.isFinite()) formatNumber(value) else null
        } catch (_: Exception) {
            null
        }
    }

    private fun formatNumber(value: Double): String {
        return if (value % 1.0 == 0.0 && kotlin.math.abs(value) < 1e14) {
            value.toLong().toString()
        } else {
            String.format(java.util.Locale.forLanguageTag("ro-RO"), "%.4f", value)
                .trimEnd('0')
                .trimEnd(',')
        }
    }

    private class ExpressionParser(private val str: String) {
        private var pos = -1
        private var ch = 0

        private fun nextChar() {
            ch = if (++pos < str.length) str[pos].code else -1
        }

        private fun eat(charToEat: Int): Boolean {
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        fun parse(): Double {
            nextChar()
            val x = parseExpression()
            if (pos < str.length) throw IllegalArgumentException("Caracter neașteptat")
            return x
        }

        private fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                x = when {
                    eat('+'.code) -> x + parseTerm()
                    eat('-'.code) -> x - parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                x = when {
                    eat('*'.code) -> x * parseFactor()
                    eat('/'.code) -> {
                        val d = parseFactor()
                        if (d == 0.0) throw ArithmeticException("Împărțire la zero")
                        x / d
                    }
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            if (eat('+'.code)) return parseFactor()
            if (eat('-'.code)) return -parseFactor()
            var x: Double
            val startPos = pos
            if (eat('('.code)) {
                x = parseExpression()
                if (!eat(')'.code)) throw IllegalArgumentException("Paranteză neînchisă")
            } else if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                x = str.substring(startPos, pos).toDouble()
            } else {
                throw IllegalArgumentException("Expresie invalidă")
            }
            if (eat('^'.code)) x = x.pow(parseFactor())
            return x
        }
    }
}
