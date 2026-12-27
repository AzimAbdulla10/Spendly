package com.example.spendly.subscriptions

import com.example.spendly.data.Fx
import com.example.spendly.data.RateSource
import com.example.spendly.data.currencySymbol
import com.example.spendly.data.foreignSymbol
import com.example.spendly.data.formatMoney
import com.example.spendly.data.model.Category
import com.example.spendly.data.model.Cycle
import com.example.spendly.data.model.PaidBy
import com.example.spendly.data.model.Subscription
import com.example.spendly.data.model.SubscriptionStatus
import com.example.spendly.data.model.Transaction
import com.example.spendly.data.model.TransactionSource
import com.example.spendly.data.model.TransactionStatus
import com.example.spendly.data.sumMoney
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

// The rules behind subscriptions: when each charge falls, what a plan costs a month, and whether
// a renewal is already in the expenses. Pure functions, so every rule has a JVM test

private const val DaysPerMonth = 30.4375

/** Days between charges for a custom cycle: 7 to 365, and 28 (a mobile recharge) when unset. */
val Subscription.everyDays: Int get() = if (cycleDays == 0) 28 else cycleDays.coerceIn(7, 365)

/**
 * The [n]th charge, counted from the anchor rather than from the charge before, so a plan billed
 * on the 31st comes back to the 31st after a short month.
 */
fun Subscription.chargeOn(n: Int): LocalDate = when (cycle) {
    Cycle.WEEKLY -> anchor.plusWeeks(n.toLong())
    Cycle.MONTHLY -> anchor.plusMonths(n.toLong())
    Cycle.QUARTERLY -> anchor.plusMonths(3L * n)
    Cycle.YEARLY -> anchor.plusYears(n.toLong())
    Cycle.DAYS -> anchor.plusDays(everyDays.toLong() * n)
}

// The first charge on or after [on]: estimated from the gap, then checked upward, so a plan left
// unopened for years isn't walked from its anchor
private fun Subscription.indexOnOrAfter(on: LocalDate): Int {
    if (!on.isAfter(anchor)) return 0
    val estimate = when (cycle) {
        Cycle.WEEKLY -> ChronoUnit.DAYS.between(anchor, on) / 7
        Cycle.MONTHLY -> ChronoUnit.MONTHS.between(anchor, on)
        Cycle.QUARTERLY -> ChronoUnit.MONTHS.between(anchor, on) / 3
        Cycle.YEARLY -> ChronoUnit.YEARS.between(anchor, on)
        Cycle.DAYS -> ChronoUnit.DAYS.between(anchor, on) / everyDays
    }.toInt()
    var n = maxOf(0, estimate - 1)
    while (chargeOn(n).isBefore(on)) n++
    return n
}

/** The first charge on or after [on]; before the anchor, the anchor. */
fun Subscription.nextCharge(on: LocalDate): LocalDate = chargeOn(indexOnOrAfter(on))

/** The latest charge on or before [on], or null before the anchor. */
fun Subscription.lastCharge(on: LocalDate): LocalDate? {
    if (on.isBefore(anchor)) return null
    val n = indexOnOrAfter(on)
    return chargeOn(n).takeIf { it == on } ?: chargeOn(n - 1)
}

/** Still free: the charge on the anchor is the first paid one. */
fun Subscription.isOnTrial(today: LocalDate): Boolean = freeTrial && today.isBefore(anchor)

/** A charge worth a last call: a trial's first, or any charge of a plan marked to cancel. */
fun Subscription.isDeciding(charge: LocalDate): Boolean =
    (freeTrial && charge == anchor) || status == SubscriptionStatus.TO_CANCEL

/** Spendly assumes a plan can be cancelled up to the day before it charges. */
fun cancelBy(charge: LocalDate): LocalDate = charge.minusDays(1)

