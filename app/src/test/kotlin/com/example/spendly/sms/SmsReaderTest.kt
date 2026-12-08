package com.example.spendly.sms

import org.junit.Assert.assertEquals
import org.junit.Test

class SmsReaderTest {

    @Test
    fun message_blamesThePermissionOnlyWhenTheInboxCouldNotBeRead() {
        assertEquals("Couldn't read SMS. Allow the SMS permission first", SmsScanResult(0, 0, 0, readable = false).message)
    }

    @Test
    fun message_countsWhatWasAddedAndWhatCouldNotBeSaved() {
        assertEquals(
            "Checked 40 SMS from the last 90 days · 3 added · 2 already saved · 1 couldn't be saved",
            SmsScanResult(40, 3, 2, failed = 1).message
        )
    }

    @Test
    fun message_saysAScanStoppedEarlyButKeepsWhatItAdded() {
        assertEquals("Stopped early · 3 added · 0 already saved", SmsScanResult(12, 3, 0, stoppedEarly = true).message)
    }

    @Test
    fun isDismissed_matchesTheSameSmsEvenWhenDatedByItsArrival() {
        val deleted = SmsParser.smsKey(1_762_240_000_000, "Debited Rs 140")
        assertEquals(true, SmsReader.isDismissed(deleted, setOf(deleted)))
        // Read again on a phone with no sent time: an hour later, same text
        assertEquals(true, SmsReader.isDismissed(SmsParser.smsKey(1_762_243_600_000, "Debited Rs 140"), setOf(deleted)))
        assertEquals(false, SmsReader.isDismissed(SmsParser.smsKey(1_762_240_000_000, "Debited Rs 150"), setOf(deleted)))
    }

    @Test
    fun stillScannable_forgetsSmsOlderThanAScanReaches() {
        val day = 24 * 60 * 60 * 1000L
        val now = 1_770_000_000_000
        val recent = SmsParser.smsKey(now - 10 * day, "Debited Rs 140")
        val old = SmsParser.smsKey(now - 120 * day, "Debited Rs 99")
        assertEquals(setOf(recent), SmsReader.stillScannable(setOf(recent, old, "not a key"), now))
    }
}
