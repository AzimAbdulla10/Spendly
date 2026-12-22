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

/**
 * An amount as it's shown: the symbol, then the figure rounded to [decimals]. Rupees are grouped
 * the Indian way (1,13,511 and 12,50,000), everything else in thousands.
 */
fun formatMoney(symbol: String, amount: Double, decimals: Int = 0): String {
    val text = String.format("%,.${decimals}f", amount)
    if (symbol != "\u20B9") return symbol + text
    val marks = java.text.DecimalFormatSymbols.getInstance()
    val whole = if (decimals > 0) text.substringBeforeLast(marks.decimalSeparator) else text
    val digits = whole.filter { it.isDigit() }
    // The same up to 99,999
    if (digits.length <= 5) return symbol + text
    val lakhs = digits.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
    val sign = if (amount < 0) "-" else ""
    return symbol + sign + "$lakhs,${digits.takeLast(3)}".replace(',', marks.groupingSeparator) + text.removePrefix(whole)
}

/**
 * An amount while it's being typed: the same digits and point, with commas in the whole part,
 * grouped as [formatMoney] groups them for [symbol].
 */
fun groupTyped(symbol: String, typed: String): String {
    val whole = typed.substringBefore('.')
    if (whole.length <= 3) return typed
    val step = if (symbol == "\u20B9") 2 else 3
    val head = whole.dropLast(3).reversed().chunked(step).joinToString(",").reversed()
    return "$head,${whole.takeLast(3)}${typed.removePrefix(whole)}"
}
