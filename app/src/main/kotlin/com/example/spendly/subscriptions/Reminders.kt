package com.example.spendly.subscriptions

import com.example.spendly.data.Fx
import com.example.spendly.data.model.PaidBy
import com.example.spendly.data.model.Subscription
import com.example.spendly.data.model.SubscriptionStatus
import com.example.spendly.data.model.Transaction
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

// When each subscription reminder is due, and exactly what it says. Pure, like Renewals.kt

enum class NoticeKind { HEADS_UP, TRIAL_FIRST, TRIAL_LAST, CANCEL_FIRST, CANCEL_LAST, ADD }

/** A reminder due for [charge]. Stage 1 is a first reminder, 2 a last call, 3 an add ask. */
data class Notice(val kind: NoticeKind, val charge: LocalDate, val stage: Int)

private fun Subscription.isAfterMarker(n: Notice): Boolean =
    noticeFor == null || n.charge.isAfter(noticeFor) || (n.charge == noticeFor && n.stage > noticeStage)

/**
 * The one reminder to post for [plan] on [today], or null. D is the next charge (or the trial's
 * end):
 * - a first reminder from D − remindDays to D − 2 for a deciding charge, or D − 1 otherwise
 * - a last call on D − 1 and D, for deciding charges only
 * - an add ask from D to D + 7 (D + 1 for a deciding charge), for Other plans whose renewal isn't
 *   recorded or likely recorded
 * Only a reminder later than the last one posted counts, and of those the earliest charge with
 * its highest stage, so nothing repeats and a phone that was off posts one, not three.
 */
fun dueNotice(plan: Subscription, today: LocalDate, expenses: List<Transaction>): Notice? {
    if (plan.status == SubscriptionStatus.CANCELLED) return null
    val due = mutableListOf<Notice>()

    if (plan.paidBy == PaidBy.OTHER) {
        val charge = plan.lastCharge(today)
        if (charge != null && (plan.lastRecorded == null || plan.lastRecorded.isBefore(charge))) {
            val from = if (plan.isDeciding(charge)) charge.plusDays(1) else charge
            if (!today.isBefore(from) && !today.isAfter(charge.plusDays(7)) && !likelyRecorded(plan, charge, expenses)) {
                due += Notice(NoticeKind.ADD, charge, 3)
            }
        }
    }

    val d = plan.nextCharge(today)
    val deciding = plan.isDeciding(d)
    val trial = plan.freeTrial && d == plan.anchor
    if (plan.remindDays > 0) {
        val from = d.minusDays(plan.remindDays.toLong())
        val to = d.minusDays(if (deciding) 2 else 1)
        if (!today.isBefore(from) && !today.isAfter(to)) {
            val kind = when {
                trial -> NoticeKind.TRIAL_FIRST
                deciding -> NoticeKind.CANCEL_FIRST
                else -> NoticeKind.HEADS_UP
            }
            due += Notice(kind, d, 1)
        }
    }
    if (deciding && !today.isBefore(d.minusDays(1)) && !today.isAfter(d)) {
        due += Notice(if (trial) NoticeKind.TRIAL_LAST else NoticeKind.CANCEL_LAST, d, 2)
    }

    return due.filter { plan.isAfterMarker(it) }
        .minWithOrNull(compareBy<Notice> { it.charge }.thenByDescending { it.stage })
}

/** Nothing posts before 08:00 or from 21:00, local time. */
fun isQuietHour(time: LocalTime): Boolean = time.hour < 8 || time.hour >= 21

/** "Keep it" on a trial: its last call doesn't come. */
fun Subscription.keptTrialMarker(today: LocalDate): Pair<LocalDate, Int> = nextCharge(today) to 2

// ---- Home's chips

/** A chip at the foot of Home's total tile; [planId] null opens the Subscriptions screen. */
data class HomeChip(val text: String, val planId: Long?)

/**
 * A cancel chip from a deciding charge's first reminder day through its charge day ("Cancel
 * Spotify by 27 Dec", "SonyLIV trial ends 28 Dec", or "2 to cancel soon"), and for 3 days after
 * a bank AutoPay notice for a cancelled plan, "Zee5 AutoPay is still on".
 */
fun homeChips(plans: List<Subscription>, today: LocalDate): List<HomeChip> {
    val cancelling = plans.filter { it.status != SubscriptionStatus.CANCELLED }.mapNotNull { p ->
        val d = p.nextCharge(today)
        if (p.isDeciding(d) && !today.isBefore(p.cancelWindowStart(d))) p to d else null
    }
    val chips = mutableListOf<HomeChip>()
    when (cancelling.size) {
        0 -> Unit
        1 -> {
            val (p, d) = cancelling.single()
            val text = when {
                p.freeTrial && d == p.anchor -> if (d == today) "${p.name} trial ends today" else "${p.name} trial ends ${dayMonth(d)}"
                d == today -> "${p.name} renews today"
                else -> "Cancel ${p.name} by ${dayMonth(cancelBy(d))}"
            }
            chips += HomeChip(text, p.id)
        }
        else -> chips += HomeChip("${cancelling.size} to cancel soon", null)
    }
    plans.filter { it.status == SubscriptionStatus.CANCELLED && it.recentBankNotice(today) }
        .forEach { chips += HomeChip("${it.name} AutoPay is still on", it.id) }
    return chips
}

