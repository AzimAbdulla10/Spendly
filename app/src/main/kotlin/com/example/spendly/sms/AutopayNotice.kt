package com.example.spendly.sms

import com.example.spendly.data.model.Subscription
import com.example.spendly.data.model.SubscriptionStatus
import com.example.spendly.subscriptions.namesMatch
import java.time.LocalDate

/**
 * A bank's AutoPay pre-debit notice ("Rs 199 will be debited … towards Netflix AutoPay"). It only
 * ever raises an alert for a plan you mean to cancel or have cancelled: it never creates a plan,
 * changes one, or touches an expense, because bank wording varies and a sender can be imitated.
 */
object AutopayNotice {
    /** What a notice says: the amount it names, if any, and its text to match plan names in. */
    data class Notice(val amount: Double?, val currency: String?, val text: String)

    // Money that will go, not money that went
    private val FUTURE = Regex("(?i)\\b(?:upcoming (?:debit|payment)|pre-?debit|will be (?:processed|executed))\\b")

    // It's a standing payment, not a one-off request
    private val MANDATE = Regex("(?i)(?:\\bauto ?pay|\\be-?mandate|\\bmandate\\b|\\bstanding instruction|\\brecurring\\b|\\bsubscription)")

    /** The notice in [body], or null when it isn't an AutoPay pre-debit notice. */
    fun read(body: String): Notice? {
        val text = body.take(2000).trim()
        if (text.isBlank() || SmsParser.OTP_PATTERNS.any { it.matcher(text).find() }) return null
        val future = SmsParser.UPCOMING_DEBIT.containsMatchIn(text) || FUTURE.containsMatchIn(text)
        if (!future || !MANDATE.containsMatchIn(text)) return null
        // The first amount that isn't a balance; a notice may give none
        val matcher = SmsParser.AMOUNT_PATTERN.matcher(text)
        var found = matcher.find()
        while (found && SmsParser.BALANCE_BEFORE.containsMatchIn(text.substring(0, matcher.start()))) found = matcher.find()
        val (raw, code) = when {
            !found -> null to null
            matcher.group(1) != null -> matcher.group(2) to matcher.group(1)
            else -> matcher.group(3) to matcher.group(4)
        }
        val amount = raw?.replace(",", "")?.toDoubleOrNull()?.takeIf { it > 0 }
        return Notice(amount, amount?.let { SmsParser.normalizeCurrency(code) }, text)
    }

    /** Plans the notice names that you mean to cancel, or cancelled in the last 62 days. */
    fun plansNamed(notice: Notice, plans: List<Subscription>, today: LocalDate): List<Subscription> =
        plans.filter { p ->
            val watched = p.status == SubscriptionStatus.TO_CANCEL ||
                (p.status == SubscriptionStatus.CANCELLED && p.cancelledOn != null && !p.cancelledOn.isBefore(today.minusDays(62)))
            watched && namesMatch(p.name, notice.text)
        }
}