/** The next charge still to come: on a renewal day that's already recorded, the one after it. */
fun Subscription.upcomingCharge(today: LocalDate): LocalDate =
    nextCharge(today).let { if (lastRecorded != null && !lastRecorded.isBefore(it)) nextCharge(lastRecorded.plusDays(1)) else it }

/** The next charge that can still be cancelled: on a renewal day, the one after it. */
fun Subscription.nextCancellable(today: LocalDate): LocalDate =
    nextCharge(today).let { if (cancelBy(it).isBefore(today)) nextCharge(today.plusDays(1)) else it }

/** The first day of a deciding charge's reminders: its first reminder, or the last call. */
fun Subscription.cancelWindowStart(charge: LocalDate): LocalDate = charge.minusDays(maxOf(remindDays, 1).toLong())

private val Subscription.monthFactor: Double get() = when (cycle) {
    Cycle.WEEKLY -> DaysPerMonth / 7
    Cycle.MONTHLY -> 1.0
    Cycle.QUARTERLY -> 1.0 / 3
    Cycle.YEARLY -> 1.0 / 12
    Cycle.DAYS -> DaysPerMonth / everyDays
}

/** What the plan costs a month in its own currency, at full precision. */
fun Subscription.ownPerMonth(): Double = amount * monthFactor

/** What the plan costs a month in the display currency, from the latest rates on the phone. */
fun Subscription.perMonth(fx: Fx): Double = ownPerMonth() * (fx.rate(currency) ?: 1.0)

// ---- Words and figures

private val DayMonth = DateTimeFormatter.ofPattern("d MMM")
private val DayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy")
private val WeekdayName = DateTimeFormatter.ofPattern("EEEE")

fun dayMonth(date: LocalDate): String = date.format(DayMonth)

fun ordinal(day: Int): String {
    val suffix = if (day % 100 in 11..13) "th" else when (day % 10) {
        1 -> "st"
        2 -> "nd"
        3 -> "rd"
        else -> "th"
    }
    return "$day$suffix"
}

/** "a month", "every 3 months", "every 28 days": how often an amount is paid. */
fun cycleWord(cycle: Cycle, everyDays: Int = 28): String = when (cycle) {
    Cycle.WEEKLY -> "a week"
    Cycle.MONTHLY -> "a month"
    Cycle.QUARTERLY -> "every 3 months"
    Cycle.YEARLY -> "a year"
    Cycle.DAYS -> "every $everyDays days"
}

val Subscription.cycleWord: String get() = cycleWord(cycle, everyDays)

/** The line under "Renews on": when the charges after that date fall. */
fun scheduleCaption(cycle: Cycle, everyDays: Int, anchor: LocalDate): String {
    val day = anchor.dayOfMonth
    val shortMonths = if (day >= 29) ", or the last day of shorter months" else ""
    return when (cycle) {
        Cycle.WEEKLY -> "Then every ${anchor.format(WeekdayName)}"
        Cycle.MONTHLY -> "Then every month on the ${ordinal(day)}$shortMonths"
        Cycle.QUARTERLY -> "Then every 3 months on the ${ordinal(day)}$shortMonths"
        Cycle.YEARLY ->
            if (anchor.monthValue == 2 && day == 29) "Then every year on 29 Feb, or 28 Feb"
            else "Then every year on ${dayMonth(anchor)}"
        Cycle.DAYS -> "Then every $everyDays days"
    }
}

/** "Renews today", "Renews in 7 days · 1 Jan", "Renews 15 Jan", "Renews 3 Mar 2028". */
fun renewsCaption(next: LocalDate, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(today, next)
    return when {
        days <= 0L -> "Renews today"
        days == 1L -> "Renews tomorrow"
        days < 14 -> "Renews in $days days \u00B7 ${dayMonth(next)}"
        days > 180 -> "Renews ${next.format(DayMonthYear)}"
        else -> "Renews ${dayMonth(next)}"
    }
}

/** The symbol for [code] beside the display currency: a foreign dollar says which. */
fun symbolFor(code: String, display: String): String = if (code == display) currencySymbol(code) else foreignSymbol(code)

