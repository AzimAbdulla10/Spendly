package com.example.spendly.data

import com.example.spendly.data.db.TransactionDao
import com.example.spendly.data.model.Transaction
import com.example.spendly.sms.SmsParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.time.LocalDate

class TransactionRepository(private val dao: TransactionDao, private val rates: Rates) {
    /** Every expense, newest first, with its rate turned to the display currency (see Fx.inDisplay). */
    fun getAllTransactions(): Flow<List<Transaction>> =
        combine(dao.getAllTransactions(), rates.fx) { list, fx -> list.map(fx::inDisplay) }

    /** The rows exactly as stored, for export and for comparing against an import. */
    suspend fun getAllStored(): List<Transaction> = dao.getAllOnce()
    suspend fun getStored(id: Long): Transaction? = dao.getById(id)
    suspend fun storedBetween(from: LocalDate, to: LocalDate): List<Transaction> = dao.between(from, to)

    /** [sentTimeKnown] false: [smsKey] uses the time it arrived, so a key a little off still matches. */
    suspend fun isSmsRecorded(smsKey: String, merchant: String, amount: Double, date: LocalDate, sentTimeKnown: Boolean = true): Boolean =
        dao.countSmsAlreadyRecorded(smsKey, merchant, amount, date) > 0 ||
            (!sentTimeKnown && dao.smsKeysWithBody(smsKey.substringAfter(':')).any { SmsParser.isSameMessage(smsKey, it) })

    /** Saves an SMS expense; null when that SMS is already here. */
    suspend fun addSms(transaction: Transaction): Long? = dao.insertSms(transaction).takeIf { it != -1L }
    suspend fun sendersToReview(): List<String> = dao.sendersToReview()
    suspend fun confirm(id: Long) = dao.confirm(id)
    suspend fun confirmAll() = dao.confirmAll()
    suspend fun markPaid(id: Long) = dao.markPaid(id)
    suspend fun addTransaction(transaction: Transaction) = dao.insertTransaction(transaction)
    suspend fun insertAll(transactions: List<Transaction>) = dao.insertAll(transactions)
    suspend fun updateTransaction(transaction: Transaction) = dao.updateTransaction(transaction)
    suspend fun deleteById(id: Long) = dao.deleteById(id)
    suspend fun clearAll() = dao.deleteAll()

    /**
     * Replaces guessed rates with the rate of each expense's own day, when there's a connection.
     * A few days at a time; whatever can't be fetched now stays as it is for the next run.
     */
    suspend fun settleRates() {
        val display = rates.fx.first().display
        dao.withUnsettledRate(display)
            .filter { it.rateSource != RateSource.MANUAL }
            .groupBy { it.currency to it.date }
            .entries.filterNot { (day, _) -> rates.isMissing(day.first, display, day.second) }
            .take(15)
            .forEach { (day, rows) ->
                val rate = rates.onDate(day.first, display, day.second) ?: return@forEach
                // The fetch takes a while, so an expense edited meanwhile is left as the edit made it
                rows.forEach { dao.settleRate(it.id, rate, display, day.first, day.second) }
            }
    }
}
