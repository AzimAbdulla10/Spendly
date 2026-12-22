package com.example.spendly.sms

import com.example.spendly.data.model.Category
import org.junit.Assert.*
import org.junit.Test

class SmsParserTest {

    @Test
    fun parseStandardDebitSms_extractsAmountAndMerchant() {
        val sms = "Your A/C ending 1234 was debited by USD 45.50 at Whole Foods on 26-Oct-26. Avbl Bal: USD 1,200."
        val result = SmsParser.parse(sms)

        assertNotNull(result)
        assertEquals(45.50, result!!.amount, 0.001)
        assertEquals("USD", result.currency)
        assertEquals("Whole Foods", result.merchant)
        assertEquals(Category.GROCERIES, result.category)
        assertTrue(result.isHighConfidence)
    }

    // Federal Bank's UPI debit format (names, account and reference numbers changed)
    @Test
    fun parseFederalBankUpiDebits_extractsAmountAndPayee() {
        val messages = listOf(
            "Debited Rs 140.00 from a/c X1234 on 04Nov26 18:41 via UPI to Arun K. Ref 111122223333.Bal Rs 4958.03. Not you?Call 18004251199 -Federal Bank" to (140.0 to "Arun K"),
            "Debited Rs 30.00 from a/c X1234 on 03Nov26 15:14 via UPI to Staff and cu. Ref 222233334444.Bal Rs 6690.63. Not you?Call 18004251199 -Federal Bank" to (30.0 to "Staff And Cu"),
            "Debited Rs 180.00 from a/c X1234 on 02Nov26 02:13 via UPI to RAHUL P. Ref 333344445555.Bal Rs 6800.63. Not you?Call 18004251199 -Federal Bank" to (180.0 to "RAHUL P"),
            "Debited Rs 409.00 from a/c X1234 on 01Nov26 16:43 via UPI to Swiggy Ltd. Ref 444455556666.Bal Rs 2030.63. Not you?Call 18004251199 -Federal Bank" to (409.0 to "Swiggy Ltd")
        )
        for ((sms, expected) in messages) {
            val result = SmsParser.parse(sms)

            assertNotNull(sms, result)
            assertEquals(expected.first, result!!.amount, 0.001)
            assertEquals("INR", result.currency)
            assertEquals(expected.second, result.merchant)
            assertTrue(result.isHighConfidence)
        }
        assertEquals(Category.FOOD, SmsParser.parse(messages.last().first)!!.category)
    }

    // A toll comes out of the FASTag balance, not the bank account, so it isn't an expense here
    // Lakhs are grouped in twos: this used to be read as Rs 1
    @Test
    fun parseIndianGroupedAmount_readsTheWholeFigure() {
        val result = SmsParser.parse("Debited Rs 1,25,000.50 from a/c X1234 on 04Nov26 via UPI to Arun K. Ref 111122223333.Bal Rs 12,34,567.00")

        assertNotNull(result)
        assertEquals(125000.50, result!!.amount, 0.001)
        assertEquals(2500000.0, SmsParser.parse("Rs.25,00,000 debited from A/c XX1234 to Home Builders on 01-11-26")!!.amount, 0.001)
        assertEquals(1250000.0, SmsParser.parse("USD 1,250,000 debited from account 1234 at Acme Motors on 01-11-26")!!.amount, 0.001)
    }

    @Test
    fun parseFastagTollSms_returnsNull() {
        val sms = "Rs.30.00 paid for Kumbalam on 05-Nov-2026 12:21:28 for KL01AB1234 via Federal Bank FASTag. Bal Rs.220.00. Call 18002669520 for discrepancy. Always wear seat belt in front and rear seats while travelling. In case of emergency, kindly call NHAI Helpline 1033 -Federal Bank"

        assertNull(SmsParser.parse(sms))
    }

