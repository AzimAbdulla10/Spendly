package com.example.spendly.subscriptions

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.spendly.SpendlyApplication
import com.example.spendly.data.RecordResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * The buttons on subscription reminders: they act without opening the app, then close the
 * notification or leave a short confirmation. Only the class of a failure is ever logged.
 */
class SubscriptionActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // spendly://subscription/<id>/<action>/<yyyy-MM-dd>
        val parts = intent.data?.pathSegments ?: return
        val id = parts.getOrNull(0)?.toLongOrNull() ?: return
        val action = NoticeAction.entries.firstOrNull { it.name == parts.getOrNull(1) } ?: return
        val charge = runCatching { LocalDate.parse(parts.getOrNull(2)) }.getOrNull() ?: return
        val app = context.applicationContext as SpendlyApplication
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                handle(app, id, action, charge)
            } catch (e: Exception) {
                Log.w("Spendly", "Subscription action failed: ${e.javaClass.simpleName}")
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(app: SpendlyApplication, id: Long, action: NoticeAction, charge: LocalDate) {
        val repo = app.subscriptions
        val tag = if (action == NoticeAction.ADD || action == NoticeAction.SKIP) SubscriptionNotifier.TAG_ADD else SubscriptionNotifier.TAG
        val plan = repo.byId(id)
        // Gone (deleted, or Delete all), or a date that's no longer one of its charges: just close it
        if (plan == null || plan.nextCharge(charge) != charge) {
            SubscriptionNotifier.cancel(app, tag, id)
            return
        }
        val today = LocalDate.now()
        val fx = app.rates.fx.value
        when (action) {
            NoticeAction.CANCELLED -> {
                repo.markCancelled(id, today)
                SubscriptionNotifier.cancel(app, SubscriptionNotifier.TAG_ADD, id)
                SubscriptionNotifier.confirm(app, tag, id, cancelledText(plan))
            }
            NoticeAction.KEEP -> {
                repo.keepIt(id, today)
                SubscriptionNotifier.cancel(app, tag, id)
            }
            NoticeAction.REMIND_TO_CANCEL -> {
                repo.remindToCancel(id)
                SubscriptionNotifier.confirm(app, tag, id, willRemindText(plan, plan.nextCancellable(today)))
            }
            NoticeAction.ADD -> when (val result = repo.recordRenewal(id, charge)) {
                is RecordResult.Added -> SubscriptionNotifier.confirm(app, tag, id, addedText(plan, charge, fx))
                is RecordResult.Found -> SubscriptionNotifier.confirm(app, tag, id, alreadyText(plan, charge, fx))
                else -> SubscriptionNotifier.cancel(app, tag, id)
            }
            NoticeAction.SKIP -> {
                repo.skipRenewal(id, charge)
                SubscriptionNotifier.cancel(app, tag, id)
            }
        }
    }
}
