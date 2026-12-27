package com.example.spendly.subscriptions

import com.example.spendly.data.Fx
import com.example.spendly.data.RateSource
import com.example.spendly.data.model.Category
import com.example.spendly.data.model.Cycle
import com.example.spendly.data.model.PaidBy
import com.example.spendly.data.model.Subscription
import com.example.spendly.data.model.SubscriptionStatus
import com.example.spendly.data.model.Transaction
import com.example.spendly.data.model.TransactionSource
import com.example.spendly.data.model.TransactionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.roundToInt

class RenewalsTest {
    private val fx = Fx("INR", Fx.Bundled)
    private val today = LocalDate.of(2026, 12, 25) // a Friday

    private fun plan(
        name: String = "Netflix",
        amount: Double = 649.0,
        anchor: LocalDate = LocalDate.of(2026, 12, 20),
        cycle: Cycle = Cycle.MONTHLY,
        currency: String = "INR",
        paidBy: PaidBy = PaidBy.OTHER,
        freeTrial: Boolean = false,
        status: SubscriptionStatus = SubscriptionStatus.ACTIVE,
        cycleDays: Int = 0,
        remindDays: Int = 0,
        lastRecorded: LocalDate? = null,
        cancelledOn: LocalDate? = null
    ) = Subscription(
        name = name, amount = amount, currency = currency, anchor = anchor, cycle = cycle, paidBy = paidBy,
        freeTrial = freeTrial, status = status, cycleDays = cycleDays, remindDays = remindDays,
        lastRecorded = lastRecorded, cancelledOn = cancelledOn
    )

    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    private fun expense(
        date: LocalDate,
        amount: Double = 649.0,
        item: String = "",
        merchant: String = "",
        currency: String = "INR",
        source: TransactionSource = TransactionSource.MANUAL,
        category: Category = Category.SUBSCRIPTIONS
    ) = Transaction(amount = amount, currency = currency, merchant = merchant, item = item, category = category, date = date, source = source)

    // ---- Schedules

    @Test
    fun monthlyOnThe31st_comesBackToThe31st() {
        val p = plan(anchor = d(2027, 1, 31))
        assertEquals(listOf(d(2027, 2, 28), d(2027, 3, 31), d(2027, 4, 30), d(2027, 5, 31)), (1..4).map { p.chargeOn(it) })
    }

    @Test
    fun everyThreeMonths_fromThe30thOfNovember() {
        val p = plan(anchor = d(2026, 11, 30), cycle = Cycle.QUARTERLY)
        assertEquals(
            listOf(d(2027, 2, 28), d(2027, 5, 30), d(2027, 8, 30), d(2027, 11, 30), d(2028, 2, 29)),
            (1..5).map { p.chargeOn(it) }
        )
    }

    @Test
    fun yearlyOn29February_fallsOn28FebruaryInOtherYears() {
        val p = plan(anchor = d(2028, 2, 29), cycle = Cycle.YEARLY)
        assertEquals(listOf(d(2029, 2, 28), d(2030, 2, 28), d(2031, 2, 28), d(2032, 2, 29)), (1..4).map { p.chargeOn(it) })
    }

    @Test
    fun weeklyAndEvery28Days() {
        assertEquals(d(2027, 1, 27), plan(anchor = d(2027, 1, 20), cycle = Cycle.WEEKLY).chargeOn(1))
        val recharge = plan(anchor = d(2026, 12, 1), cycle = Cycle.DAYS, cycleDays = 28)
        assertEquals(d(2026, 12, 29), recharge.chargeOn(1))
        assertEquals(d(2027, 1, 26), recharge.nextCharge(d(2027, 1, 1)))
        assertEquals(28, plan(cycle = Cycle.DAYS).everyDays)
    }