    @Test
    fun parseCardSmsWithoutAccount_returnsNull() {
        val sms = "Rs. 350.00 spent on HDFC Bank Card ending 5678 at Swiggy on 26-10-2026. Bal: Rs. 5400."

        assertNull("Only debits from a bank account are recorded", SmsParser.parse(sms))
    }

    @Test
    fun parseRideShareSms_infersTransportCategory() {
        val sms = "Paid $8.75 from a/c XX1234 to Uber for your trip. Thank you for riding with Uber."
        val result = SmsParser.parse(sms)

        assertNotNull(result)
        assertEquals(8.75, result!!.amount, 0.001)
        assertEquals("USD", result.currency)
        assertEquals("Uber", result.merchant)
        assertEquals(Category.TRANSPORT, result.category)
    }

    @Test
    fun parseSubscriptionSms_infersSubscriptionCategory() {
        val sms = "Your a/c XX1234 was charged EUR 12.99 at Netflix for monthly subscription."
        val result = SmsParser.parse(sms)

        assertNotNull(result)
        assertEquals(12.99, result!!.amount, 0.001)
        assertEquals("EUR", result.currency)
        assertEquals(Category.SUBSCRIPTIONS, result.category)
    }

    @Test
    fun parseOtpSms_returnsNull() {
        val sms = "Your OTP for transaction of USD 50.00 at Amazon is 492810. Do not share this OTP with anyone."
        val result = SmsParser.parse(sms)

        assertNull("OTPs must be ignored by SMS expense tracker", result)
    }

    @Test
    fun parseCreditSms_returnsNull() {
        val sms = "Salary of USD 3,500.00 has been credited to your account ending 9876."
        val result = SmsParser.parse(sms)

        assertNull("Salary/credits must not be counted as spending", result)
    }

    @Test
    fun parseAmbiguousSms_returnsLowConfidence() {
        val sms = "You have spent $15.00 from your account ending 1111."
        val result = SmsParser.parse(sms)

        assertNotNull(result)
        assertEquals(15.0, result!!.amount, 0.001)
        assertFalse("Without clear merchant it should be low confidence", result.isHighConfidence)
    }

    @Test
    fun parseGbpSms_extractsCorrectValues() {
        val sms = "Your account ending 4321 was charged £42.00 at Tesco on 25/10/2026."
        val result = SmsParser.parse(sms)

        assertNotNull(result)
        assertEquals(42.0, result!!.amount, 0.001)
        assertEquals("GBP", result.currency)
        assertEquals("Tesco", result.merchant)
        assertEquals(Category.GROCERIES, result.category)
    }

    @Test
    fun parsePurchaseAtShopping_extractsCorrectValues() {
        val sms = "USD 129.99 debited from a/c XX1234 for purchase at Zara on 25-Oct-26."
        val result = SmsParser.parse(sms)

        assertNotNull(result)
        assertEquals(129.99, result!!.amount, 0.001)
        assertEquals("USD", result.currency)
        assertEquals("Zara", result.merchant)
        assertEquals(Category.SHOPPING, result.category)
    }

    @Test
    fun toTransaction_autoSaveTrue_createsConfirmedTransaction() {
        val sms = "Debited USD 25.00 from a/c XX1234 at Starbucks on 26-Oct-26."
        val parsed = SmsParser.parse(sms)
        assertNotNull(parsed)

        val tx = parsed!!.toTransaction(autoSave = true)
        assertEquals(com.example.spendly.data.model.TransactionStatus.CONFIRMED, tx.status)
        assertEquals(com.example.spendly.data.model.TransactionSource.SMS, tx.source)
    }

    @Test
    fun toTransaction_autoSaveFalse_createsNeedsReviewTransaction() {
        val sms = "Debited USD 25.00 from a/c XX1234 at Starbucks on 26-Oct-26."
        val parsed = SmsParser.parse(sms)
        assertNotNull(parsed)

        val tx = parsed!!.toTransaction(autoSave = false)
        assertEquals(com.example.spendly.data.model.TransactionStatus.NEEDS_REVIEW, tx.status)
    }

