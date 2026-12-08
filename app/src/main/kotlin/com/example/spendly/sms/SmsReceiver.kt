package com.example.spendly.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.example.spendly.SpendlyApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

// No message text is ever logged, only an error's type: an SMS can hold a one-time password or a balance
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val app = context.applicationContext as? SpendlyApplication ?: return
        // Nothing here may crash the receiver: anything that goes wrong is left for a rescan
        try {
            receive(app, intent)
        } catch (e: Exception) {
            missed(app, e)
        }
    }

    private fun receive(app: SpendlyApplication, intent: Intent) {
        // "Read bank SMS" in Settings is the off switch
        if (!app.preferences.isSmsAutoSaveEnabled) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)?.takeIf { it.isNotEmpty() } ?: return
        val first = messages.first()
        val address = first.originatingAddress
        if (!SmsParser.isBankSender(address)) return
        val sender = SmsParser.senderId(address!!)

        val fullBody = messages.joinToString("") { it.displayMessageBody ?: "" }
        val parsed = SmsParser.parse(fullBody) ?: return

        val sent = first.timestampMillis.takeIf { it > 0 } ?: System.currentTimeMillis()
        val sentAt = Instant.ofEpochMilli(sent).atZone(ZoneId.systemDefault()).toLocalDateTime()
        val key = SmsParser.smsKey(sent, fullBody)
        val transaction = parsed.toTransaction(
            autoSave = true,
            date = sentAt.toLocalDate(),
            time = sentAt.toLocalTime().withNano(0),
            smsKey = key,
            defaultCurrency = app.preferences.defaultCurrency,
            learnedCategory = app.preferences.learnedCategory(parsed.merchant),
            rate = app.rates.fx.value.rate(parsed.currency),
            sender = sender,
            trustedSender = app.preferences.isTrustedSender(sender)
        )

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (!app.repository.isSmsRecorded(key, transaction.merchant, transaction.amount, transaction.date)) {
                    val id = app.repository.addSms(transaction) ?: return@launch
                    // The expense is saved: a notification that fails doesn't need a rescan
                    try {
                        SmsNotifier.notifyNewExpense(app, transaction.copy(id = id), app.preferences.defaultCurrency)
                    } catch (e: Exception) {
                        Log.w(Tag, "Notification failed: ${e.javaClass.simpleName}")
                    }
                    app.syncRates()
                }
            } catch (e: Exception) {
                missed(app, e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    /** An SMS that wasn't saved: the inbox is scanned when the app next opens. Only the error's type is logged. */
    private fun missed(app: SpendlyApplication, e: Exception) {
        app.preferences.needsSmsRescan = true
        Log.w(Tag, "Bank SMS not saved: ${e.javaClass.simpleName}")
    }

    private companion object {
        const val Tag = "SmsReceiver"
    }
}
