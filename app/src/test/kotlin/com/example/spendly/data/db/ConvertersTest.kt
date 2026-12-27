package com.example.spendly.data.db

import com.example.spendly.data.model.Category
import com.example.spendly.data.model.Cycle
import com.example.spendly.data.model.PaidBy
import com.example.spendly.data.model.SubscriptionStatus
import com.example.spendly.data.model.TransactionSource
import com.example.spendly.data.model.TransactionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConvertersTest {
    private val converters = Converters()

    @Test
    fun knownNames_readBackAsStored() {
        assertEquals(Category.GROCERIES, converters.fromCategory("GROCERIES"))
        assertEquals(TransactionSource.SMS, converters.fromSource("SMS"))
        assertEquals(TransactionStatus.CONFIRMED, converters.fromStatus("CONFIRMED"))
        assertNull(converters.fromCategory(null))
    }

    @Test
    fun unknownNames_fallBackInsteadOfCrashing() {
        assertEquals(Category.OTHER, converters.fromCategory("PETS"))
        assertEquals(TransactionSource.MANUAL, converters.fromSource("BANK_API"))
        assertEquals(TransactionStatus.NEEDS_REVIEW, converters.fromStatus("ARCHIVED"))
    }

    @Test
    fun subscriptionNames_readBackAndFallBackSafely() {
        assertEquals(Cycle.YEARLY, converters.fromCycle("YEARLY"))
        assertEquals(PaidBy.CREDIT_CARD, converters.fromPaidBy("CREDIT_CARD"))
        assertEquals(SubscriptionStatus.TO_CANCEL, converters.fromSubscriptionStatus("TO_CANCEL"))
        // Monthly, asked before adding, and still reminded
        assertEquals(Cycle.MONTHLY, converters.fromCycle("FORTNIGHTLY"))
        assertEquals(PaidBy.OTHER, converters.fromPaidBy("WALLET"))
        assertEquals(SubscriptionStatus.ACTIVE, converters.fromSubscriptionStatus("PAUSED"))
        assertEquals("DAYS", converters.toCycle(Cycle.DAYS))
    }
}