    @Test
    fun inferCategory_knowsIndianMerchants() {
        val expected = mapOf(
            "Swiggy Ltd" to Category.FOOD,
            "Swiggy Instamart" to Category.GROCERIES,
            "Blinkit" to Category.GROCERIES,
            "Zepto" to Category.GROCERIES,
            "Rapido" to Category.TRANSPORT,
            "Indian Oil Petrol" to Category.TRANSPORT,
            "IRCTC" to Category.TRAVEL,
            "Airtel" to Category.UTILITIES,
            "KSEB" to Category.UTILITIES,
            "Bookmyshow" to Category.ENTERTAINMENT,
            "Apollo Pharmacy" to Category.HEALTH,
            "Flipkart" to Category.SHOPPING,
            "Netflix" to Category.SUBSCRIPTIONS
        )
        for ((merchant, category) in expected) {
            assertEquals(merchant, category, SmsParser.inferCategory(merchant, ""))
        }
    }

    @Test
    fun inferCategory_matchesWholeWordsOnly() {
        // "cab" inside "Cable", "store" inside "Restore"
        assertEquals(Category.OTHER, SmsParser.inferCategory("Cable Vision", ""))
        assertEquals(Category.OTHER, SmsParser.inferCategory("Restore Point", ""))
    }

    @Test
    fun inferCategory_payeeBeatsTheRestOfTheMessage() {
        assertEquals(Category.GROCERIES, SmsParser.inferCategory("Blinkit", "paid for food order"))
    }

    @Test
    fun isBankSender_rejectsOrdinaryPhoneNumbers() {
        assertTrue(SmsParser.isBankSender("VM-FEDBNK"))
        assertTrue(SmsParser.isBankSender("AD-HDFCBK-S"))
        assertTrue(SmsParser.isBankSender("56161"))
        assertTrue(SmsParser.isBankSender("EmiratesNBD"))
        assertFalse(SmsParser.isBankSender("+919876543210"))
        assertFalse(SmsParser.isBankSender("98765 43210"))
    }

    @Test(timeout = 2000)
    fun parse_aHugeForgedMessageIsQuick() {
        // Passes the debit and account checks, then a long run of digits with no currency
        val body = "Debited from a/c XX1234 " + "9".repeat(200_000)
        SmsParser.parse(body)
    }

    @Test
    fun isBankSender_rejectsAMessageWithNoSender() {
        assertFalse(SmsParser.isBankSender(null))
        assertFalse(SmsParser.isBankSender(""))
        assertFalse(SmsParser.isBankSender("  "))
    }

    @Test
    fun senderId_isTheSameWhicheverOperatorCarriedIt() {
        assertEquals("HDFCBK", SmsParser.senderId("AD-HDFCBK-S"))
        assertEquals("HDFCBK", SmsParser.senderId("VM-HDFCBK"))
        assertEquals("HDFCBK", SmsParser.senderId("jd-hdfcbk"))
        assertEquals("56161", SmsParser.senderId("56161"))
        assertEquals("EMIRATESNBD", SmsParser.senderId("EmiratesNBD"))
    }

    @Test
    fun toTransaction_fromASenderNotYetTrusted_needsReview() {
        val parsed = SmsParser.parse("Debited USD 25.00 from a/c XX1234 at Starbucks on 26-Oct-26.")!!

        assertEquals(com.example.spendly.data.model.TransactionStatus.NEEDS_REVIEW, parsed.toTransaction(autoSave = true, trustedSender = false).status)
        assertEquals(com.example.spendly.data.model.TransactionStatus.CONFIRMED, parsed.toTransaction(autoSave = true, trustedSender = true).status)
    }

