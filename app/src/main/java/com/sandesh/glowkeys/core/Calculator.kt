package com.sandesh.glowkeys.core

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Exact decimal calculator. Supports + − × ÷ ^ %, brackets and implied multiplication.
 * `200 + 10%` adds ten percent of 200, as a pocket calculator does.
 */
object Calculator {
    private val PRECISION = MathContext(24, RoundingMode.HALF_EVEN)
    private const val MAX_LENGTH = 200

    class CalcException(message: String) : Exception(message)

    /** The value of [expression], or null when it is incomplete or invalid. */
    fun evaluate(expression: String): BigDecimal? = try {
        evaluateOrThrow(expression)
    } catch (_: CalcException) {
        null
    }

    fun evaluateOrThrow(expression: String): BigDecimal {
        if (expression.length > MAX_LENGTH) throw CalcException("Too long")
        return try {
            Parser(normalise(expression)).parse()
        } catch (_: ArithmeticException) {
            throw CalcException("Out of range")
        }
    }

    /** Plain digits for everyday sizes, scientific notation beyond that. */
    fun format(value: BigDecimal): String {
        val v = value.round(MathContext(12, RoundingMode.HALF_UP)).stripTrailingZeros()
        if (v.signum() == 0) return "0"
        val magnitude = v.precision() - v.scale()
        return if (magnitude in -6..15) v.toPlainString() else v.toString()
    }

    /**
     * Finds a sum typed just before the cursor, such as `12*4=`. Requires the trailing `=`
     * so dates and phone numbers never turn into answers.
     */
    fun inlineResult(textBeforeCursor: String): String? {
        val match = INLINE.find(textBeforeCursor) ?: return null
        val body = match.groupValues[1].trim()
        if (body.none { it in "+-−*×x/÷^%" }) return null
        return evaluate(body)?.let(::format)
    }

    private val INLINE = Regex("""(?:^|\s)((?:[\d.,(\-−√][\d.,()+\-−*×x/÷^%√ ]*))=$""")

    private fun normalise(s: String) = buildString {
        for (c in s) when (c) {
            '×', 'x', 'X' -> append('*')
            '÷' -> append('/')
            '−', '–' -> append('-')
            ',', ' ' -> Unit
            else -> append(c)
        }
    }

    private class Parser(private val s: String) {
        private var i = 0
        private var depth = 0

        /** A percentage keeps its marker, so `a + b%` can be told from `a + b`. */
        private class Term(val value: BigDecimal, val percent: Boolean)

        fun parse(): BigDecimal {
            val v = sum()
            if (i != s.length) throw CalcException("Unexpected ${s[i]}")
            return v
        }

        private fun sum(): BigDecimal {
            var left = product().let { if (it.percent) hundredth(it.value) else it.value }
            while (i < s.length && (s[i] == '+' || s[i] == '-')) {
                val op = s[i++]
                val t = product()
                val right = if (t.percent) left.multiply(hundredth(t.value), PRECISION) else t.value
                left = if (op == '+') left.add(right, PRECISION) else left.subtract(right, PRECISION)
            }
            return left
        }

        private fun product(): Term {
            val first = unary()
            var left = first
            while (i < s.length) {
                val c = s[i]
                val implied = c == '(' || c == '√'
                if (c != '*' && c != '/' && !implied) break
                if (!implied) i++
                val right = plain(unary())
                val l = plain(left)
                left = Term(
                    if (c == '/') {
                        if (right.signum() == 0) throw CalcException("Can't divide by zero")
                        l.divide(right, PRECISION)
                    } else {
                        l.multiply(right, PRECISION)
                    },
                    false,
                )
            }
            return left
        }

        private fun plain(t: Term) = if (t.percent) hundredth(t.value) else t.value
        private fun hundredth(v: BigDecimal) = v.movePointLeft(2)

        private fun unary(): Term {
            if (++depth > 100) throw CalcException("Too complex")
            try {
                if (i < s.length && s[i] == '-') {
                    i++
                    val t = unary()
                    return Term(t.value.negate(), t.percent)
                }
                if (i < s.length && s[i] == '+') {
                    i++
                    return unary()
                }
                return power()
            } finally {
                depth--
            }
        }

