package com.example.spendly.data

import com.example.spendly.data.model.Category
import com.example.spendly.data.model.Cycle
import com.example.spendly.data.model.PaidBy
import com.example.spendly.data.model.Subscription
import com.example.spendly.data.model.SubscriptionStatus
import com.example.spendly.data.model.Transaction
import com.example.spendly.data.model.TransactionSource
import com.example.spendly.data.model.TransactionStatus
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.LocalDate
import java.time.LocalTime

/** The whole stream, or null when it's longer than [limit] bytes, so a huge file can't run the phone out of memory. */
fun InputStream.readAtMost(limit: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = read(buffer)
        if (n < 0) return out.toByteArray()
        if (out.size() + n > limit) return null
        out.write(buffer, 0, n)
    }
}

private fun count(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"

/** How an export went: how many expenses and subscriptions the file holds. */
data class ExportResult(val expenses: Int, val subscriptions: Int) {
    val message: String
        get() = "Exported " + count(expenses, "expense", "expenses") +
            if (subscriptions > 0) " and " + count(subscriptions, "subscription", "subscriptions") else ""
}

/** How an import went: what was added, and what wasn't and why. */
data class ImportResult(
    val added: Int = 0,
    val subscriptions: Int = 0,
    // Rows in the file that couldn't be read (no date, no amount)
    val skipped: Int = 0,
    // Added rows left to review: SMS expenses not yet checked, and rows in a currency the app doesn't know
    val toReview: Int = 0,
    val failure: Failure? = null
) {
    enum class Failure { TooBig, CouldNotOpen, NotSpendly, CouldNotSave }

    val message: String
        get() = when (failure) {
            Failure.TooBig -> "That file is too big to import"
            Failure.CouldNotOpen -> "Couldn't open that file"
            Failure.NotSpendly -> "That isn't a Spendly CSV file"
            Failure.CouldNotSave -> "Couldn't save the expenses. Nothing was imported"
            null -> listOfNotNull(
                when {
                    added == 0 && subscriptions == 0 -> "Nothing new in that file"
                    added == 0 -> "Imported " + count(subscriptions, "subscription", "subscriptions")
                    else -> "Imported " + count(added, "expense", "expenses")
                },
                if (added > 0 && subscriptions > 0) count(subscriptions, "subscription", "subscriptions") else null,
                if (toReview > 0) "$toReview to check" else null,
                if (skipped > 0) "skipped $skipped ${if (skipped == 1) "row" else "rows"} it couldn't read" else null
            ).joinToString(" \u00B7 ")
        }
}

/**
 * Expenses as a CSV file, one per row: the export in Settings, and the import that reads it back.
 * Any spreadsheet opens it. Ids aren't written, so importing never overwrites an expense.
 * Subscriptions follow as rows of kind "subscription" with no date, which Spendly 1.3 and older
 * skip as rows they can't read.
 */
object CsvBackup {
    private val header = listOf(
        "date", "time", "amount", "currency", "category", "item", "merchant", "notes", "source", "status", "paid_back", "owed", "my_share", "rate", "rate_currency", "rate_source", "sms_key",
        "kind", "cycle", "cycle_days", "anchor", "free_trial", "paid_by", "remind_days", "sub_status", "cancelled_on", "last_recorded", "uid"
    )
    private const val KindSubscription = "subscription"

    fun write(transactions: List<Transaction>, subscriptions: List<Subscription> = emptyList()): String = buildString {
        // A byte order mark, so Excel reads the file as UTF-8 (₹ and payee names)
        append('\uFEFF')
        appendLine(header.joinToString(","))
        for (t in transactions) {
            appendLine(
                listOf(
                    t.date.toString(), t.time?.toString().orEmpty(), t.amount.toString(), t.currency,
                    t.category.name, guard(t.item), guard(t.merchant), guard(t.notes), t.source.name, t.status.name, t.paidBack.toString(), t.owed.toString(), t.myShare?.toString().orEmpty(),
                    t.rate?.toString().orEmpty(), t.rateCurrency.orEmpty(), t.rateSource, t.smsKey.orEmpty()
                ).plus(List(11) { "" }).joinToString(",") { quote(it) }
            )
        }
        for (p in subscriptions) {
            val row = mapOf(
                "amount" to p.amount.toString(), "currency" to p.currency, "category" to p.category.name, "item" to guard(p.name),
                "kind" to KindSubscription, "cycle" to p.cycle.name, "cycle_days" to p.cycleDays.toString(), "anchor" to p.anchor.toString(),
                "free_trial" to p.freeTrial.toString(), "paid_by" to p.paidBy.name, "remind_days" to p.remindDays.toString(),
                "sub_status" to p.status.name, "cancelled_on" to p.cancelledOn?.toString().orEmpty(),
                "last_recorded" to p.lastRecorded?.toString().orEmpty(), "uid" to p.uid
            )
            appendLine(header.joinToString(",") { quote(row[it].orEmpty()) })
        }
    }

    /**
     * Rows that can't be read (no date, no amount) are skipped; null means it isn't a Spendly file.
     * A currency the app doesn't know becomes [displayCurrency] and the row is left to review.
     */
    fun read(text: String, displayCurrency: String = "INR"): List<Transaction>? = readFile(text, displayCurrency)?.expenses

    /** A file's expenses and subscriptions, with how many rows couldn't be read. */
    data class File(val expenses: List<Transaction>, val skipped: Int, val subscriptions: List<Subscription> = emptyList())

    fun readFile(text: String, displayCurrency: String = "INR"): File? {
        val rows = parseRows(text.removePrefix("\uFEFF"))
        val columns = rows.firstOrNull()?.map { it.trim().lowercase() } ?: return null
        if ("date" !in columns || "amount" !in columns) return null
        var skipped = 0
        val subscriptions = mutableListOf<Subscription>()
        val expenses = rows.drop(1).filter { row -> row.any { it.isNotBlank() } }.mapNotNull { row ->
            fun cell(name: String) = row.getOrNull(columns.indexOf(name))?.trim().orEmpty()
            if (cell("kind") == KindSubscription) {
                plan(::cell)?.let { subscriptions += it } ?: skipped++
                return@mapNotNull null
            }
            val date = runCatching { LocalDate.parse(cell("date")) }.getOrNull()
            val amount = number(cell("amount"))?.takeIf { it < MaxAmount }
            if (date == null || amount == null) {
                skipped++
                return@mapNotNull null
            }
            // Files from before currencies were kept are in rupees
            val code = cell("currency").uppercase().ifEmpty { "INR" }
            val known = code in supportedCurrencies
            val rateCurrency = cell("rate_currency").uppercase().takeIf { it in supportedCurrencies }
            val rate = number(cell("rate"))?.takeIf { rateCurrency != null }
            Transaction(
                amount = amount,
                currency = if (known) code else displayCurrency,
                merchant = unguard(cell("merchant")),
                category = Category.entries.firstOrNull { it.name == cell("category") } ?: Category.OTHER,
                date = date,
                time = runCatching { LocalTime.parse(cell("time")) }.getOrNull(),
                notes = unguard(cell("notes")),
                item = unguard(cell("item")),
                source = TransactionSource.entries.firstOrNull { it.name == cell("source") } ?: TransactionSource.MANUAL,
                status = if (!known) TransactionStatus.NEEDS_REVIEW
                    else TransactionStatus.entries.firstOrNull { it.name == cell("status") } ?: TransactionStatus.CONFIRMED,
                paidBack = cell("paid_back") == "true",
                owed = cell("owed") == "true",
                myShare = cell("my_share").toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..amount },
                rate = rate,
                rateCurrency = rate?.let { rateCurrency },
                rateSource = cell("rate_source").takeIf { rate != null && it in rateSources } ?: RateSource.NONE,
                smsKey = cell("sms_key").ifEmpty { null }
            )
        }
        return File(expenses, skipped, subscriptions)
    }

    // A plan row needs a name, a real amount, a known currency and a valid anchor (and 7 to 365
    // days for a custom cycle); names this version doesn't know fall back as the database's do
    private fun plan(cell: (String) -> String): Subscription? {
        val name = unguard(cell("item")).takeIf { it.isNotBlank() } ?: return null
        val amount = number(cell("amount"))?.takeIf { it < MaxAmount } ?: return null
        val currency = cell("currency").uppercase().takeIf { it in supportedCurrencies } ?: return null
        val anchor = runCatching { LocalDate.parse(cell("anchor")) }.getOrNull() ?: return null
        val cycle = Cycle.entries.firstOrNull { it.name == cell("cycle") } ?: Cycle.MONTHLY
        val days = cell("cycle_days").toIntOrNull() ?: 0
        if (cycle == Cycle.DAYS && days !in 7..365) return null
        fun date(name: String) = runCatching { LocalDate.parse(cell(name)) }.getOrNull()
        return Subscription(
            uid = cell("uid").ifEmpty { java.util.UUID.randomUUID().toString() },
            name = name,
            amount = amount,
            currency = currency,
            category = Category.entries.firstOrNull { it.name == cell("category") } ?: Category.SUBSCRIPTIONS,
            cycle = cycle,
            cycleDays = if (cycle == Cycle.DAYS) days else 0,
            anchor = anchor,
            freeTrial = cell("free_trial") == "true",
            paidBy = PaidBy.entries.firstOrNull { it.name == cell("paid_by") } ?: PaidBy.OTHER,
            remindDays = cell("remind_days").toIntOrNull()?.takeIf { it in listOf(0, 1, 3, 7) } ?: 0,
            status = SubscriptionStatus.entries.firstOrNull { it.name == cell("sub_status") } ?: SubscriptionStatus.ACTIVE,
            cancelledOn = date("cancelled_on"),
            lastRecorded = date("last_recorded")
        )
    }

    /**
     * The expenses in [read] that aren't in [stored] yet, so importing a file twice adds nothing.
     * Identical expenses are counted, not merged: a file with two of them adds two to a phone
     * with none, and one to a phone with one. An SMS whose key is already here is skipped.
     */
    fun newOnes(read: List<Transaction>, stored: List<Transaction>): List<Transaction> {
        val left = stored.groupingBy(::sameExpenseKey).eachCount().toMutableMap()
        val smsKeys = stored.mapNotNullTo(HashSet()) { it.smsKey }
        return read.filter { t ->
            if (t.smsKey != null && !smsKeys.add(t.smsKey)) return@filter false
            val key = sameExpenseKey(t)
            val here = left[key] ?: 0
            if (here > 0) left[key] = here - 1
            here == 0
        }
    }

    /** What makes two expenses the same one. */
    fun sameExpenseKey(t: Transaction): String =
        listOf(t.date, t.time, t.amount, t.currency, t.category, t.item, t.merchant).joinToString("|")

    // Larger than any real expense; also keeps "1e15" style typos out of the totals
    private const val MaxAmount = 1e12
    private val rateSources = setOf(RateSource.NONE, RateSource.ESTIMATED, RateSource.FETCHED, RateSource.MANUAL, RateSource.LATEST)

    /** A real, positive number, or null ("Infinity", "NaN" and "1e999" all parse as doubles). */
    private fun number(cell: String): Double? = cell.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }

    // A spreadsheet runs a cell that starts with one of these as a formula, so text that does
    // gets a leading apostrophe, which spreadsheets hide and the import takes off again
    private const val FormulaStarts = "=+-@\t\r"
    private fun guard(text: String) = if (text.firstOrNull()?.let { it in FormulaStarts } == true) "'$text" else text
    private fun unguard(text: String) = if (text.length > 1 && text[0] == '\'' && text[1] in FormulaStarts) text.drop(1) else text

    private fun quote(field: String): String =
        if (field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + field.replace("\"", "\"\"") + "\"" else field

    private fun parseRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { field.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == ',' -> { row.add(field.toString()); field.clear() }
                !quoted && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && text.getOrNull(i + 1) == '\n') i++
                    row.add(field.toString()); field.clear()
                    if (row.any { it.isNotEmpty() }) rows.add(row)
                    row = mutableListOf()
                }
                else -> field.append(c)
            }
            i++
        }
        row.add(field.toString())
        if (row.any { it.isNotEmpty() }) rows.add(row)
        return rows
    }
}
