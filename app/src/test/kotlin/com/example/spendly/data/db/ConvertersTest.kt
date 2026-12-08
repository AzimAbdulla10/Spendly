package com.example.spendly.data.db

import com.example.spendly.data.model.Category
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
}
