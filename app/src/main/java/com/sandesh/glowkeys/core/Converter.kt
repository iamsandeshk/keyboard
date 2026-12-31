package com.sandesh.glowkeys.core

import java.math.BigDecimal
import java.math.MathContext

class MeasureUnit(val symbol: String, val name: String, val factor: String, val offset: String = "0")

/** Each unit is `base = value × factor + offset`. Factors are the exact legal definitions where one exists. */
enum class Quantity(val title: String, val units: List<MeasureUnit>) {
    LENGTH("Length", listOf(
        MeasureUnit("m", "Metres", "1"), MeasureUnit("cm", "Centimetres", "0.01"), MeasureUnit("mm", "Millimetres", "0.001"),
        MeasureUnit("km", "Kilometres", "1000"), MeasureUnit("in", "Inches", "0.0254"), MeasureUnit("ft", "Feet", "0.3048"),
        MeasureUnit("yd", "Yards", "0.9144"), MeasureUnit("mi", "Miles", "1609.344"),
    )),
    WEIGHT("Weight", listOf(
        MeasureUnit("kg", "Kilograms", "1"), MeasureUnit("g", "Grams", "0.001"), MeasureUnit("lb", "Pounds", "0.45359237"),
        MeasureUnit("oz", "Ounces", "0.028349523125"), MeasureUnit("t", "Tonnes", "1000"), MeasureUnit("quintal", "Quintals", "100"),
    )),
    TEMPERATURE("Temperature", listOf(
        MeasureUnit("°C", "Celsius", "1", "273.15"),
        MeasureUnit("°F", "Fahrenheit", "0.55555555555555555555555555", "255.37222222222222222222222"),
        MeasureUnit("K", "Kelvin", "1"),
    )),
    VOLUME("Volume", listOf(
        MeasureUnit("L", "Litres", "1"), MeasureUnit("ml", "Millilitres", "0.001"), MeasureUnit("cup", "US cups", "0.2365882365"),
        MeasureUnit("gal", "US gallons", "3.785411784"), MeasureUnit("UK gal", "UK gallons", "4.54609"),
    )),
    AREA("Area", listOf(
        MeasureUnit("m²", "Square metres", "1"), MeasureUnit("ft²", "Square feet", "0.09290304"),
        MeasureUnit("acre", "Acres", "4046.8564224"), MeasureUnit("ha", "Hectares", "10000"), MeasureUnit("km²", "Square kilometres", "1000000"),
    )),
    SPEED("Speed", listOf(
        MeasureUnit("km/h", "Kilometres per hour", "1"), MeasureUnit("m/s", "Metres per second", "3.6"),
        MeasureUnit("mph", "Miles per hour", "1.609344"), MeasureUnit("kn", "Knots", "1.852"),
    )),
    DATA("Data", listOf(
        MeasureUnit("MB", "Megabytes", "1"), MeasureUnit("KB", "Kilobytes", "0.001"), MeasureUnit("GB", "Gigabytes", "1000"),
        MeasureUnit("TB", "Terabytes", "1000000"), MeasureUnit("MiB", "Mebibytes", "1.048576"), MeasureUnit("GiB", "Gibibytes", "1073.741824"),
    )),
}

object Converter {
    fun convert(value: BigDecimal, from: MeasureUnit, to: MeasureUnit): BigDecimal {
        if (from === to) return value
        val base = value.multiply(BigDecimal(from.factor)).add(BigDecimal(from.offset))
        return base.subtract(BigDecimal(to.offset)).divide(BigDecimal(to.factor), MathContext.DECIMAL64)
    }

    /**
     * [rates] holds how many rupees one unit of each currency is worth, as typed by the user.
     * Returns null when a rate is missing: the app is offline and never guesses one.
     */
    fun currency(value: BigDecimal, from: String, to: String, rates: Map<String, BigDecimal>): BigDecimal? {
        fun rate(code: String) = if (code == "INR") BigDecimal.ONE else rates[code]?.takeIf { it.signum() > 0 }
        val f = rate(from) ?: return null
        val t = rate(to) ?: return null
        return value.multiply(f).divide(t, MathContext.DECIMAL64)
    }

    val CURRENCIES = listOf("INR", "USD", "EUR", "GBP", "AED", "SAR", "SGD", "AUD", "CAD", "JPY")

    /** Two decimals for money, up to six significant digits for measures. */
    fun format(value: BigDecimal, money: Boolean): String =
        if (money) value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
        else Calculator.format(value.round(MathContext(7)))
}
