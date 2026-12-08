package com.example.spendly.sms

import android.content.Context
import android.provider.Telephony
import com.example.spendly.data.Fx
import com.example.spendly.data.SpendlyPreferences
import com.example.spendly.data.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

data class SmsScanResult(
    val scannedCount: Int,
    val importedCount: Int,
    val skippedDuplicates: Int,
    // False when the inbox couldn't be read at all (no permission, or the phone refused)
    val readable: Boolean = true,
    // Bank SMS that couldn't be saved; the rest of the scan carried on
    val failed: Int = 0,
    // True when something other than the permission stopped the scan part way
    val stoppedEarly: Boolean = false
) {
    val message: String
        get() = if (!readable) "Couldn't read SMS. Allow the SMS permission first"
            else listOfNotNull(
                if (stoppedEarly) "Stopped early" else "Checked $scannedCount SMS from the last 90 days",
                "$importedCount added",
                "$skippedDuplicates already saved",
                if (failed > 0) "$failed couldn't be saved" else null
            ).joinToString(" \u00B7 ")
}

object SmsReader {
    /** How far back "Scan past SMS" looks. */
    const val ScanDays = 90L

    /** Of the deleted SMS remembered, the ones a scan could still find; older ones can be forgotten. */
    internal fun stillScannable(keys: Set<String>, now: Long): Set<String> = keys.filterTo(HashSet()) { key ->
        val sent = key.substringBefore(':').toLongOrNull() ?: return@filterTo false
        // A day to spare, for a phone that keeps no sent time and dates an SMS by its arrival
        now - sent <= (ScanDays + 1) * 24 * 60 * 60 * 1000
    }

    /** Whether the SMS with [key] had its expense deleted, so a scan leaves it out. */
    internal fun isDismissed(key: String, dismissed: Set<String>): Boolean =
        dismissed.any { SmsParser.isSameMessage(key, it) }

    suspend fun scanInbox(
        context: Context,
        repository: TransactionRepository,
        preferences: SpendlyPreferences,
        fx: Fx
    ): SmsScanResult = withContext(Dispatchers.IO) {
        var scanned = 0
        var imported = 0
        var duplicates = 0
        var readable = true
        var failed = 0
        var stoppedEarly = false
        val since = System.currentTimeMillis() - ScanDays * 24 * 60 * 60 * 1000
        val defaultCurrency = preferences.defaultCurrency
        val dismissed = preferences.dismissedSms

        try {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(
                    Telephony.Sms.Inbox.ADDRESS,
                    Telephony.Sms.Inbox.BODY,
                    Telephony.Sms.Inbox.DATE,
                    Telephony.Sms.Inbox.DATE_SENT
                ),
                "${Telephony.Sms.Inbox.DATE} >= ?",
                arrayOf(since.toString()),
                "${Telephony.Sms.Inbox.DATE} DESC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    scanned++
                    // One SMS that can't be read or saved is counted, and the scan goes on
                    try {
                        val address = cursor.getString(0)
                        if (!SmsParser.isBankSender(address)) continue
                        val sender = SmsParser.senderId(address)
                        val body = cursor.getString(1) ?: continue
                        val parsed = SmsParser.parse(body) ?: continue

                        // The time the bank sent it, which is what the receiver sees as it arrives
                        val received = cursor.getLong(2)
                        val sentTimeKnown = cursor.getLong(3) > 0
                        val sent = if (sentTimeKnown) cursor.getLong(3) else received
                        val sentAt = Instant.ofEpochMilli(sent).atZone(ZoneId.systemDefault()).toLocalDateTime()
                        val key = SmsParser.smsKey(sent, body)
                        // Its expense was deleted, so it stays deleted
                        if (isDismissed(key, dismissed)) continue

                        val saved = !repository.isSmsRecorded(key, parsed.merchant, parsed.amount, sentAt.toLocalDate(), sentTimeKnown) &&
                            repository.addSms(
                                parsed.toTransaction(
                                    autoSave = true,
                                    date = sentAt.toLocalDate(),
                                    time = sentAt.toLocalTime().withNano(0),
                                    smsKey = key,
                                    defaultCurrency = defaultCurrency,
                                    learnedCategory = preferences.learnedCategory(parsed.merchant),
                                    rate = fx.rate(parsed.currency, defaultCurrency),
                                    sender = sender,
                                    trustedSender = preferences.isTrustedSender(sender)
                                )
                            ) != null
                        if (saved) imported++ else duplicates++
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        failed++
                    }
                }
            } ?: run { readable = false }
        } catch (e: SecurityException) {
            readable = false
        } catch (e: Exception) {
            // A scan stopped because the screen went away isn't a failed one
            if (e is kotlinx.coroutines.CancellationException) throw e
            stoppedEarly = true
        }

        SmsScanResult(scanned, imported, duplicates, readable, failed, stoppedEarly)
    }
}
