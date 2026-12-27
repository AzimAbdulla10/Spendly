package com.example.spendly.subscriptions

import com.example.spendly.data.Fx
import com.example.spendly.data.model.Category
import com.example.spendly.data.model.Cycle
import com.example.spendly.data.model.PaidBy
import com.example.spendly.data.model.Subscription
import com.example.spendly.data.model.SubscriptionStatus
import com.example.spendly.data.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class RemindersTest {
    private val fx = Fx("INR", Fx.Bundled)
    private fun d(m: Int, day: Int, y: Int = 2026) = LocalDate.of(y, m, day)

    private val prime = Subscription(name = "Amazon Prime", amount = 1499.0, currency = "INR", anchor = d(1, 1, 2027), cycle = Cycle.YEARLY, paidBy = PaidBy.BANK, remindDays = 7)
    private val sonyliv = Subscription(name = "SonyLIV", amount = 399.0, currency = "INR", anchor = d(12, 28), freeTrial = true, paidBy = PaidBy.BANK, remindDays = 3)
    private val spotify = Subscription(name = "Spotify", amount = 119.0, currency = "INR", anchor = d(11, 28), paidBy = PaidBy.BANK, status = SubscriptionStatus.TO_CANCEL, remindDays = 3, lastRecorded = d(11, 28))
    private val netflix = Subscription(name = "Netflix", amount = 649.0, currency = "INR", anchor = d(11, 20), paidBy = PaidBy.OTHER, lastRecorded = d(11, 20))

    private fun Subscription.posted(n: Notice?) = if (n == null) this else copy(noticeFor = n.charge, noticeStage = n.stage)

    @Test
    fun headsUp_aWeekBefore() {
        assertNull(dueNotice(prime, d(12, 24), emptyList()))
        assertEquals(Notice(NoticeKind.HEADS_UP, d(1, 1, 2027), 1), dueNotice(prime, d(12, 25), emptyList()))
        assertEquals(NoticeKind.HEADS_UP, dueNotice(prime, d(12, 31), emptyList())?.kind)
        assertNull(dueNotice(prime, d(1, 1, 2027), emptyList()))
    }

    @Test
    fun trial_firstReminderThenLastCall() {
        assertNull(dueNotice(sonyliv, d(12, 24), emptyList()))
        assertEquals(Notice(NoticeKind.TRIAL_FIRST, d(12, 28), 1), dueNotice(sonyliv, d(12, 25), emptyList()))
        assertEquals(NoticeKind.TRIAL_FIRST, dueNotice(sonyliv, d(12, 26), emptyList())?.kind)
        assertEquals(Notice(NoticeKind.TRIAL_LAST, d(12, 28), 2), dueNotice(sonyliv, d(12, 27), emptyList()))
        // On the day only when the day before was missed
        assertEquals(NoticeKind.TRIAL_LAST, dueNotice(sonyliv, d(12, 28), emptyList())?.kind)
        val sawLastCall = sonyliv.posted(Notice(NoticeKind.TRIAL_LAST, d(12, 28), 2))
        assertNull(dueNotice(sawLastCall, d(12, 28), emptyList()))
    }

    @Test
    fun addAsk_fromTheChargeToAWeekOn() {
        assertNull(dueNotice(netflix, d(12, 19), emptyList()))
        assertEquals(Notice(NoticeKind.ADD, d(12, 20), 3), dueNotice(netflix, d(12, 20), emptyList()))
        assertEquals(NoticeKind.ADD, dueNotice(netflix, d(12, 27), emptyList())?.kind)
        assertNull(dueNotice(netflix, d(12, 28), emptyList()))
        // Already typed in
        val typed = Transaction(amount = 649.0, currency = "INR", merchant = "", item = "Netflix", category = Category.SUBSCRIPTIONS, date = d(12, 21))
        assertNull(dueNotice(netflix, d(12, 22), listOf(typed)))
        // A deciding charge is asked about from the day after
        val cancelling = netflix.copy(status = SubscriptionStatus.TO_CANCEL)
        assertEquals(NoticeKind.CANCEL_LAST, dueNotice(cancelling, d(12, 20), emptyList())?.kind)
        assertEquals(NoticeKind.ADD, dueNotice(cancelling.posted(Notice(NoticeKind.CANCEL_LAST, d(12, 20), 2)), d(12, 21), emptyList())?.kind)
    }

    @Test
    fun bankAndCardPlansNeverAsk_cancelledPlansGetNothing() {
        val days = (0L..40L).map { d(12, 1).plusDays(it) }
        assertTrue(days.none { dueNotice(netflix.copy(paidBy = PaidBy.BANK), it, emptyList())?.kind == NoticeKind.ADD })
        assertTrue(days.none { dueNotice(netflix.copy(paidBy = PaidBy.CREDIT_CARD), it, emptyList())?.kind == NoticeKind.ADD })
        assertTrue(days.none { dueNotice(sonyliv.copy(status = SubscriptionStatus.CANCELLED), it, emptyList()) != null })
    }

    @Test
    fun theMarkerStopsRepeats_andAPhoneOffForDaysPostsOne() {
        var plan = spotify
        val posted = (0L..10L).map { d(12, 22).plusDays(it) }.mapNotNull { day ->
            dueNotice(plan, day, emptyList())?.also { plan = plan.posted(it) }?.let { day to it.kind }
        }
        assertEquals(listOf(d(12, 25) to NoticeKind.CANCEL_FIRST, d(12, 27) to NoticeKind.CANCEL_LAST), posted)
        // Off from D − 5 to D: one notice on the day
        val off = spotify
        assertEquals(Notice(NoticeKind.CANCEL_LAST, d(12, 28), 2), dueNotice(off, d(12, 28), emptyList()))
    }

    @Test
    fun savingMarksAFirstReminderSeenButNeverALastCall() {
        val saved = prepareForSave(sonyliv, null, d(12, 25))
        assertEquals(d(12, 28), saved.noticeFor)
        assertEquals(1, saved.noticeStage)
        assertEquals(NoticeKind.TRIAL_LAST, dueNotice(saved, d(12, 27), emptyList())?.kind)
        val savedLate = prepareForSave(sonyliv, null, d(12, 27))
        assertEquals(NoticeKind.TRIAL_LAST, dueNotice(savedLate, d(12, 27), emptyList())?.kind)
        // Keep it: no last call
        val (charge, stage) = saved.keptTrialMarker(d(12, 26))
        assertNull(dueNotice(saved.copy(noticeFor = charge, noticeStage = stage), d(12, 27), emptyList()))
        // A schedule change starts the reminders afresh
        val moved = prepareForSave(saved.copy(anchor = d(1, 4, 2027)), saved, d(12, 26))
        assertNull(moved.noticeFor)
        assertEquals(0, moved.noticeStage)
        val unchanged = prepareForSave(saved.copy(name = "Sony LIV"), saved, d(12, 26))
        assertEquals(d(12, 28), unchanged.noticeFor)
    }

    @Test
    fun quietHours() {
        assertTrue(isQuietHour(LocalTime.of(7, 59)))
        assertFalse(isQuietHour(LocalTime.of(8, 0)))
        assertFalse(isQuietHour(LocalTime.of(20, 59)))
        assertTrue(isQuietHour(LocalTime.of(21, 0)))
    }

    @Test
    fun homeChips() {
        val today = d(12, 25)
        assertEquals(listOf(HomeChip("Cancel Spotify by 27 Dec", 0)), homeChips(listOf(spotify, prime), today))
        assertEquals(listOf(HomeChip("SonyLIV trial ends 28 Dec", 0)), homeChips(listOf(sonyliv), today))
        assertEquals(listOf(HomeChip("2 to cancel soon", null)), homeChips(listOf(spotify, sonyliv, netflix), today))
        assertEquals(emptyList<HomeChip>(), homeChips(listOf(spotify), d(12, 24)))
        val zee5 = Subscription(id = 9, name = "Zee5", amount = 99.0, currency = "INR", anchor = d(10, 12), paidBy = PaidBy.BANK,
            status = SubscriptionStatus.CANCELLED, cancelledOn = d(11, 12), bankNoticeOn = d(12, 23))
        assertEquals(listOf(HomeChip("Zee5 AutoPay is still on", 9)), homeChips(listOf(zee5), today))
        assertEquals(emptyList<HomeChip>(), homeChips(listOf(zee5), d(12, 26)))
    }

    @Test
    fun everyNotificationsText() {
        val today = d(12, 25)
        fun text(plan: Subscription, day: LocalDate) = noticeText(dueNotice(plan, day, emptyList())!!, plan, day, fx)
        assertEquals(NoticeText("Amazon Prime renews in 7 days", "\u20B91,499.00 on Fri, 1 Jan"), text(prime, today))
        assertEquals("Amazon Prime renews tomorrow", text(prime, d(12, 31)).title)
        assertEquals(NoticeText("SonyLIV trial ends in 3 days", "Cancel by Sun, 27 Dec, or it's \u20B9399.00 a month from 28 Dec"), text(sonyliv, today))
        assertEquals(NoticeText("Last day to cancel SonyLIV", "The free trial ends tomorrow, then it's \u20B9399.00 a month"), text(sonyliv, d(12, 27)))
        assertEquals(NoticeText("SonyLIV trial ends today", "Cancel now if you don't want to pay \u20B9399.00 a month"), text(sonyliv, d(12, 28)))
        assertEquals(NoticeText("Cancel Spotify by Sun, 27 Dec", "It renews on Mon, 28 Dec for \u20B9119.00"), text(spotify, today))
        assertEquals(NoticeText("Last day to cancel Spotify", "It renews tomorrow for \u20B9119.00"), text(spotify, d(12, 27)))
        assertEquals(NoticeText("Spotify renews today", "Cancel now if you still mean to. It's \u20B9119.00"), text(spotify, d(12, 28)))
        assertEquals(NoticeText("Netflix renews today", "\u20B9649.00. Add it to your expenses?"), text(netflix, d(12, 20)))
        assertEquals("Netflix renewed on 20 Dec", text(netflix, d(12, 22)).title)
        val chatgpt = netflix.copy(name = "ChatGPT Plus", amount = 20.0, currency = "USD")
        assertEquals("USD 20.00, about \u20B91,882. Add it to your expenses?", text(chatgpt, d(12, 20)).text)

        assertEquals(
            NoticeText("Your bank is about to take \u20B9119.00 for Spotify", "Its AutoPay notice came today. Cancel now if you still mean to"),
            bankAlertText(spotify, 119.0, "INR", fx)
        )
        val zee5 = spotify.copy(name = "Zee5", amount = 99.0, status = SubscriptionStatus.CANCELLED)
        assertEquals(
            NoticeText("Zee5's AutoPay is still on", "Your bank says it will take \u20B999.00, though you cancelled. Stop the AutoPay in your UPI app"),
            bankAlertText(zee5, null, null, fx)
        )
        assertEquals(NoticeText("Added \u20B9649.00 for Netflix", "Dated 20 Dec, under Subscriptions"), addedText(netflix, d(12, 20), fx))
        assertEquals(NoticeText("Netflix is already in your expenses", "\u20B9649.00 on 20 Dec"), alreadyText(netflix, d(12, 20), fx))
        assertEquals(NoticeText("Spotify marked cancelled", "No more reminders for it"), cancelledText(spotify))
        assertEquals(NoticeText("Spendly will remind you to cancel Amazon Prime", "On Thu, 31 Dec, the last day"), willRemindText(prime, d(1, 1, 2027)))
        assertEquals(listOf("Remind me to cancel"), noticeActions(NoticeKind.HEADS_UP).map(::actionLabel))
        assertEquals(listOf("Add expense", "Skip"), noticeActions(NoticeKind.ADD).map(::actionLabel))
        assertEquals(listOf("I've cancelled", "Keep it"), noticeActions(NoticeKind.TRIAL_FIRST).map(::actionLabel))
    }
}
