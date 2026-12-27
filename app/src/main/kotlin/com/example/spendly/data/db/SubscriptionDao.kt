package com.example.spendly.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.spendly.data.model.Subscription
import com.example.spendly.data.model.SubscriptionStatus
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY name COLLATE NOCASE, id")
    fun all(): Flow<List<Subscription>>

    @Query("SELECT * FROM subscriptions ORDER BY id")
    suspend fun allOnce(): List<Subscription>

    @Query("SELECT * FROM subscriptions WHERE status != 'CANCELLED'")
    suspend fun notCancelled(): List<Subscription>

    @Query("SELECT * FROM subscriptions WHERE status != 'ACTIVE'")
    suspend fun cancellingOrCancelled(): List<Subscription>

    @Query("SELECT * FROM subscriptions WHERE id = :id LIMIT 1")
    suspend fun byId(id: Long): Subscription?

    // Saving, and Undo with the old id
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(s: Subscription): Long

    // Import: a uid already here is left alone (-1)
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNew(list: List<Subscription>): List<Long>

    // Only ever moves forward, so a charge can be recorded once: this is the exactly-once guard
    @Query("UPDATE subscriptions SET lastRecorded = :charge WHERE id = :id AND (lastRecorded IS NULL OR lastRecorded < :charge)")
    suspend fun markRecorded(id: Long, charge: LocalDate): Int

    @Query("UPDATE subscriptions SET noticeFor = :charge, noticeStage = :stage WHERE id = :id")
    suspend fun markNoticed(id: Long, charge: LocalDate, stage: Int)

    @Query("UPDATE subscriptions SET status = :status, cancelledOn = :cancelledOn WHERE id = :id")
    suspend fun setStatus(id: Long, status: SubscriptionStatus, cancelledOn: LocalDate?)

    @Query("UPDATE subscriptions SET bankNoticeOn = :day WHERE id = :id")
    suspend fun setBankNotice(id: Long, day: LocalDate?)

    @Query("DELETE FROM subscriptions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM subscriptions")
    suspend fun deleteAll()
}
