package com.example.spendly

import android.app.Application
import android.util.Log
import com.example.spendly.data.Rates
import com.example.spendly.data.SpendlyPreferences
import com.example.spendly.data.SubscriptionRepository
import com.example.spendly.data.TransactionRepository
import com.example.spendly.data.db.SpendlyDatabase
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.example.spendly.data.model.SubscriptionStatus
import com.example.spendly.subscriptions.SubscriptionNotifier
import com.example.spendly.subscriptions.SubscriptionReminders
import com.example.spendly.subscriptions.addStillWanted
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.spendly.widget.updateSpendlyWidgets

class SpendlyApplication : Application() {
    val database by lazy { SpendlyDatabase.getDatabase(this) }
    val preferences by lazy { SpendlyPreferences(this) }
    val rates by lazy { Rates(this, preferences.defaultCurrency) }
    val repository by lazy { TransactionRepository(database.transactionDao(), rates) }
    val subscriptions by lazy { SubscriptionRepository(database, rates, this) }

    // Background work here is widgets and rates: a failure in it, such as the widget host having
    // died, must never take the app down. Only the exception's class is logged, never its message
    private val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default +
            CoroutineExceptionHandler { _, e -> Log.w("Spendly", "Background work failed: ${e.javaClass.simpleName}") }
    )

    override fun onCreate() {
        super.onCreate()
        // Home screen widgets follow every change: adds, edits, deletes and SMS imports,
        // plus settings such as currency and the widget options
        appScope.launch {
            repository.getAllTransactions().conflate().collect { refreshWidgets() }
        }
        preferences.onChange { refreshWidgets() }
        // Subscription reminders run only while a plan isn't cancelled; Delete all stops them
        appScope.launch {
            subscriptions.all()
                .map { plans -> plans.any { it.status != SubscriptionStatus.CANCELLED } }
                .distinctUntilChanged()
                .collect { SubscriptionReminders.schedule(this@SpendlyApplication, it, subscriptions) }
        }
        // A reminder for a plan just cancelled or deleted, or an add ask just answered, goes at once
        appScope.launch {
            subscriptions.all().conflate().collect { plans ->
                val today = LocalDate.now()
                val expenses = repository.storedBetween(today.minusDays(14), today.plusDays(3))
                SubscriptionNotifier.tidy(this@SpendlyApplication, plans, today) { addStillWanted(it, today, expenses) }
            }
        }
        // One sync at a time; a request while one runs makes exactly one more run after it
        appScope.launch {
            for (request in rateSync) {
                try {
                    rates.refresh()
                    repository.settleRates()
                } catch (e: Exception) {
                    // A failed sync is tried again on the next one; the loop has to outlive it
                    if (e is CancellationException) throw e
                    rates.debugLog("Rate sync failed: ${e.javaClass.simpleName}")
                }
            }
        }
        syncRates()
    }

    private val rateSync = Channel<Unit>(Channel.CONFLATED)

    /**
     * Brings the rates up to date and settles expenses saved with a guessed one. Does nothing
     * without a connection, and nothing in the app waits for it.
     */
    fun syncRates() {
        rateSync.trySend(Unit)
    }

    private var widgetRefresh: Job? = null

    /**
     * Redraws every widget once a burst of changes settles: a settings change or a slider drag
     * becomes one refresh, not one per saved value. Synchronized: it's called from the main
     * thread and from background collectors, and two at once could each keep a refresh running.
     */
    @Synchronized
    fun refreshWidgets() {
        widgetRefresh?.cancel()
        widgetRefresh = appScope.launch {
            delay(100)
            updateSpendlyWidgets(this@SpendlyApplication)
        }
    }
}