// ---- What each notification says

data class NoticeText(val title: String, val text: String)

private val WeekdayDay = DateTimeFormatter.ofPattern("EEE, d MMM")

fun weekdayDay(date: LocalDate): String = date.format(WeekdayDay)

/** The title and text of [notice] for [plan] on [today]. */
fun noticeText(notice: Notice, plan: Subscription, today: LocalDate, fx: Fx): NoticeText {
    val name = plan.name
    val price = plan.priceText(fx.display)
    val d = notice.charge
    val days = ChronoUnit.DAYS.between(today, d)
    return when (notice.kind) {
        NoticeKind.HEADS_UP -> NoticeText(
            if (days == 1L) "$name renews tomorrow" else "$name renews in $days days",
            "$price on ${weekdayDay(d)}"
        )
        NoticeKind.TRIAL_FIRST -> NoticeText(
            "$name trial ends in $days days",
            "Cancel by ${weekdayDay(cancelBy(d))}, or it's $price ${plan.cycleWord} from ${dayMonth(d)}"
        )
        NoticeKind.TRIAL_LAST ->
            if (d == today) NoticeText("$name trial ends today", "Cancel now if you don't want to pay $price ${plan.cycleWord}")
            else NoticeText("Last day to cancel $name", "The free trial ends tomorrow, then it's $price ${plan.cycleWord}")
        NoticeKind.CANCEL_FIRST -> NoticeText(
            "Cancel $name by ${weekdayDay(cancelBy(d))}",
            "It renews on ${weekdayDay(d)} for $price"
        )
        NoticeKind.CANCEL_LAST ->
            if (d == today) NoticeText("$name renews today", "Cancel now if you still mean to. It's $price")
            else NoticeText("Last day to cancel $name", "It renews tomorrow for $price")
        NoticeKind.ADD -> {
            val rate = fx.rate(plan.currency)
            val amount = if (plan.currency != fx.display && rate != null) "$price, about ${approx(fx.display, plan.amount * rate)}" else price
            NoticeText(
                if (d == today) "$name renews today" else "$name renewed on ${dayMonth(d)}",
                "$amount. Add it to your expenses?"
            )
        }
    }
}

/** The buttons a reminder carries. */
enum class NoticeAction { CANCELLED, KEEP, REMIND_TO_CANCEL, ADD, SKIP }

fun noticeActions(kind: NoticeKind): List<NoticeAction> = when (kind) {
    NoticeKind.HEADS_UP -> listOf(NoticeAction.REMIND_TO_CANCEL)
    NoticeKind.ADD -> listOf(NoticeAction.ADD, NoticeAction.SKIP)
    else -> listOf(NoticeAction.CANCELLED, NoticeAction.KEEP)
}

fun actionLabel(action: NoticeAction): String = when (action) {
    NoticeAction.CANCELLED -> "I've cancelled"
    NoticeAction.KEEP -> "Keep it"
    NoticeAction.REMIND_TO_CANCEL -> "Remind me to cancel"
    NoticeAction.ADD -> "Add expense"
    NoticeAction.SKIP -> "Skip"
}

/**
 * The alert when a bank's AutoPay notice names a plan you're cancelling or have cancelled.
 * [amount] is the notice's own, or the plan's when the notice gave none.
 */
fun bankAlertText(plan: Subscription, amount: Double?, currency: String?, fx: Fx): NoticeText {
    val money = if (amount != null && currency != null)
        com.example.spendly.data.formatMoney(symbolFor(currency, fx.display), amount, 2) else plan.priceText(fx.display)
    return if (plan.status == SubscriptionStatus.CANCELLED)
        NoticeText("${plan.name}'s AutoPay is still on", "Your bank says it will take $money, though you cancelled. Stop the AutoPay in your UPI app")
    else NoticeText("Your bank is about to take $money for ${plan.name}", "Its AutoPay notice came today. Cancel now if you still mean to")
}

// ---- The short confirmations a button leaves behind

fun addedText(plan: Subscription, charge: LocalDate, fx: Fx) =
    NoticeText("Added ${plan.priceText(fx.display)} for ${plan.name}", "Dated ${dayMonth(charge)}, under ${plan.category.displayName}")

fun alreadyText(plan: Subscription, charge: LocalDate, fx: Fx) =
    NoticeText("${plan.name} is already in your expenses", "${plan.priceText(fx.display)} on ${dayMonth(charge)}")

fun cancelledText(plan: Subscription) = NoticeText("${plan.name} marked cancelled", "No more reminders for it")

fun willRemindText(plan: Subscription, charge: LocalDate) =
    NoticeText("Spendly will remind you to cancel ${plan.name}", "On ${weekdayDay(cancelBy(charge))}, the last day")