        private fun power(): Term {
            var v = atom()
            if (i < s.length && s[i] == '^') {
                i++
                val e = unary()
                val exponent = plain(e).stripTrailingZeros()
                if (exponent.scale() > 0 || exponent.abs() > BigDecimal(999)) throw CalcException("Use a whole power up to 999")
                if (v.signum() == 0 && exponent.signum() < 0) throw CalcException("Can't divide by zero")
                v = v.pow(exponent.toInt(), PRECISION)
            }
            if (i < s.length && s[i] == '%') {
                i++
                return Term(v, true)
            }
            return Term(v, false)
        }

        private fun atom(): BigDecimal {
            if (i >= s.length) throw CalcException("Incomplete")
            if (s[i] == '√') {
                i++
                val v = atom()
                if (v.signum() < 0) throw CalcException("No real root")
                return v.sqrt()
            }
            if (s[i] == '(') {
                i++
                val v = sum()
                // A missing final bracket is forgiven, so results show while typing.
                if (i < s.length) {
                    if (s[i] != ')') throw CalcException("Unexpected ${s[i]}")
                    i++
                }
                return v
            }
            val start = i
            while (i < s.length && (s[i].isAsciiDigit() || s[i] == '.')) i++
            return s.substring(start, i).takeIf { t -> t.any { it.isAsciiDigit() } }?.toBigDecimalOrNull() ?: throw CalcException("Incomplete")
        }

        private fun Char.isAsciiDigit() = this in '0'..'9'

        /** Newton's method; BigDecimal.sqrt needs a newer Android than our minimum. */
        private fun BigDecimal.sqrt(): BigDecimal {
            if (signum() == 0) return this
            var x = BigDecimal.ONE.movePointRight((precision() - scale()) / 2)
            val half = BigDecimal("0.5")
            repeat(60) {
                val next = x.add(divide(x, PRECISION), PRECISION).multiply(half, PRECISION)
                if (next.compareTo(x) == 0) return next
                x = next
            }
            return x
        }
    }
}

/** The calculator panel's keys and display, separate from any UI. */
class CalculatorState {
    var expression = ""
        private set
    var error: String? = null
        private set
    private var showingResult = false
    val history = ArrayDeque<Pair<String, String>>()

    /** A live answer while typing; blank until there is something to work out. */
    val preview: String
        get() = if (showingResult || expression.none { it in OPERATORS }) "" else Calculator.evaluate(expression)?.let(Calculator::format).orEmpty()

    /** What the insert button puts into the text field. */
    val answer: String? get() = Calculator.evaluate(expression)?.let(Calculator::format)

    fun press(key: String) {
        error = null
        when (key) {
            "C" -> { expression = ""; showingResult = false }
            "⌫" -> { expression = expression.dropLast(1); showingResult = false }
            "=" -> equals()
            else -> append(key)
        }
    }

    private fun append(key: String) {
        val c = key.single()
        val operator = c in "+−×÷^%"
        // After "=", a digit starts a new sum and an operator carries on from the answer.
        if (showingResult && !operator) expression = ""
        showingResult = false
        if (expression.length >= 100) return
        val last = expression.lastOrNull()
        when {
            c == '.' && expression.takeLastWhile { it.isDigit() || it == '.' }.contains('.') -> return
            c in "+×÷^%" && (last == null || last == '(') -> return
            // Typing a second operator replaces the first, but "×−" is a valid negative.
            c in "+−×÷^" && last != null && last in "+−×÷^" && !(c == '−' && last in "×÷^") -> expression = expression.dropLast(1)
        }
        expression += c
    }

    private fun equals() {
        if (expression.isEmpty()) return
        try {
            val result = Calculator.format(Calculator.evaluateOrThrow(expression))
            if (result != expression) {
                history.addFirst(expression to result)
                while (history.size > 20) history.removeLast()
            }
            // The display uses the same minus sign as the keys.
            expression = result.replace('-', '−')
            showingResult = true
        } catch (e: Calculator.CalcException) {
            error = e.message
        }
    }

    fun load(value: String) { expression = value.replace('-', '−'); showingResult = false; error = null }

    private companion object { const val OPERATORS = "+−×÷^%√(" }
}