/** One charge as billed, with its paise: "₹649.00", "USD 20.00". */
fun Subscription.priceText(display: String): String = formatMoney(symbolFor(currency, display), amount, 2)

/** A figure in the display currency, in whole units: "₹1,882". */
fun approx(display: String, value: Double): String = formatMoney(currencySymbol(display), value, 0)

// ---- Matching a plan against expenses

private val NotLetterOrDigit = Regex("[^\\p{L}\\p{N}]+")

internal fun words(text: String): List<String> = text.lowercase().split(NotLetterOrDigit).filter { it.isNotEmpty() }

/**
 * Whether [text] names the plan [name], as whole words: Netflix matches NETFLIX.COM and
 * spotify@hdfcbank's spotify, JioHotstar matches Jio Hotstar, but Amazon Prime doesn't match
 * Amazon Pay and Gym doesn't match Gymkhana. A name under 3 letters never matches.
 */
fun namesMatch(name: String, text: String): Boolean {
    val wanted = words(name).joinToString("")
    if (wanted.length < 3) return false
    val found = words(text)
    // Any run of whole words, written together, that spells the name
    for (start in found.indices) {
        val run = StringBuilder()
        for (end in start until minOf(found.size, start + 5)) {
            run.append(found[end])
            if (run.length > wanted.length) break
            if (run.length == wanted.length && run.toString() == wanted) return true
        }
    }
    return false
}

private fun Transaction.names(name: String) =
    namesMatch(name, item) || namesMatch(name, merchant) || namesMatch(name, notes)

/**
 * Whether [charge] looks already recorded: an expense within 3 days of it that names the plan.
 * A UPI or bank plan also takes the exact amount, or an SMS from an unknown payee at half to
 * double it, because AutoPay debits often arrive with the name cut off.
 */
fun likelyRecorded(plan: Subscription, charge: LocalDate, expenses: List<Transaction>): Boolean {
    val from = charge.minusDays(3)
    val to = charge.plusDays(3)
    return expenses.any { e ->
        !e.date.isBefore(from) && !e.date.isAfter(to) && (
            e.names(plan.name) ||
                (plan.paidBy == PaidBy.BANK && e.currency == plan.currency && (
                    kotlin.math.abs(e.amount - plan.amount) < 0.005 ||
                        (e.source == TransactionSource.SMS && e.merchant == "Unknown Merchant" && e.amount in plan.amount * 0.5..plan.amount * 2)
                    ))
            )
    }
}

// ---- Making plans and renewal expenses

/** What the subscription sheet starts from: a new plan, an expense, a suggestion or a saved plan. */
data class SubscriptionDraft(
    val name: String = "",
    val amount: Double? = null,
    val currency: String,
    val cycle: Cycle = Cycle.MONTHLY,
    val cycleDays: Int = 28,
    // The stored anchor, kept unless a date is picked, so a plan billed on the 31st keeps its day
    val anchor: LocalDate? = null,
    val renewsOn: LocalDate? = null,
    val freeTrial: Boolean = false,
    val paidBy: PaidBy? = null,
    val remindDays: Int = 0,
    val category: Category = Category.SUBSCRIPTIONS,
    // A charge already in the expenses, never asked about
    val recordedUpTo: LocalDate? = null,
    // Where it was filled in from: "Filled in from your expense on 20 Dec"
    val note: String? = null
)

/** The name an expense gives a plan: what was bought, else the payee unless it's unknown. */
fun planName(t: Transaction): String =
    t.item.trim().ifBlank { t.merchant.trim().takeUnless { it == "Unknown Merchant" }.orEmpty() }

/**
 * A plan filled in from [t]: monthly from its date, renewing next on the charge after today. Paid
 * by is UPI or bank for an SMS expense and left to choose for a typed one.
 */
