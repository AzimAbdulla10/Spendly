package com.example.spendly.data.db

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.spendly.data.RateSource
import com.example.spendly.data.model.Category
import com.example.spendly.data.model.Transaction
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class TransactionDaoTest {
    private val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, SpendlyDatabase::class.java).build()
    private val dao = db.transactionDao()
    private val day = LocalDate.of(2026, 11, 20)

    @After
    fun close() = db.close()

    private suspend fun saved(rateSource: String) = dao.insertTransaction(
        Transaction(amount = 150.0, currency = "AED", merchant = "", category = Category.FOOD, date = day, rate = 25.0, rateCurrency = "INR", rateSource = rateSource)
    )

    @Test
    fun settleRate_replacesAGuess() = runBlocking {
        val id = saved(RateSource.ESTIMATED)
        dao.settleRate(id, 25.6, "INR", currency = "AED", date = day)

        val row = dao.getById(id)!!
        assertEquals(25.6, row.rate!!, 0.0)
        assertEquals(RateSource.FETCHED, row.rateSource)
    }

    @Test
    fun settleRate_leavesARateTypedSinceTheFetchStarted() = runBlocking {
        val id = saved(RateSource.MANUAL)
        dao.settleRate(id, 25.6, "INR", currency = "AED", date = day)

        assertEquals(25.0, dao.getById(id)!!.rate!!, 0.0)
        assertEquals(RateSource.MANUAL, dao.getById(id)!!.rateSource)
    }

    @Test
    fun settleRate_leavesAnExpenseMovedToAnotherCurrencyOrDay() = runBlocking {
        val id = saved(RateSource.ESTIMATED)
        dao.settleRate(id, 25.6, "INR", currency = "USD", date = day)
        dao.settleRate(id, 25.6, "INR", currency = "AED", date = day.minusDays(1))

        assertEquals(RateSource.ESTIMATED, dao.getById(id)!!.rateSource)
    }
}
