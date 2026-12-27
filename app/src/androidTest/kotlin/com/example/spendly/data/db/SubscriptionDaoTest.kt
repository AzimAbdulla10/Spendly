package com.example.spendly.data.db

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.spendly.data.model.Category
import com.example.spendly.data.model.PaidBy
import com.example.spendly.data.model.Subscription
import com.example.spendly.data.model.Transaction
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class SubscriptionDaoTest {
    private val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, SpendlyDatabase::class.java).build()
    private val dao = db.subscriptionDao()
    private val day = LocalDate.of(2026, 12, 20)
    private val netflix = Subscription(uid = "netflix", name = "Netflix", amount = 649.0, currency = "INR", anchor = day, paidBy = PaidBy.OTHER)

    @After
    fun close() = db.close()

    @Test
    fun markRecorded_onlyMovesForward() = runBlocking {
        val id = dao.upsert(netflix)
        assertEquals(1, dao.markRecorded(id, day))
        assertEquals(0, dao.markRecorded(id, day))
        assertEquals(0, dao.markRecorded(id, day.minusMonths(1)))
        assertEquals(day, dao.byId(id)!!.lastRecorded)
        assertEquals(1, dao.markRecorded(id, day.plusMonths(1)))
    }

    @Test
    fun insertNew_skipsAUidAlreadyHere() = runBlocking {
        dao.upsert(netflix)
        val ids = dao.insertNew(listOf(netflix.copy(name = "Netflix again"), netflix.copy(uid = "spotify", name = "Spotify")))
        assertEquals(-1L, ids[0])
        assertEquals(listOf("Netflix", "Spotify"), dao.allOnce().map { it.name })
    }

    @Test
    fun deleteAll_leavesExpensesAlone() = runBlocking {
        dao.upsert(netflix)
        db.transactionDao().insertTransaction(Transaction(amount = 649.0, currency = "INR", merchant = "", category = Category.SUBSCRIPTIONS, date = day, item = "Netflix"))
        dao.deleteAll()
        assertEquals(0, dao.allOnce().size)
        assertEquals(1, db.transactionDao().getAllOnce().size)
    }
}