fun fromExpense(t: Transaction, today: LocalDate): SubscriptionDraft {
    val draft = SubscriptionDraft(
        name = planName(t),
        amount = t.amount,
        currency = t.currency,
        anchor = t.date,
        paidBy = if (t.source == TransactionSource.SMS) PaidBy.BANK else null,
        category = t.category,
        recordedUpTo = t.date,
        note = "Filled in from your expense on ${dayMonth(t.date)}"
    )
    return draft.copy(renewsOn = draft.toPlan(t.date)!!.nextCharge(maxOf(today, t.date.plusDays(1))))
}

/** The plan a draft describes, anchored on [anchor], or null while it's missing something. */
fun SubscriptionDraft.toPlan(anchor: LocalDate? = this.anchor ?: renewsOn, base: Subscription? = null): Subscription? {
    val amount = amount?.takeIf { it > 0 } ?: return null
    anchor ?: return null
    val plan = base ?: Subscription(name = name.trim(), amount = amount, currency = currency, anchor = anchor, paidBy = paidBy ?: PaidBy.OTHER)
    return plan.copy(
        name = name.trim(),
        amount = amount,
        currency = currency,
        category = category,
        cycle = cycle,
        cycleDays = if (cycle == Cycle.DAYS) cycleDays else 0,
        anchor = anchor,
        freeTrial = freeTrial,
        paidBy = paidBy ?: PaidBy.OTHER,
        remindDays = remindDays
    )
}

/** A saved plan as the sheet shows it: renewing next on the charge from today. */
fun Subscription.toDraft(today: LocalDate): SubscriptionDraft = SubscriptionDraft(
    name = name,
    amount = amount,
    currency = currency,
    cycle = cycle,
    cycleDays = everyDays,
    anchor = anchor,
    renewsOn = upcomingCharge(today),
    // A trial that has ended is an ordinary plan now
    freeTrial = isOnTrial(today) || (freeTrial && today == anchor),
    paidBy = paidBy,
    remindDays = remindDays,
    category = category
)

/**
 * The expense a tap on Add makes for [charge]: as billed, dated on the charge, with the time only
 * when that's today. In another currency it takes the latest rate on the phone, marked LATEST so
 * no request ever names the plan's currency and day.
 */
fun renewalExpense(plan: Subscription, charge: LocalDate, fx: Fx, now: LocalDateTime): Transaction {
    val rate = if (plan.currency == fx.display) null else fx.rate(plan.currency)
    return Transaction(
        amount = plan.amount,
        currency = plan.currency,
        merchant = "",
        category = plan.category,
        date = charge,
        time = if (charge == now.toLocalDate()) now.toLocalTime().withNano(0) else null,
        item = plan.name,
        source = TransactionSource.MANUAL,
        status = TransactionStatus.CONFIRMED,
        rate = rate,
        rateCurrency = if (rate != null) fx.display else null,
        rateSource = if (rate != null) RateSource.LATEST else RateSource.NONE
    )
}

/**
 * The plan as it should be saved: a new or rescheduled plan counts the charges before today as
 * recorded (at least [recordedUpTo]) and starts its reminders afresh, and a first reminder already
 * due counts as seen. A last call or an add ask never does.
 */
fun prepareForSave(plan: Subscription, old: Subscription?, today: LocalDate, recordedUpTo: LocalDate? = null): Subscription {
    val rescheduled = old == null || old.anchor != plan.anchor || old.cycle != plan.cycle ||
        old.cycleDays != plan.cycleDays || old.freeTrial != plan.freeTrial
    var p = plan
    if (rescheduled) {
        val recorded = listOfNotNull(p.lastCharge(today.minusDays(1)), recordedUpTo, old?.lastRecorded).maxOrNull()
        p = p.copy(lastRecorded = recorded, noticeFor = null, noticeStage = 0)
    }
    val due = dueNotice(p, today, emptyList())
    if (due != null && due.stage == 1) p = p.copy(noticeFor = due.charge, noticeStage = 1)
    return p
}