    @Test
    fun isSameMessage_matchesOneSmsReadWithTwoDifferentTimes() {
        val body = "Debited Rs 20.00 from a/c X1234 on 04Nov26 18:41 via UPI to Tea Stall. Ref 1.Bal Rs 10.00 -Federal Bank"
        val asItArrived = SmsParser.smsKey(1_000_000L, body)
        val hour = 60 * 60 * 1000L

        // The inbox can give the time it was received where the receiver saw the time it was sent
        assertTrue(SmsParser.isSameMessage(asItArrived, SmsParser.smsKey(1_000_000L + hour, body)))
        assertFalse(SmsParser.isSameMessage(asItArrived, SmsParser.smsKey(1_000_000L + 25 * hour, body)))
        assertFalse(SmsParser.isSameMessage(asItArrived, SmsParser.smsKey(1_000_000L, "$body!")))
    }

    @Test
    fun smsKey_tellsTwoIdenticalPaymentsApart() {
        val body = "Debited Rs 20.00 from a/c X1234 on 04Nov26 18:41 via UPI to Tea Stall. Ref 1.Bal Rs 10.00 -Federal Bank"
        assertEquals(SmsParser.smsKey(1000L, body), SmsParser.smsKey(1000L, " $body "))
        assertNotEquals(SmsParser.smsKey(1000L, body), SmsParser.smsKey(2000L, body))
    }

    @Test
    fun toTransaction_inAnotherCurrencyWithARate_isSavedWithThatRate() {
        val parsed = SmsParser.parse("Your A/C ending 1234 was debited by AED 150.00 at Carrefour on 26-Oct-26.")!!
        val tx = parsed.toTransaction(autoSave = true, defaultCurrency = "INR", rate = 22.9)

        assertEquals(150.0, tx.amount, 0.001)
        assertEquals("AED", tx.currency)
        assertEquals(22.9, tx.rate!!, 0.001)
        assertEquals("INR", tx.rateCurrency)
        assertEquals("ESTIMATED", tx.rateSource)
        assertEquals(com.example.spendly.data.model.TransactionStatus.CONFIRMED, tx.status)
        // In its own currency no rate is kept, whatever is passed
        assertNull(parsed.toTransaction(autoSave = true, defaultCurrency = "AED", rate = 1.0).rate)
    }

    @Test
    fun toTransaction_inAnotherCurrency_needsReview() {
        val parsed = SmsParser.parse("Debited USD 25.00 from a/c XX1234 at Starbucks on 26-Oct-26.")!!

        val tx = parsed.toTransaction(autoSave = true, defaultCurrency = "INR")
        assertEquals(com.example.spendly.data.model.TransactionStatus.NEEDS_REVIEW, tx.status)
        assertEquals("USD", tx.currency)
    }

    @Test
    fun toTransaction_usesTheLearnedCategory() {
        val parsed = SmsParser.parse("Debited Rs 140.00 from a/c X1234 on 04Nov26 18:41 via UPI to Arun K. Ref 1.Bal Rs 4958.03 -Federal Bank")!!

        assertEquals(Category.OTHER, parsed.toTransaction(autoSave = true).category)
        assertEquals(Category.FOOD, parsed.toTransaction(autoSave = true, learnedCategory = Category.FOOD).category)
    }

    @Test
    fun parsePaymentThatDidNotGoThrough_returnsNull() {
        val messages = listOf(
            "Your UPI transaction of Rs 350.00 from A/c XX1234 to UBER INDIA has failed. Any amount debited will be refunded.",
            "Txn of Rs 350.00 from A/c XX1234 at UBER INDIA declined due to insufficient funds",
            "Rs 350.00 debited from A/c XX1234 on 12-12-26 has been reversed. Ref 634512345678"
        )
        for (sms in messages) assertNull(sms, SmsParser.parse(sms))
    }

    @Test
    fun parseUpcomingDebit_returnsNull() {
        val messages = listOf(
            "Dear Customer, Rs 199.00 will be debited from your A/c XX1234 on 15-12-26 towards Netflix AutoPay mandate.",
            "UBER INDIA has requested Rs 350.00 from you. On approval Rs 350.00 will be debited from your account."
        )
        for (sms in messages) assertNull(sms, SmsParser.parse(sms))
    }

