package com.example.spendly.sms

import com.example.spendly.data.model.PaidBy
import com.example.spendly.data.model.Subscription
import com.example.spendly.data.model.SubscriptionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class AutopayNoticeTest {

    @Test
    fun noticesWithAnAmount() {
        val cases = listOf(
            "Dear Customer, Rs 199.00 will be debited from your A/c XX1234 on 15-12-26 towards Netflix AutoPay mandate." to 199.0,
            "Upcoming debit of Rs 199 towards Spotify via UPI AutoPay on 26-12-2026. -HDFC Bank" to 199.0,
            "Your e-mandate payment of INR 1,499.00 for AMAZON PRIME will be processed on 01-01-2027" to 1499.0
        )
        for ((sms, amount) in cases) {
            val notice = AutopayNotice.read(sms)
            assertNotNull(sms, notice)
            assertEquals(sms, amount, notice!!.amount!!, 0.001)
            assertEquals("INR", notice.currency)
        }
    }

    @Test
    fun aNoticeWithNoAmount_stillCounts() {
        val notice = AutopayNotice.read("Your UPI AutoPay for Zee5 will be executed tomorrow. -Axis Bank")
        assertNotNull(notice)
        assertNull(notice!!.amount)
    }

    @Test
    fun requestsSetupsRevocationsAndOtps_areNotNotices() {
        listOf(
            "UBER INDIA has requested money from you on Google Pay. On approving the request, Rs 250.00 will be debited from your A/c",
            "Your e-mandate for Netflix has been successfully set up on A/c XX1234. -HDFC Bank",
            "Your UPI AutoPay mandate for Spotify has been revoked successfully. -ICICI Bank",
            "123456 is your OTP to approve the AutoPay mandate of Rs 199 that will be debited monthly. Do not share it"
        ).forEach { assertNull(it, AutopayNotice.read(it)) }
    }

    @Test
    fun everyDebitThatSmsParserReads_isNotANotice() {
        // The debit samples in SmsParserTest: whatever parse() records must never also be a notice
        val source = File("src/test/kotlin/com/example/spendly/sms/SmsParserTest.kt").readText()
        // Every literal on each line, in order, so each opening quote pairs with its own closing one
        val samples = source.lines().flatMap { line -> Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(line).map { it.groupValues[1] }.toList() }
            .filter { it.length >= 20 }.map(::unescape)
            .filter { SmsParser.parse(it) != null }
        assertTrue("found ${samples.size} debit samples", samples.size >= 20)
        samples.forEach { assertNull(it, AutopayNotice.read(it)) }
    }

    @Test
    fun onlyPlansBeingCancelled_orCancelledInTheLast62Days_areNamed() {
        val today = LocalDate.of(2026, 12, 27)
        fun plan(name: String, status: SubscriptionStatus, cancelledOn: LocalDate? = null) =
            Subscription(name = name, amount = 99.0, currency = "INR", anchor = LocalDate.of(2026, 10, 12), paidBy = PaidBy.BANK, status = status, cancelledOn = cancelledOn)
        val notice = AutopayNotice.read("Rs 99.00 will be debited towards ZEE5 SPOTIFY NETFLIX AutoPay mandate on 28-12-26")!!
        val plans = listOf(
            plan("Netflix", SubscriptionStatus.ACTIVE),
            plan("Spotify", SubscriptionStatus.TO_CANCEL),
            plan("Zee5", SubscriptionStatus.CANCELLED, today.minusDays(62)),
            plan("Zee5 old", SubscriptionStatus.CANCELLED, today.minusDays(63))
        )
        assertEquals(listOf("Spotify", "Zee5"), AutopayNotice.plansNamed(notice, plans, today).map { it.name })
        val older = plans[2].copy(cancelledOn = today.minusDays(63))
        assertTrue(AutopayNotice.plansNamed(notice, listOf(older), today).isEmpty())
    }

    // A Kotlin string literal's text as the compiler reads it: \u20B9, \n and \" become what they stand for
    private fun unescape(literal: String): String =
        Regex("\\\\u([0-9a-fA-F]{4})|\\\\(.)").replace(literal) { m ->
            m.groupValues[1].takeIf { it.isNotEmpty() }?.toInt(16)?.toChar()?.toString() ?: when (m.groupValues[2]) {
                "n" -> "\n"
                "t" -> "\t"
                else -> m.groupValues[2]
            }
        }
}
