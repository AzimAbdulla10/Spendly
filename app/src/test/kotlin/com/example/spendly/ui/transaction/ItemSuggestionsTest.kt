package com.example.spendly.ui.transaction

import com.example.spendly.data.model.Category
import com.example.spendly.data.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ItemSuggestionsTest {
    private fun bought(item: String, amount: Double) =
        Transaction(amount = amount, currency = "INR", merchant = "", category = Category.FOOD, date = LocalDate.of(2026, 12, 1), item = item)

    // Newest first, as the app keeps them
    private val past = listOf(
        bought("Filter coffee", 40.0),
        bought("Masala dosa", 90.0),
        bought("masala dosa ", 80.0),
        bought("Bus", 20.0),
        bought("", 500.0)
    )

    @Test
    fun nothingTyped_offersTheMostBoughtWithItsLatestAmount() {
        val offered = suggestItems(past, "")
        assertEquals(listOf("Masala dosa", "Filter coffee", "Bus"), offered.map { it.item })
        assertEquals(90.0, offered.first().amount, 0.0)
    }

    @Test
    fun typing_matchesTheStartOfAnyWord() {
        assertEquals(listOf("Filter coffee"), suggestItems(past, "Cof").map { it.item })
        assertEquals(listOf("Masala dosa"), suggestItems(past, "mas").map { it.item })
        assertTrue(suggestItems(past, "osa").isEmpty())
    }

    @Test
    fun category_comesFromTheItemsOwnWords() {
        assertEquals(Category.TRANSPORT, guessCategory(emptyList(), "Uber to work"))
        assertEquals(Category.GROCERIES, guessCategory(emptyList(), "milk"))
        assertNull(guessCategory(emptyList(), "Birthday gift"))
        assertNull(guessCategory(emptyList(), "  "))
    }

    @Test
    fun category_fromLastTimeBeatsTheWords() {
        val before = listOf(bought("Uber to airport", 900.0).copy(category = Category.TRAVEL))
        assertEquals(Category.TRAVEL, guessCategory(before, "uber to airport "))
        assertEquals(Category.TRANSPORT, guessCategory(before, "Uber"))
    }
}