    @Test
    fun nextCharge_onTheDayAfterLongUnusedAndBeforeTheAnchor() {
        val p = plan(anchor = d(2027, 1, 31))
        assertEquals(d(2027, 3, 31), p.nextCharge(d(2027, 3, 31)))
        assertEquals(d(2027, 3, 31), p.nextCharge(d(2027, 3, 1)))
        assertEquals(d(2027, 1, 31), p.nextCharge(d(2026, 12, 25)))
        // 400 days unused
        assertEquals(d(2028, 3, 31), p.nextCharge(d(2027, 1, 31).plusDays(400)))
    }

    @Test
    fun lastCharge_isNullBeforeTheAnchor() {
        val p = plan()
        assertNull(p.lastCharge(d(2026, 12, 19)))
        assertEquals(d(2026, 12, 20), p.lastCharge(d(2026, 12, 20)))
        assertEquals(d(2026, 12, 20), p.lastCharge(d(2027, 1, 19)))
        assertEquals(d(2027, 1, 20), p.lastCharge(d(2027, 1, 20)))
    }

    @Test
    fun trialsAndCancelBy() {
        val trial = plan(anchor = d(2026, 12, 28), freeTrial = true)
        assertTrue(trial.isOnTrial(today))
        assertFalse(trial.isOnTrial(d(2026, 12, 28)))
        assertTrue(trial.isDeciding(d(2026, 12, 28)))
        assertFalse(trial.isDeciding(d(2027, 1, 28)))
        assertTrue(plan(status = SubscriptionStatus.TO_CANCEL).isDeciding(d(2027, 1, 20)))
        assertEquals(d(2026, 12, 27), cancelBy(d(2026, 12, 28)))
        // Once today's charge is recorded, the next one is what's coming
        assertEquals(d(2026, 12, 20), plan().upcomingCharge(d(2026, 12, 20)))
        assertEquals(d(2027, 1, 20), plan(lastRecorded = d(2026, 12, 20)).upcomingCharge(d(2026, 12, 20)))
        // On the renewal day it's too late for that one, so the next counts
        assertEquals(d(2027, 1, 20), plan().nextCancellable(d(2026, 12, 20)))
        assertEquals(d(2026, 12, 20), plan().nextCancellable(d(2026, 12, 19)))
    }

    // ---- Money

    @Test
    fun perMonth_inTheDisplayCurrency() {
        assertEquals(435, plan(amount = 100.0, cycle = Cycle.WEEKLY).perMonth(fx).roundToInt())
        assertEquals(125, plan(amount = 1499.0, cycle = Cycle.YEARLY).perMonth(fx).roundToInt())
        assertEquals(379, plan(amount = 349.0, cycle = Cycle.DAYS, cycleDays = 28).perMonth(fx).roundToInt())
        assertEquals(1882, plan(amount = 20.0, currency = "USD").perMonth(fx).roundToInt())
    }

    private val examplePlans = listOf(
        plan("Netflix", 649.0, d(2026, 12, 20)),
        plan("Spotify", 119.0, d(2026, 11, 28), paidBy = PaidBy.BANK, status = SubscriptionStatus.TO_CANCEL, remindDays = 3, lastRecorded = d(2026, 11, 28)),
        plan("SonyLIV", 399.0, d(2026, 12, 28), paidBy = PaidBy.BANK, freeTrial = true, remindDays = 3),
        plan("Amazon Prime", 1499.0, d(2026, 1, 1), cycle = Cycle.YEARLY, paidBy = PaidBy.BANK, remindDays = 7, lastRecorded = d(2026, 1, 1)),
        plan("YouTube Premium", 149.0, d(2026, 12, 2), paidBy = PaidBy.BANK, lastRecorded = d(2026, 12, 2)),
        plan("Gym", 1500.0, d(2026, 12, 5), paidBy = PaidBy.BANK, lastRecorded = d(2026, 12, 5)).copy(category = Category.HEALTH),
        plan("Google One", 130.0, d(2026, 12, 9), paidBy = PaidBy.CREDIT_CARD),
        plan("JioHotstar", 299.0, d(2026, 10, 15), cycle = Cycle.QUARTERLY, paidBy = PaidBy.BANK, lastRecorded = d(2026, 10, 15)),
        plan("ChatGPT Plus", 20.0, d(2026, 12, 18), currency = "USD", paidBy = PaidBy.CREDIT_CARD),
        plan("Zee5", 99.0, d(2026, 10, 12), status = SubscriptionStatus.CANCELLED, cancelledOn = d(2026, 11, 12))
    )

