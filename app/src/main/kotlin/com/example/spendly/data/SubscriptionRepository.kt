package com.example.spendly.data

import android.content.Context
import androidx.room.withTransaction
import com.example.spendly.data.db.SpendlyDatabase
import com.example.spendly.data.model.Subscription
import com.example.spendly.data.model.SubscriptionStatus
import com.example.spendly.subscriptions.keptTrialMarker
import com.example.spendly.subscriptions.likelyRecorded
import com.example.spendly.subscriptions.prepareForSave
import com.example.spendly.subscriptions.renewalExpense
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.LocalDateTime

/** What a tap on Add did with a renewal. */
sealed interface RecordResult {
    data class Added(val expenseId: Long, val plan: Subscription, val charge: LocalDate) : RecordResult
    // A matching expense was already there, so nothing was added
    data class Found(val plan: Subscription, val charge: LocalDate) : RecordResult
    data object Already : RecordResult
    data object Gone : RecordResult
}

/**
 * Subscriptions: the plans, the one guarded write that turns a renewal into an expense, and a
 * small preferences file of their own (the reminder job's last run, dismissed suggestions), kept
 * apart from spendly_prefs so its writes don't redraw the widgets.
 */
class SubscriptionRepository(private val database: SpendlyDatabase, private val rates: Rates, context: Context) {
    private val dao = database.subscriptionDao()
    private val expenses = database.transactionDao()
    private val store = context.getSharedPreferences("spendly_subscriptions", Context.MODE_PRIVATE)

    fun all(): Flow<List<Subscription>> = dao.all()
    suspend fun byId(id: Long): Subscription? = dao.byId(id)
    suspend fun allOnce(): List<Subscription> = dao.allOnce()
    suspend fun notCancelled(): List<Subscription> = dao.notCancelled()
    suspend fun cancellingOrCancelled(): List<Subscription> = dao.cancellingOrCancelled()

    /**
     * Saves [plan] (a new one has id 0) after the rules in [prepareForSave]: charges before today
     * count as recorded, at least [recordedUpTo], and a first reminder already due counts as seen.
     */
    suspend fun save(plan: Subscription, today: LocalDate, recordedUpTo: LocalDate? = null): Long {
        val old = if (plan.id != 0L) dao.byId(plan.id) else null
        return dao.upsert(prepareForSave(plan, old, today, recordedUpTo))
    }

    /** Puts a plan back exactly as it was, for Undo. */
    suspend fun restore(plan: Subscription) = dao.upsert(plan)

    /**
     * Records [charge] as an expense, exactly once: a double tap, the notification and the app
     * together, or a renewal already typed by hand still leave one expense.
     */
    suspend fun recordRenewal(id: Long, charge: LocalDate, now: LocalDateTime = LocalDateTime.now()): RecordResult =
        database.withTransaction {
            val plan = dao.byId(id) ?: return@withTransaction RecordResult.Gone
            if (plan.lastRecorded != null && !plan.lastRecorded.isBefore(charge)) return@withTransaction RecordResult.Already
            if (likelyRecorded(plan, charge, expenses.between(charge.minusDays(3), charge.plusDays(3)))) {
                dao.markRecorded(id, charge)
                return@withTransaction RecordResult.Found(plan, charge)
            }
            if (dao.markRecorded(id, charge) == 0) return@withTransaction RecordResult.Already
            RecordResult.Added(expenses.insertTransaction(renewalExpense(plan, charge, rates.fx.value, now)), plan, charge)
        }

    /** "Skip": the renewal wasn't charged, so nothing is added and it isn't asked about again. */
    suspend fun skipRenewal(id: Long, charge: LocalDate) {
        dao.markRecorded(id, charge)
    }

    suspend fun remindToCancel(id: Long) = dao.setStatus(id, SubscriptionStatus.TO_CANCEL, null)

    /** "Keep it": a trial's last call doesn't come, and a plan marked to cancel is active again. */
    suspend fun keepIt(id: Long, today: LocalDate) {
        val plan = dao.byId(id) ?: return
        if (plan.status == SubscriptionStatus.TO_CANCEL) dao.setStatus(id, SubscriptionStatus.ACTIVE, null)
        else if (plan.freeTrial && today <= plan.anchor) {
            val (charge, stage) = plan.keptTrialMarker(today)
            dao.markNoticed(id, charge, stage)
        }
        dao.setBankNotice(id, null)
    }

    suspend fun markCancelled(id: Long, today: LocalDate) = dao.setStatus(id, SubscriptionStatus.CANCELLED, today)

    suspend fun markNoticed(id: Long, charge: LocalDate, stage: Int) = dao.markNoticed(id, charge, stage)

    suspend fun setBankNotice(id: Long, day: LocalDate?) = dao.setBankNotice(id, day)

    suspend fun delete(id: Long) = dao.delete(id)

    /** Adds the plans in an import that aren't here yet (by uid); returns how many. */
    suspend fun importPlans(plans: List<Subscription>, today: LocalDate): Int =
        dao.insertNew(plans.map { prepareForSave(it.copy(id = 0), null, today, recordedUpTo = it.lastRecorded) }).count { it != -1L }

    /** Delete all: every plan, the job's last run and the dismissed suggestions. */
    suspend fun clearAll() {
        dao.deleteAll()
        store.edit().clear().apply()
        _dismissed.value = emptySet()
    }

    /** When the reminder job last ran, in epoch millis, or null if it never has. */
    var lastCheck: Long?
        get() = store.getLong(KEY_LAST_CHECK, 0L).takeIf { it > 0 }
        set(value) = store.edit().apply { if (value == null) remove(KEY_LAST_CHECK) else putLong(KEY_LAST_CHECK, value) }.apply()

    private val _dismissed = MutableStateFlow(store.getStringSet(KEY_DISMISSED, emptySet()).orEmpty().toSet())

    /** Payees the user said aren't subscriptions, so they're never suggested again. */
    val dismissed: StateFlow<Set<String>> = _dismissed.asStateFlow()

    fun dismissSuggestion(key: String) {
        val next = _dismissed.value + key
        store.edit().putStringSet(KEY_DISMISSED, next).apply()
        _dismissed.value = next
    }

    private companion object {
        const val KEY_LAST_CHECK = "last_check"
        const val KEY_DISMISSED = "dismissed_suggestions"
    }
}
