package com.sandesh.glowkeys

import com.sandesh.glowkeys.core.Calculator
import com.sandesh.glowkeys.core.CalculatorState
import com.sandesh.glowkeys.core.Converter
import com.sandesh.glowkeys.core.Quantity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class CalculatorTest {
    private fun calc(s: String) = Calculator.evaluate(s)?.let(Calculator::format)

    @Test fun arithmetic() {
        mapOf(
            "2+3×4" to "14", "(2+3)×4" to "20", "0.1+0.2" to "0.3", "10÷4" to "2.5", "1÷3" to "0.333333333333", "2^10" to "1024", "−5+2" to "-3", "2×−3" to "-6",
            "−2^2" to "-4", "2^−1" to "0.5", "√16" to "4", "√2" to "1.41421356237", "2(3+4)" to "14", "1,00,000×2" to "200000", "8÷2÷2" to "2", "10−3−2" to "5",
            "(2+3" to "5", "999999×999999" to "999998000001", "√0.25" to "0.5",
        ).forEach { (sum, answer) -> assertEquals(sum, answer, calc(sum)) }
    }

    @Test fun percentagesWorkLikeAPocketCalculator() {
        mapOf("200+10%" to "220", "200−10%" to "180", "50%" to "0.5", "200×10%" to "20", "20÷50%" to "40", "100+10%+10%" to "121").forEach { (sum, answer) -> assertEquals(sum, answer, calc(sum)) }
    }

    @Test fun badSumsGiveNothing() {
        listOf("", "1÷0", "2+", "abc", "1..2", ")", "√(0−4)", "2^2.5", "0^−1", "(".repeat(150), "9^999^999").forEach { assertNull(it, calc(it)) }
    }

    @Test fun hugeAnswersStayShort() = assertEquals("1.60693804426E+60", calc("2^200"))

    @Test fun inlineSumsNeedAnEqualsSign() {
        assertEquals("48", Calculator.inlineResult("12*4="))
        assertEquals("1500", Calculator.inlineResult("Total is 3 x 500="))
        assertEquals("220", Calculator.inlineResult("200+10%="))
        listOf("12*4", "a=", "5=", "call 080-2345", "x=").forEach { assertNull(it, Calculator.inlineResult(it)) }
    }

    private fun press(vararg keys: String) = CalculatorState().apply { keys.forEach(::press) }

    @Test fun keypad() {
        press("1", "2", "×", "4", "=").run {
            assertEquals("48", expression)
            assertEquals(listOf("12×4" to "48"), history.toList())
            press("+"); press("2")
            assertEquals("48+2", expression)
            assertEquals("50", preview)
        }
        assertEquals("a digit after = starts again", "7", press("1", "+", "1", "=", "7").expression)
        assertEquals("a second operator replaces the first", "5×", press("5", "+", "×").expression)
        assertEquals("5×−2", press("5", "×", "−", "2").expression)
        assertEquals("1.5", press("1", ".", ".", "5").expression)
        assertEquals("an operator can't come first", "", press("×").expression)
        assertEquals("Can't divide by zero", press("5", "÷", "0", "=").error)
        assertEquals("", press("5", "C").expression)
        press("2", "−", "5", "=").run { press("×"); press("2"); assertEquals("-6", answer) }
    }

    @Test fun units() {
        fun convert(q: Quantity, v: String, a: String, b: String) =
            Converter.format(Converter.convert(BigDecimal(v), q.units.first { it.symbol == a }, q.units.first { it.symbol == b }), false)
        assertEquals("30.48", convert(Quantity.LENGTH, "1", "ft", "cm"))
        assertEquals("212", convert(Quantity.TEMPERATURE, "100", "°C", "°F"))
        assertEquals("-40", convert(Quantity.TEMPERATURE, "-40", "°F", "°C"))
        assertEquals("2.204623", convert(Quantity.WEIGHT, "1", "kg", "lb"))
        assertEquals("43560", convert(Quantity.AREA, "1", "acre", "ft²"))
    }

    @Test fun currencyNeedsTheUsersRate() {
        assertNull(Converter.currency(BigDecimal.TEN, "USD", "INR", emptyMap()))
        val rates = mapOf("USD" to BigDecimal(80), "EUR" to BigDecimal(100))
        assertEquals("800.00", Converter.format(Converter.currency(BigDecimal.TEN, "USD", "INR", rates)!!, true))
        assertEquals("8.00", Converter.format(Converter.currency(BigDecimal.TEN, "USD", "EUR", rates)!!, true))
    }
}
