package com.example.spendly.data.db

import androidx.room.*
import com.example.spendly.data.model.Transaction
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface TransactionDao {
    // Lists run newest first: latest day, then latest time, then most recently added
    @Query("SELECT * FROM transactions ORDER BY date DESC, time DESC, id DESC")
    fun getAllTransactions(): Flow<List<Transaction>>

    // An SMS is already recorded when its key is, or (for imports made before keys existed)
    // when an unkeyed SMS expense has the same payee, amount and day
    @Query("SELECT COUNT(*) FROM transactions WHERE smsKey = :smsKey OR (smsKey IS NULL AND source = 'SMS' AND merchant = :merchant AND amount = :amount AND date = :date)")
    suspend fun countSmsAlreadyRecorded(smsKey: String, merchant: String, amount: Double, date: LocalDate): Int

    // SMS expenses whose key has this text, for a scan that had to use the time it arrived
    @Query("SELECT smsKey FROM transactions WHERE smsKey LIKE '%:' || :bodyHash")
    suspend fun smsKeysWithBody(bodyHash: String): List<String>

    @Query("SELECT DISTINCT sender FROM transactions WHERE status = 'NEEDS_REVIEW' AND sender IS NOT NULL")
    suspend fun sendersToReview(): List<String>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): Transaction?

    // Expenses whose rate for [display] is still a guess: saved offline, or in another currency
    // from before rates were kept
    @Query("SELECT * FROM transactions WHERE (rateSource = 'ESTIMATED' AND rateCurrency = :display) OR (rate IS NULL AND currency != :display)")
    suspend fun withUnsettledRate(display: String): List<Transaction>

    // Only while it's still a guess in that currency on that day: a rate typed, or a currency or
    // day changed, after the fetch began is kept
    @Query("UPDATE transactions SET rate = :rate, rateCurrency = :display, rateSource = 'FETCHED' WHERE id = :id AND rateSource IN ('ESTIMATED', 'NONE') AND currency = :currency AND date = :date")
    suspend fun settleRate(id: Long, rate: Double, display: String, currency: String, date: LocalDate)

    @Query("UPDATE transactions SET status = 'CONFIRMED' WHERE id = :id")
    suspend fun confirm(id: Long)

    // The money came back: a split keeps its share, anything else becomes paid back
    @Query("UPDATE transactions SET owed = 0, paidBack = CASE WHEN myShare IS NULL THEN 1 ELSE paidBack END WHERE id = :id")
    suspend fun markPaid(id: Long)

    @Query("UPDATE transactions SET status = 'CONFIRMED' WHERE status = 'NEEDS_REVIEW'")
    suspend fun confirmAll()

    @Query("SELECT * FROM transactions ORDER BY date DESC, time DESC, id DESC")
    suspend fun getAllOnce(): List<Transaction>

    // Stored expenses in a date range, for matching renewals; dates are ISO text, so text order is date order
    @Query("SELECT * FROM transactions WHERE date BETWEEN :from AND :to")
    suspend fun between(from: LocalDate, to: LocalDate): List<Transaction>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: Transaction): Long

    // An SMS already here (same smsKey) is left alone; returns -1 then
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSms(transaction: Transaction): Long

    // Ids are new, so the only conflict is an SMS already here, which is kept as it is
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(transactions: List<Transaction>)

    @Update
    suspend fun updateTransaction(transaction: Transaction)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}