    @Test
    fun summarize_theExample() {
        val s = summarize(examplePlans, today, emptyList(), fx)
        assertEquals(4654, s.monthly.roundToInt())
        assertEquals(55846, s.yearly.roundToInt())
        assertEquals(8, s.activeCount)
        assertEquals(listOf("USD"), s.abroad.map { it.currency })
        assertEquals(20.0, s.abroad.single().own, 1e-9)
        assertEquals(listOf("SonyLIV is free until 28 Dec, then \u20B9399.00 a month"), s.trialLines)
        assertEquals(listOf("Zee5"), s.cancelled.map { it.plan.name })
        assertEquals("Cancelled 12 Nov", s.cancelled.single().caption)
        // What needs you comes first
        assertEquals(listOf("Netflix", "SonyLIV", "Spotify", "Amazon Prime"), s.rows.take(4).map { it.plan.name })
    }

    @Test
    fun rows_sayWhatEachPlanNeeds() {
        val rows = summarize(examplePlans, today, emptyList(), fx).rows.associateBy { it.plan.name }
        assertEquals("Renewed 20 Dec \u00B7 not added yet", rows.getValue("Netflix").caption)
        assertEquals(d(2026, 12, 20), rows.getValue("Netflix").addCharge)
        assertTrue(rows.getValue("Netflix").amber)
        assertEquals("Cancel by 27 Dec \u00B7 renews 28 Dec", rows.getValue("Spotify").caption)
        assertTrue(rows.getValue("Spotify").amber)
        assertEquals("Free trial \u00B7 cancel by 27 Dec", rows.getValue("SonyLIV").caption)
        assertEquals("a month from 28 Dec", rows.getValue("SonyLIV").per.replace('\u00A0', ' '))
        assertEquals("Renews in 7 days \u00B7 1 Jan", rows.getValue("Amazon Prime").caption)
        assertEquals("a year", rows.getValue("Amazon Prime").per)
        assertEquals("Renews in 8 days \u00B7 2 Jan", rows.getValue("YouTube Premium").caption)
        assertEquals("Renews 15 Jan", rows.getValue("JioHotstar").caption)
        assertEquals("every 3 months", rows.getValue("JioHotstar").per)
        assertEquals("USD 20.00", rows.getValue("ChatGPT Plus").price)
        assertEquals("\u2248 \u20B91,882 a month", rows.getValue("ChatGPT Plus").per.replace('\u00A0', ' '))
        // A card plan never asks
        assertNull(rows.getValue("Google One").missingCharge)
    }

    @Test
    fun rows_aUpiPlanWithNoSmsTwoDaysOn() {
        val p = plan("Spotify", 119.0, d(2026, 12, 22), paidBy = PaidBy.BANK)
        assertEquals("No bank SMS seen for 22 Dec", planRow(p, d(2026, 12, 24), emptyList(), fx).caption)
        assertNull(planRow(p, d(2026, 12, 23), emptyList(), fx).missingCharge)
        val sms = expense(d(2026, 12, 22), 119.0, merchant = "Spotify", source = TransactionSource.SMS)
        assertNull(planRow(p, d(2026, 12, 24), listOf(sms), fx).missingCharge)
    }