    @Test
    fun parseDebitWithAdviceAboutFailures_isStillRecorded() {
        val sms = "Rs 350.00 debited from A/c XX1234 at Zara on 12-12-26. If the payment failed, the amount will be refunded."
        assertEquals(350.0, SmsParser.parse(sms)!!.amount, 0.001)
    }

    @Test
    fun parseBalanceBeforeTheAmount_readsTheAmountSpent() {
        val sms = "Your A/c XX1234 balance is Rs 9,000.00 after Rs 350.00 debited at Zara on 12-12-26"
        assertEquals(350.0, SmsParser.parse(sms)!!.amount, 0.001)
    }

    @Test
    fun parseSentFromAccount_isADebit() {
        val hdfc = SmsParser.parse("Sent Rs.350.00\nFrom HDFC Bank A/C *1234\nTo UBER INDIA\nOn 12/12/26\nRef 634512345678\nNot You?\nCall 18000000000/SMS BLOCK UPI to 7300000000")!!
        assertEquals(350.0, hdfc.amount, 0.001)
        assertEquals("UBER INDIA", hdfc.merchant)
        assertEquals(Category.TRANSPORT, hdfc.category)

        val kotak = SmsParser.parse("Sent Rs.350.00 from Kotak Bank AC X1234 to uber.india@axisbank on 12-12-26.UPI Ref 634512345678. Not you, call us")!!
        assertEquals(350.0, kotak.amount, 0.001)
        assertEquals("Uber India", kotak.merchant)
        assertEquals(Category.TRANSPORT, kotak.category)
    }

    @Test
    fun parseUpiPhoneNumberAddress_leavesThePayeeForReview() {
        val parsed = SmsParser.parse("Sent Rs.350.00 from Kotak Bank AC X1234 to 9800000000@ybl on 12-12-26.UPI Ref 634512345678.")!!
        assertEquals(350.0, parsed.amount, 0.001)
        assertFalse(parsed.isHighConfidence)
    }

    @Test
    fun parseDebitWithNoCurrency_isInRupees() {
        val parsed = SmsParser.parse("Dear UPI user A/C X1234 debited by 350.0 on date 12Dec26 trf to UBER INDIA Refno 634512345678. If not u? call 1800000000. -SBI")!!
        assertEquals(350.0, parsed.amount, 0.001)
        assertEquals("INR", parsed.currency)
        assertEquals("UBER INDIA", parsed.merchant)
        assertEquals(Category.TRANSPORT, parsed.category)
    }

    @Test
    fun parseDrFromAccount_isADebit() {
        val parsed = SmsParser.parse("Rs.350.00 Dr. from A/C XXXXXX1234 and Cr. to uberindia@axisbank. Ref:634512345678. AvlBal:Rs1200.50(2026:12:12 10:11:12). Not you? Call 1800000000")!!
        assertEquals(350.0, parsed.amount, 0.001)
        assertEquals("Uberindia", parsed.merchant)
    }

    @Test
    fun parsePayeeNamedOutsideTheSentence_isRead() {
        val axis = SmsParser.parse("INR 350.00 debited\nA/c no. XX1234\n12-12-26, 10:11:12\nUPI/P2M/634512345678/UBER INDIA\nNot you? SMS BLOCKUPI Cust ID to 919000000000\nAxis Bank")!!
        assertEquals("UBER INDIA", axis.merchant)
        assertTrue(axis.isHighConfidence)

        val icici = SmsParser.parse("ICICI Bank Acct XX123 debited for Rs 350.00 on 12-Dec-26; UBER INDIA credited. UPI:634512345678. Call 1800000000 for dispute.")!!
        assertEquals(350.0, icici.amount, 0.001)
        assertEquals("UBER INDIA", icici.merchant)
        assertTrue(icici.isHighConfidence)
    }
}
