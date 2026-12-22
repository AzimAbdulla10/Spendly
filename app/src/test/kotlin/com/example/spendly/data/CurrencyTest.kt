package com.example.spendly.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CurrencyTest {

    @Test
    fun rupees_areGroupedTheIndianWay() {
        assertEquals("\u20B90", formatMoney("\u20B9", 0.0))
        assertEquals("\u20B999,999", formatMoney("\u20B9", 99_999.0))
        assertEquals("\u20B91,00,000", formatMoney("\u20B9", 99_999.7))
        assertEquals("\u20B91,13,511", formatMoney("\u20B9", 113_511.0))
        assertEquals("\u20B912,50,000.50", formatMoney("\u20B9", 1_250_000.5, 2))
        assertEquals("\u20B91,23,45,678", formatMoney("\u20B9", 12_345_678.0))
        assertEquals("\u20B9-1,13,511", formatMoney("\u20B9", -113_511.0))
    }

    @Test
    fun otherCurrencies_areGroupedInThousands() {
        assertEquals("$113,511", formatMoney("$", 113_511.0))
        assertEquals("AED 1,250,000.50", formatMoney("AED ", 1_250_000.5, 2))
    }

    @Test
    fun typedAmounts_keepWhatWasTyped_withCommasInTheWholePart() {
        assertEquals("", groupTyped("\u20B9", ""))
        assertEquals("999", groupTyped("\u20B9", "999"))
        assertEquals("1,234", groupTyped("\u20B9", "1234"))
        assertEquals("1,23,456", groupTyped("\u20B9", "123456"))
        assertEquals("1,23,456.5", groupTyped("\u20B9", "123456.5"))
        assertEquals("1,234.", groupTyped("\u20B9", "1234."))
        assertEquals("12,34,56,789", groupTyped("\u20B9", "123456789"))
        assertEquals("123,456.50", groupTyped("$", "123456.50"))
    }
}
