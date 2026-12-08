package com.example.spendly.data

import com.example.spendly.data.model.Category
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

/** How an import went: what was added, and what wasn't and why. */
data class ImportResult(
    val added: Int = 0,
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
                if (added == 0) "Nothing new in that file" else "Imported $added ${if (added == 1) "expense" else "expenses"}",
                if (toReview > 0) "$toReview to check" else null,
                if (skipped > 0) "skipped $skipped ${if (skipped == 1) "row" else "rows"} it couldn't read" else null
            ).joinToString(" \u00B7 ")
        }
}

/**
 * Expenses as a CSV file, one per row: the export in Settings, and the import that reads it back.
 * Any spreadsheet opens it. Ids aren't written, so importing never overwrites an expense.
 */
object CsvBackup {
    private val header = listOf("date", "time", "amount", "currency", "category", "item", "merchant", "notes", "source", "status", "paid_back", "owed", "my_share", "rate", "rate_currency", "rate_source", "sms_key")

    fun write(transactions: List<Transaction>): String = buildString {
        // A byte order mark, so Excel reads the file as UTF-8 (₹ and payee names)
        append('\uFEFF')
        appendLine(header.joinToString(","))
        for (t in transactions) {
            appendLine(
                listOf(
                    t.date.toString(), t.time?.toString().orEmpty(), t.amount.toString(), t.currency,
                    t.category.name, guard(t.item), guard(t.merchant), guard(t.notes), t.source.name, t.status.name, t.paidBack.toString(), t.owed.toString(), t.myShare?.toString().orEmpty(),
                    t.rate?.toString().orEmpty(), t.rateCurrency.orEmpty(), t.rateSource, t.smsKey.orEmpty()
                ).joinToString(",") { quote(it) }
            )
        }
    }

    /**
     * Rows that can't be read (no date, no amount) are skipped; null means it isn't a Spendly file.
     * A currency the app doesn't know becomes [displayCurrency] and the row is left to review.
     */
    fun read(text: String, displayCurrency: String = "INR"): List<Transaction>? = readFile(text, displayCurrency)?.expenses

    /** A file's expenses, with how many rows couldn't be read. */
    data class File(val expenses: List<Transaction>, val skipped: Int)

    fun readFile(text: String, displayCurrency: String = "INR"): File? {
        val rows = parseRows(text.removePrefix("\uFEFF"))
        val columns = rows.firstOrNull()?.map { it.trim().lowercase() } ?: return null
        if ("date" !in columns || "amount" !in columns) return null
        var skipped = 0
        val expenses = rows.drop(1).filter { row -> row.any { it.isNotBlank() } }.mapNotNull { row ->
            fun cell(name: String) = row.getOrNull(columns.indexOf(name))?.trim().orEmpty()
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
        return File(expenses, skipped)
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
    private val rateSources = setOf(RateSource.NONE, RateSource.ESTIMATED, RateSource.FETCHED, RateSource.MANUAL)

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
