package com.example.spendly.data

/** The one place a currency code becomes the symbol shown in front of an amount. */
fun currencySymbol(code: String): String = when (code) {
    "INR" -> "\u20B9"
    "USD", "CAD", "AUD", "SGD" -> "$"
    "EUR" -> "\u20AC"
    "GBP" -> "\u00A3"
    "JPY" -> "\u00A5"
    else -> "$code "
}

/** The symbol for an amount in another currency than the display one: a dollar says which dollar. */
fun foreignSymbol(code: String): String = currencySymbol(code).let { if (it == "$") "$code " else it }

/**
 * A sum of money, with floating-point dust tidied away: 10.1 + 10.2 + 10.2 comes to
 * 30.499999999999996, which a whole-rupee figure would show as 30 instead of 31. Rounding to six
 * places keeps every real amount and fixes the halves.
 */
fun <T> Iterable<T>.sumMoney(selector: (T) -> Double): Double =
    java.math.BigDecimal(sumOf(selector)).setScale(6, java.math.RoundingMode.HALF_UP).toDouble()
