package com.example.spendly.subscriptions

import com.example.spendly.data.model.Category
import com.example.spendly.data.model.Cycle
import com.example.spendly.data.model.PaidBy
import com.example.spendly.data.model.Subscription
import com.example.spendly.data.model.Transaction
import com.example.spendly.data.model.TransactionSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SuggestionsTest {
    private val today = LocalDate.of(2026, 12, 25)
    private fun d(m: Int, day: Int, y: Int = 2026) = LocalDate.of(y, m, day)

    private fun sms(merchant: String, amount: Double, vararg dates: LocalDate) = dates.map {
        Transaction(amount = amount, currency = "INR", merchant = merchant, category = Category.ENTERTAINMENT, date = it, source = TransactionSource.SMS)
    }

    private fun typed(item: String, amount: Double, vararg dates: LocalDate) = dates.map {
        Transaction(amount = amount, currency = "INR", merchant = "", item = item, category = Category.HEALTH, date = it)
    }

    @Test
    fun threeMonthlySmsCharges_lookLikeASubscription() {
        val s = suggestSubscriptions(sms("Netflix", 649.0, d(10, 20), d(11, 20), d(12, 20)), emptyList(), today).single()
        assertEquals("Netflix", s.name)
        assertEquals(Cycle.MONTHLY, s.cycle)
        assertEquals(3, s.count)
        assertTrue(s.fromSms)
        val draft = s.toDraft(today)
        assertEquals(PaidBy.BANK, draft.paidBy)
        assertEquals(d(1, 20, 2027), draft.renewsOn)
        assertEquals(d(12, 20), draft.recordedUpTo)
        assertEquals("Filled in from 3 payments since 20 Oct", draft.note)
    }

    @Test
    fun aTypedGymFee_leavesPaidByToChoose() {
        val s = suggestSubscriptions(typed("Gym", 1500.0, d(10, 5), d(11, 4), d(12, 5)), emptyList(), today).single()
        assertEquals(null, s.toDraft(today).paidBy)
        assertEquals(Category.HEALTH, s.category)
    }

    @Test
    fun aRechargeEvery28Days() {
        val s = suggestSubscriptions(sms("Jio", 349.0, d(10, 6), d(11, 3), d(12, 1)), emptyList(), today).single()
        assertEquals(Cycle.DAYS, s.cycle)
        assertEquals(28, s.cycleDays)
    }

    @Test
    fun yearlyNeedsTwoChargesAYearApart() {
        val s = suggestSubscriptions(sms("Amazon Prime", 1499.0, d(1, 1), d(12, 31, 2025)).reversed(), emptyList(), today)
        assertEquals(emptyList<SubscriptionSuggestion>(), s)
        val yearly = suggestSubscriptions(sms("Amazon Prime", 1499.0, d(12, 1, 2025), d(12, 1)), emptyList(), today).single()
        assertEquals(Cycle.YEARLY, yearly.cycle)
    }

    @Test
    fun notEnoughOrNotSteady_isNoSuggestion() {
        // Two months only
        assertTrue(suggestSubscriptions(sms("Netflix", 649.0, d(11, 20), d(12, 20)), emptyList(), today).isEmpty())
        // The amount moves
        assertTrue(suggestSubscriptions(sms("Electricity", 900.0, d(10, 20)) + sms("Electricity", 1400.0, d(11, 20)) + sms("Electricity", 650.0, d(12, 20)), emptyList(), today).isEmpty())
        // Stopped two months ago
        assertTrue(suggestSubscriptions(sms("Netflix", 649.0, d(8, 20), d(9, 20), d(10, 20)), emptyList(), today).isEmpty())
        // A shop paid often at other amounts
        val shop = sms("Swiggy", 300.0, d(10, 20), d(11, 20), d(12, 20)) +
            listOf(120.0, 560.0, 220.0, 480.0, 90.0, 610.0).mapIndexed { i, a -> sms("Swiggy", a, d(10, 22).plusDays(i * 9L)).single() }
        assertTrue(suggestSubscriptions(shop, emptyList(), today).isEmpty())
    }

    @Test
    fun loansRentAndCardBills_areLeftOut() {
        listOf("Home Loan EMI", "Rent", "Cred Club", "SIP Axis Mutual Fund").forEach { payee ->
            assertTrue(payee, suggestSubscriptions(sms(payee, 25000.0, d(10, 5), d(11, 5), d(12, 5)), emptyList(), today).isEmpty())
        }
    }

    @Test
    fun trackedAndDismissedPayees_areLeftOut() {
        val history = sms("Netflix", 649.0, d(10, 20), d(11, 20), d(12, 20))
        val tracked = Subscription(name = "Netflix", amount = 649.0, currency = "INR", anchor = d(12, 20), paidBy = PaidBy.BANK)
        assertTrue(suggestSubscriptions(history, listOf(tracked), today).isEmpty())
        assertTrue(suggestSubscriptions(history, emptyList(), today, dismissed = setOf("netflix")).isEmpty())
    }
}