    @Test
    fun rows_cancelledWhileThePaidPeriodRuns() {
        val p = plan(status = SubscriptionStatus.CANCELLED, cancelledOn = d(2026, 12, 25))
        assertEquals("Cancelled 25 Dec \u00B7 until 20 Jan", planRow(p, today, emptyList(), fx).caption)
        assertEquals("Cancelled 25 Dec", planRow(p, d(2027, 1, 20), emptyList(), fx).caption)
    }

    // ---- Captions

    @Test
    fun scheduleCaptions() {
        assertEquals("Then every month on the 20th", scheduleCaption(Cycle.MONTHLY, 28, d(2027, 1, 20)))
        assertEquals("Then every month on the 31st, or the last day of shorter months", scheduleCaption(Cycle.MONTHLY, 28, d(2027, 1, 31)))
        assertEquals("Then every year on 1 Jan", scheduleCaption(Cycle.YEARLY, 28, d(2027, 1, 1)))
        assertEquals("Then every year on 29 Feb, or 28 Feb", scheduleCaption(Cycle.YEARLY, 28, d(2028, 2, 29)))
        assertEquals("Then every Wednesday", scheduleCaption(Cycle.WEEKLY, 28, d(2027, 1, 20)))
        assertEquals("Then every 3 months on the 20th", scheduleCaption(Cycle.QUARTERLY, 28, d(2027, 1, 20)))
        assertEquals("Then every 28 days", scheduleCaption(Cycle.DAYS, 28, d(2027, 1, 20)))
    }

