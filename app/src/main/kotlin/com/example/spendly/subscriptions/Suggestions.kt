package com.example.spendly.subscriptions

import com.example.spendly.data.model.Category
import com.example.spendly.data.model.Cycle
import com.example.spendly.data.model.PaidBy
import com.example.spendly.data.model.Subscription
import com.example.spendly.data.model.Transaction
import com.example.spendly.data.model.TransactionSource
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * A payee that has charged about the same amount at a steady interval, offered as "Looks like a
 * subscription". Only a suggestion: nothing is saved until it's tracked, and it can be dismissed.
 */
data class SubscriptionSuggestion(
    // The payee as matched, kept when it's dismissed
    val key: String,
    val name: String,
    val amount: Double,
    val currency: String,
    val category: Category,
    val cycle: Cycle,
    val cycleDays: Int,
    val firstDate: LocalDate,
    val lastDate: LocalDate,
    val count: Int,
    val fromSms: Boolean
) {
    /** The sheet, filled in: renewing on the charge after the latest, which counts as recorded. */
    fun toDraft(today: LocalDate): SubscriptionDraft {
        val draft = SubscriptionDraft(
            name = name,
            amount = amount,
            currency = currency,
            cycle = cycle,
            cycleDays = cycleDays,
            anchor = lastDate,
            paidBy = if (fromSms) PaidBy.BANK else null,
            remindDays = if (cycle == Cycle.YEARLY || cycle == Cycle.QUARTERLY) 7 else 0,
            category = category,
            recordedUpTo = lastDate,
            note = "Filled in from $count payments since ${dayMonth(firstDate)}"
        )
        return draft.copy(renewsOn = draft.toPlan(lastDate)!!.nextCharge(maxOf(today, lastDate.plusDays(1))))
    }
}

// Regular payments that aren't subscriptions: loans, rent, investments, insurance, card bills, cash
private val NotSubscriptions = setOf(
    "emi", "loan", "rent", "sip", "lic", "insurance", "policy", "mutual", "fund", "salary",
    "cred", "card", "bill", "atm", "cash", "self", "transfer"
)

// How far apart charges fall for each cycle Spendly suggests, in days. Weekly is left out: too many
// weekly payments (a cleaner, a shop) aren't subscriptions
private data class Gap(val cycle: Cycle, val days: IntRange, val length: Int, val minGaps: Int)
private val Gaps = listOf(
    // Every 28 days first: a monthly plan has a 30 or 31 day gap among any three
    Gap(Cycle.DAYS, 27..29, 28, 2),
    Gap(Cycle.MONTHLY, 27..34, 30, 2),
    Gap(Cycle.QUARTERLY, 84..96, 91, 2),
    Gap(Cycle.YEARLY, 355..375, 365, 1)
)

/** The payee an expense is grouped by: what was bought, else the payee, in plain lower-case words. */
fun suggestionKey(t: Transaction): String? = words(planName(t)).joinToString(" ").takeIf { it.replace(" ", "").length >= 3 }

/**
 * Payees in [expenses] that look like subscriptions, newest first, at most three. A payee
 * qualifies with three charges at a steady monthly, every-28-days or quarterly gap (two, a year
 * apart, for yearly), each within 10% of the latest amount, the latest still due to come round.
 * Payees already tracked, or [dismissed], are left out.
 */
fun suggestSubscriptions(
    expenses: List<Transaction>,
    plans: List<Subscription>,
    today: LocalDate,
    dismissed: Set<String> = emptySet()
): List<SubscriptionSuggestion> {
    val since = today.minusDays(400)
    return expenses
        .filter { it.amount > 0 && !it.date.isBefore(since) && !it.date.isAfter(today) }
        .groupBy { suggestionKey(it) }
        .mapNotNull { (key, list) -> key?.takeIf { it !in dismissed }?.let { detect(it, list, today) } }
        .filter { s -> plans.none { namesMatch(it.name, s.name) || namesMatch(s.name, it.name) } }
        .sortedByDescending { it.lastDate }
        .take(3)
}

private fun detect(key: String, list: List<Transaction>, today: LocalDate): SubscriptionSuggestion? {
    if (key.split(' ').any { it in NotSubscriptions }) return null
    // One charge a day: two on the same day are one order split, or an SMS and a typed copy
    val charges = list.sortedBy { it.date }.distinctBy { it.date }
    val latest = charges.last()
    val similar = charges.filter { it.currency == latest.currency && abs(it.amount - latest.amount) <= latest.amount * 0.1 }
    if (similar.size < 2) return null
    val lastGap = ChronoUnit.DAYS.between(similar[similar.size - 2].date, latest.date).toInt()
    val gaps = similar.zipWithNext { a, b -> ChronoUnit.DAYS.between(a.date, b.date).toInt() }
    for (gap in Gaps) {
        if (lastGap !in gap.days) continue
        // The run of steady gaps that ends with the latest charge
        val run = gaps.takeLastWhile { it in gap.days }.size
        if (run < gap.minGaps) continue
        val series = similar.takeLast(run + 1)
        // A payee paid often at other amounts (a shop, a food app) isn't one plan
        val others = charges.count { !it.date.isBefore(series.first().date) } - series.size
        if (others > series.size / 2) continue
        // Still running: the next charge isn't long overdue
        if (ChronoUnit.DAYS.between(latest.date, today) > gap.length + 10) return null
        return SubscriptionSuggestion(
            key = key,
            name = planName(latest),
            amount = latest.amount,
            currency = latest.currency,
            category = latest.category,
            cycle = gap.cycle,
            cycleDays = if (gap.cycle == Cycle.DAYS) gap.length else 28,
            firstDate = series.first().date,
            lastDate = latest.date,
            count = series.size,
            fromSms = latest.source == TransactionSource.SMS
        )
    }
    return null
}
