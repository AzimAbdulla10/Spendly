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
}