    @Test
    fun ordinals() {
        assertEquals(
            listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "22nd", "23rd", "31st"),
            listOf(1, 2, 3, 4, 11, 12, 13, 21, 22, 23, 31).map { ordinal(it) }
        )
    }

    @Test
    fun renewsCaptions() {
        assertEquals("Renews today", renewsCaption(today, today))
        assertEquals("Renews tomorrow", renewsCaption(today.plusDays(1), today))
        assertEquals("Renews in 13 days \u00B7 7 Jan", renewsCaption(today.plusDays(13), today))
        assertEquals("Renews 8 Jan", renewsCaption(today.plusDays(14), today))
        assertEquals("Renews 3 Mar 2028", renewsCaption(d(2028, 3, 3), today))
    }

    // ---- Matching

    @Test
    fun namesMatch_asWholeWords() {
        assertTrue(namesMatch("Netflix", "NETFLIX.COM"))
        assertTrue(namesMatch("Spotify", "spotify@hdfcbank"))
        assertTrue(namesMatch("Jio Hotstar", "JIOHOTSTAR"))
        assertTrue(namesMatch("JioHotstar", "Jio Hotstar"))
        assertFalse(namesMatch("Amazon Prime", "Amazon Pay"))
        assertFalse(namesMatch("Amazon Prime", "Amazon order: kettle"))
        assertFalse(namesMatch("Google One", "Google Play"))
        assertFalse(namesMatch("Gym", "Gymkhana Club"))
        assertFalse(namesMatch("TV", "TV"))
    }

    @Test
    fun likelyRecorded_otherPlansNeedTheName() {
        val netflix = plan()
        assertFalse(likelyRecorded(netflix, d(2026, 12, 20), listOf(expense(d(2026, 12, 20), item = "Groceries"))))
        assertTrue(likelyRecorded(netflix, d(2026, 12, 20), listOf(expense(d(2026, 12, 22), item = "Netflix"))))
        assertFalse(likelyRecorded(netflix, d(2026, 12, 20), listOf(expense(d(2026, 12, 24), item = "Netflix"))))
    }

    @Test
    fun likelyRecorded_upiPlansAlsoTakeTheAmount() {
        val spotify = plan("Spotify", 119.0, paidBy = PaidBy.BANK)
        val charge = d(2026, 12, 20)
        assertTrue(likelyRecorded(spotify, charge, listOf(expense(d(2026, 12, 17), 119.0, merchant = "Some Payee"))))
        assertFalse(likelyRecorded(spotify, charge, listOf(expense(d(2026, 12, 16), 119.0, merchant = "Some Payee"))))
        val unknown = expense(d(2026, 12, 21), 200.0, merchant = "Unknown Merchant", source = TransactionSource.SMS)
        assertTrue(likelyRecorded(spotify, charge, listOf(unknown)))
        assertFalse(likelyRecorded(spotify, charge, listOf(unknown.copy(amount = 250.0))))
        assertFalse(likelyRecorded(spotify, charge, listOf(expense(d(2026, 12, 20), 119.0, merchant = "Some Payee", currency = "AED"))))
    }

    // ---- Making plans and expenses

    @Test
    fun renewalExpense_inTheDisplayCurrencyAndAnother() {
        val now = LocalDateTime.of(2026, 12, 25, 10, 30, 15, 99)
        val inr = renewalExpense(plan(), d(2026, 12, 20), fx, now)
        assertNull(inr.rate)
        assertEquals(RateSource.NONE, inr.rateSource)
        assertNull(inr.time)
        assertEquals("Netflix", inr.item)
        assertEquals("", inr.merchant)
        assertEquals(TransactionSource.MANUAL, inr.source)
        assertEquals(TransactionStatus.CONFIRMED, inr.status)
        val usd = renewalExpense(plan("ChatGPT Plus", 20.0, currency = "USD").copy(category = Category.OTHER), d(2026, 12, 25), fx, now)
        assertEquals(94.1106, usd.rate!!, 1e-9)
        assertEquals("INR", usd.rateCurrency)
        assertEquals(RateSource.LATEST, usd.rateSource)
        assertEquals(LocalTime.of(10, 30, 15), usd.time)
        assertEquals(Category.OTHER, usd.category)
    }

    @Test
    fun fromExpense_anSmsOneAndATypedOne() {
        val sms = expense(d(2026, 12, 20), merchant = "Netflix", source = TransactionSource.SMS)
        val draft = fromExpense(sms, today)
        assertEquals("Netflix", draft.name)
        assertEquals(PaidBy.BANK, draft.paidBy)
        assertEquals(d(2026, 12, 20), draft.anchor)
        assertEquals(d(2027, 1, 20), draft.renewsOn)
        assertEquals(d(2026, 12, 20), draft.recordedUpTo)
        assertEquals("Filled in from your expense on 20 Dec", draft.note)

        val typed = fromExpense(expense(d(2026, 12, 25), item = "Gym"), today)
        assertEquals("Gym", typed.name)
        assertNull(typed.paidBy)
        assertEquals(d(2027, 1, 25), typed.renewsOn)

        assertEquals("", fromExpense(expense(today, merchant = "Unknown Merchant", source = TransactionSource.SMS), today).name)
    }

    @Test
    fun prepareForSave_countsEarlierChargesAsRecorded() {
        val fresh = prepareForSave(plan(anchor = d(2026, 11, 20)), null, today)
        assertEquals(d(2026, 12, 20), fresh.lastRecorded)
        // Entered on its renewal day, that day's charge can still be added
        assertEquals(d(2026, 11, 20), prepareForSave(plan(anchor = d(2026, 11, 20)), null, d(2026, 12, 20)).lastRecorded)
        assertNull(prepareForSave(plan(anchor = d(2027, 1, 1)), null, today).lastRecorded)
        // From an expense: at least its date
        assertEquals(d(2026, 12, 25), prepareForSave(plan(anchor = d(2026, 12, 25)), null, today, recordedUpTo = d(2026, 12, 25)).lastRecorded)
    }

    @Test
    fun draft_roundTripsAPlan() {
        val p = plan(anchor = d(2027, 1, 31), remindDays = 3)
        val draft = p.toDraft(d(2027, 2, 10))
        assertEquals(d(2027, 2, 28), draft.renewsOn)
        assertEquals(p, draft.toPlan(base = p))
    }
}
