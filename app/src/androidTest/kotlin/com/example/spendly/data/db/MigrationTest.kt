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
}
