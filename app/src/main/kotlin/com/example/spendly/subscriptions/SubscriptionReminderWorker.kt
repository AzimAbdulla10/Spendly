package com.example.spendly.subscriptions

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.spendly.SpendlyApplication
import com.example.spendly.data.SubscriptionRepository
import com.example.spendly.data.model.PaidBy
import com.example.spendly.data.model.Subscription
import com.example.spendly.data.model.Transaction
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * Every 6 hours: posts the reminders that are due (see [dueNotice]), never between 21:00 and
 * 08:00. It reads the database only; nothing goes over the network.
 */
class SubscriptionReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as SpendlyApplication
        try {
            app.subscriptions.lastCheck = System.currentTimeMillis()
            val now = LocalDateTime.now()
            // Nothing is marked while it can't post, so a reminder still due shows once it can
            if (isQuietHour(now.toLocalTime()) || !SubscriptionNotifier.canPost(applicationContext)) return Result.success()
            val today = now.toLocalDate()
            val plans = app.subscriptions.notCancelled()
            val expenses = app.repository.storedBetween(today.minusDays(14), today.plusDays(3))
            val fx = app.rates.fx.value
            for (plan in plans) {
                val notice = dueNotice(plan, today, expenses) ?: continue
                SubscriptionNotifier.post(applicationContext, plan, notice, today, fx)
                app.subscriptions.markNoticed(plan.id, notice.charge, notice.stage)
            }
            SubscriptionNotifier.tidy(applicationContext, plans, today) { addStillWanted(it, today, expenses) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w("Spendly", "Subscription reminders failed: ${e.javaClass.simpleName}")
        }
        return Result.success()
    }
}

/** Whether an add ask for [plan] still applies: its latest renewal isn't recorded or typed yet. */
fun addStillWanted(plan: Subscription, today: LocalDate, expenses: List<Transaction>): Boolean {
    if (plan.paidBy != PaidBy.OTHER) return false
    val charge = plan.lastCharge(today) ?: return false
    return (plan.lastRecorded == null || plan.lastRecorded.isBefore(charge)) && !likelyRecorded(plan, charge, expenses)
}

object SubscriptionReminders {
    private const val WORK = "subscription-reminders"

    /**
     * Runs the reminder job while any plan isn't cancelled, and stops it when none is, so a
     * phone with no plans runs nothing.
     */
    fun schedule(context: Context, on: Boolean, repo: SubscriptionRepository) {
        val work = WorkManager.getInstance(context)
        if (!on) {
            work.cancelUniqueWork(WORK)
            return
        }
        // A job that never runs still shows "Reminders may be late" after a while
        if (repo.lastCheck == null) repo.lastCheck = System.currentTimeMillis()
        work.enqueueUniquePeriodicWork(
            WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SubscriptionReminderWorker>(6, TimeUnit.HOURS).build()
        )
    }
}