// ---- What each plan needs, for the screens

/** An Other plan's latest charge that's waiting to be added, if any. */
fun Subscription.waitingCharge(today: LocalDate, expenses: List<Transaction>): LocalDate? {
    if (status == SubscriptionStatus.CANCELLED || paidBy != PaidBy.OTHER) return null
    val charge = lastCharge(today) ?: return null
    if (lastRecorded != null && !lastRecorded.isBefore(charge)) return null
    // A charge that might still be cancelled on the day is asked about from the next day
    if (isDeciding(charge) && charge == today) return null
    return charge.takeUnless { likelyRecorded(this, it, expenses) }
}

/** A UPI or bank plan's charge with no bank SMS for it 2 days on, if any. */
fun Subscription.missingBankSms(today: LocalDate, expenses: List<Transaction>): LocalDate? {
    if (status == SubscriptionStatus.CANCELLED || paidBy != PaidBy.BANK) return null
    val charge = lastCharge(today.minusDays(2)) ?: return null
    if (lastRecorded != null && !lastRecorded.isBefore(charge)) return null
    return charge.takeUnless { likelyRecorded(this, it, expenses) }
}

/** A bank AutoPay notice named the plan today or in the two days before. */
fun Subscription.recentBankNotice(today: LocalDate): Boolean =
    bankNoticeOn != null && !bankNoticeOn.isBefore(today.minusDays(2)) && !bankNoticeOn.isAfter(today)

/** One row on the Subscriptions screen or Home's tile. */
data class PlanRow(
    val plan: Subscription,
    val next: LocalDate,
    val caption: String,
    val amber: Boolean,
    val price: String,
    val per: String,
    // A renewal that can be added now with one tap (Other plans)
    val addCharge: LocalDate? = null,
    // A UPI or bank renewal no SMS turned up for
    val missingCharge: LocalDate? = null,
    val sortDate: LocalDate = next
) {
    val needsYou: Boolean get() = amber || addCharge != null || missingCharge != null
}

fun planRow(plan: Subscription, today: LocalDate, expenses: List<Transaction>, fx: Fx): PlanRow {
    val display = fx.display
    val price = plan.priceText(display)
    val rate = fx.rate(plan.currency)
    val next = plan.upcomingCharge(today)
    // Kept in whole phrases ("a month", "30 Dec"), so a narrow column wraps between them
    fun glue(text: String) = text.replace(' ', '\u00A0')
    val per = when {
        plan.isOnTrial(today) -> "${glue(plan.cycleWord)} ${glue("from " + dayMonth(plan.anchor))}"
        plan.currency != display && rate != null -> "${glue("\u2248 " + approx(display, plan.amount * rate))} ${glue(plan.cycleWord)}"
        else -> plan.cycleWord
    }
    if (plan.status == SubscriptionStatus.CANCELLED) {
        val on = plan.cancelledOn
        val until = on?.let { plan.nextCharge(it.plusDays(1)) }
        val caption = when {
            plan.recentBankNotice(today) -> "Bank says AutoPay is still on"
            on == null -> "Cancelled"
            until != null && today.isBefore(until) -> "Cancelled ${dayMonth(on)} \u00B7 until ${dayMonth(until)}"
            else -> "Cancelled ${dayMonth(on)}"
        }
        return PlanRow(plan, next, caption, plan.recentBankNotice(today), price, plan.cycleWord, sortDate = on ?: plan.anchor)
    }
    val waiting = plan.waitingCharge(today, expenses)
    val missing = plan.missingBankSms(today, expenses)
    val deciding = plan.isDeciding(next)
    val inWindow = deciding && !today.isBefore(plan.cancelWindowStart(next))
    val cancelDay = dayMonth(cancelBy(next))
    val (caption, amber) = when {
        waiting != null ->
            (if (waiting == today) "Renews today \u00B7 not added yet" else "Renewed ${dayMonth(waiting)} \u00B7 not added yet") to true
        plan.recentBankNotice(today) && plan.status == SubscriptionStatus.TO_CANCEL ->
            "Bank AutoPay notice ${noticeDay(plan.bankNoticeOn!!, today)} \u00B7 cancel by $cancelDay" to true
        plan.freeTrial && next == plan.anchor ->
            (if (today == next) "Free trial ends today" else "Free trial \u00B7 cancel by $cancelDay") to inWindow
        plan.status == SubscriptionStatus.TO_CANCEL ->
            (if (today == next) "Renews today" else "Cancel by $cancelDay \u00B7 renews ${dayMonth(next)}") to inWindow
        missing != null -> "No bank SMS seen for ${dayMonth(missing)}" to false
        else -> renewsCaption(next, today) to false
    }
    val sortDate = waiting ?: missing ?: if (amber) cancelBy(next) else next
    return PlanRow(plan, next, caption, amber, price, per, waiting, missing, sortDate)
}

