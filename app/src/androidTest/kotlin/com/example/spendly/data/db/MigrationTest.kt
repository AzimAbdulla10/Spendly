package com.example.spendly.data.db

import android.database.sqlite.SQLiteConstraintException
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val name = "migration-test"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), SpendlyDatabase::class.java)

    private fun insert(db: SupportSQLiteDatabase, amount: Double, smsKey: String?) {
        db.execSQL(
            "INSERT INTO transactions (amount, currency, merchant, category, date, notes, source, status, smsKey) VALUES (?, 'INR', 'Tea Stall', 'FOOD', '2026-11-04', '', ?, 'CONFIRMED', ?)",
            arrayOf<Any?>(amount, if (smsKey == null) "MANUAL" else "SMS", smsKey)
        )
    }

    @Test
    fun migrate7To8_keepsEveryExpenseButOneCopyOfEachSms() {
        helper.createDatabase(name, 7).apply {
            insert(this, 20.0, "1000:42")
            insert(this, 20.0, "1000:42") // the same SMS saved twice
            insert(this, 30.0, "2000:43")
            insert(this, 50.0, null)
            insert(this, 50.0, null) // two identical manual expenses are both real
            close()
        }

        val db = helper.runMigrationsAndValidate(name, 8, true, SpendlyDatabase.MIGRATION_7_8)

        db.query("SELECT id, smsKey FROM transactions ORDER BY id").use { c ->
            val rows = generateSequence { if (c.moveToNext()) c.getLong(0) to c.getString(1) else null }.toList()
            assertEquals(listOf(1L to "1000:42", 3L to "2000:43", 4L to null, 5L to null), rows)
        }
        // The same SMS can't be saved again
        assertThrows(SQLiteConstraintException::class.java) { insert(db, 20.0, "1000:42") }
    }

    @Test
    fun migrate8To9_keepsEveryExpenseAndAddsAnEmptySubscriptionsTable() {
        val columns = "amount, currency, merchant, category, date, time, notes, item, source, status, smsKey, paidBack, owed, myShare, rate, rateCurrency, rateSource, sender"
        helper.createDatabase(name, 8).apply {
            execSQL("INSERT INTO transactions ($columns) VALUES (119.0, 'INR', 'Spotify', 'SUBSCRIPTIONS', '2026-12-20', '09:15', 'From SMS: debited', '', 'SMS', 'CONFIRMED', '1000:42', 0, 0, NULL, NULL, NULL, 'NONE', 'FEDBNK')")
            execSQL("INSERT INTO transactions ($columns) VALUES (20.0, 'USD', '', 'SUBSCRIPTIONS', '2026-12-18', NULL, '', 'ChatGPT Plus', 'MANUAL', 'CONFIRMED', NULL, 0, 0, NULL, 94.11, 'INR', 'FETCHED', NULL)")
            close()
        }
        val before = listOf(
            listOf("1", "119", "INR", "Spotify", "SUBSCRIPTIONS", "2026-12-20", "09:15", "From SMS: debited", "", "SMS", "CONFIRMED", "1000:42", "0", "0", null, null, null, "NONE", "FEDBNK"),
            listOf("2", "20", "USD", "", "SUBSCRIPTIONS", "2026-12-18", null, "", "ChatGPT Plus", "MANUAL", "CONFIRMED", null, "0", "0", null, "94.11", "INR", "FETCHED", null)
        )

        val db = helper.runMigrationsAndValidate(name, 9, true, SpendlyDatabase.MIGRATION_8_9)

        db.query("SELECT id, $columns FROM transactions ORDER BY id").use { c ->
            val rows = generateSequence {
                if (c.moveToNext()) (0 until c.columnCount).map { i -> if (c.isNull(i)) null else c.getString(i) } else null
            }.toList()
            assertEquals(before, rows)
        }
        db.query("SELECT COUNT(*) FROM subscriptions").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        val plan = "INSERT INTO subscriptions (uid, name, amount, currency, category, cycle, cycleDays, anchor, freeTrial, paidBy, remindDays, status, noticeStage) VALUES ('u-1', 'Netflix', 649.0, 'INR', 'SUBSCRIPTIONS', 'MONTHLY', 0, '2026-12-20', 0, 'OTHER', 0, 'ACTIVE', 0)"
        db.execSQL(plan)
        assertThrows(SQLiteConstraintException::class.java) { db.execSQL(plan) }
        // The v8 index survived
        assertThrows(SQLiteConstraintException::class.java) { insert(db, 20.0, "1000:42") }
    }

    @Test
    fun migrate7To9_runsBothSteps() {
        helper.createDatabase(name, 7).apply {
            insert(this, 20.0, "1000:42")
            insert(this, 20.0, "1000:42")
            insert(this, 30.0, "2000:43")
            insert(this, 50.0, null)
            insert(this, 50.0, null)
            close()
        }

        val db = helper.runMigrationsAndValidate(name, 9, true, SpendlyDatabase.MIGRATION_7_8, SpendlyDatabase.MIGRATION_8_9)

        db.query("SELECT id FROM transactions ORDER BY id").use { c ->
            assertEquals(listOf(1L, 3L, 4L, 5L), generateSequence { if (c.moveToNext()) c.getLong(0) else null }.toList())
        }
        db.query("SELECT COUNT(*) FROM subscriptions").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
    }
}