private fun noticeDay(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "today"
    today.minusDays(1) -> "yesterday"
    else -> "on ${dayMonth(day)}"
}

/** What one other currency's plans cost a month: in that currency, and converted. */
data class AbroadLine(val currency: String, val own: Double, val converted: Double)

data class SubscriptionSummary(
    val plans: List<Subscription> = emptyList(),
    val monthly: Double = 0.0,
    val activeCount: Int = 0,
    val abroad: List<AbroadLine> = emptyList(),
    val trialLines: List<String> = emptyList(),
    val rows: List<PlanRow> = emptyList(),
    val cancelled: List<PlanRow> = emptyList(),
    val suggestions: List<SubscriptionSuggestion> = emptyList()
) {
    val yearly: Double get() = monthly * 12
    val isEmpty: Boolean get() = plans.isEmpty()

    /** Home's tile: what needs you or renews in the next two weeks, at most three. */
    fun upcoming(today: LocalDate): List<PlanRow> =
        rows.filter { it.needsYou || !it.next.isAfter(today.plusDays(14)) }.take(3)
}

/**
 * Everything the Subscriptions screen and Home's tile show. Trials and cancelled plans are left
 * out of the monthly figure; a plan marked to cancel still counts until it's cancelled.
 */
fun summarize(
    plans: List<Subscription>,
    today: LocalDate,
    expenses: List<Transaction>,
    fx: Fx,
    dismissed: Set<String> = emptySet()
): SubscriptionSummary {
    val live = plans.filter { it.status != SubscriptionStatus.CANCELLED }
    val paying = live.filterNot { it.isOnTrial(today) }
    val trials = live.filter { it.isOnTrial(today) }
    val display = fx.display
    val trialLines = when (trials.size) {
        0 -> emptyList()
        1 -> trials.map { "${it.name} is free until ${dayMonth(it.anchor)}, then ${it.priceText(display)} ${it.cycleWord}" }
        else -> listOf("${trials.size} free trials, then ${approx(display, trials.sumMoney { it.perMonth(fx) })} a month")
    }
    return SubscriptionSummary(
        plans = plans,
        monthly = paying.sumMoney { it.perMonth(fx) },
        activeCount = paying.size,
        abroad = paying.filter { it.currency != display }.groupBy { it.currency }
            .map { (code, list) -> AbroadLine(code, list.sumMoney { it.ownPerMonth() }, list.sumMoney { it.perMonth(fx) }) }
            .sortedByDescending { it.converted },
        trialLines = trialLines,
        rows = live.map { planRow(it, today, expenses, fx) }.sortedWith(compareBy<PlanRow> { it.sortDate }.thenBy { it.plan.name.lowercase() }),
        cancelled = plans.filter { it.status == SubscriptionStatus.CANCELLED }.map { planRow(it, today, expenses, fx) }
            .sortedByDescending { it.sortDate },
        suggestions = suggestSubscriptions(expenses, plans, today, dismissed)
    )
}
