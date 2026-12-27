package com.example.spendly.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.spendly.data.model.Subscription
import com.example.spendly.data.model.Transaction

@Database(entities = [Transaction::class, Subscription::class], version = 9, exportSchema = true)
@TypeConverters(Converters::class)
abstract class SpendlyDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun subscriptionDao(): SubscriptionDao

    companion object {
        // v2 adds the "item" column; existing rows keep all their data and get a blank item
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN item TEXT NOT NULL DEFAULT ''")
            }
        }

        // v3 adds the "time" column; existing rows keep all their data and have no time (null)
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN time TEXT")
            }
        }

        // v4 adds the "smsKey" column; earlier SMS imports have none (null)
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN smsKey TEXT")
            }
        }

        // v5 adds the "paidBack" column; existing expenses aren't paid back (0)
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN paidBack INTEGER NOT NULL DEFAULT 0")
            }
        }

        // v6 adds "owed" and "myShare"; existing expenses are owed nothing and not split
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN owed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE transactions ADD COLUMN myShare REAL")
            }
        }

        // v7 adds the exchange rate an expense was saved with; existing expenses have none
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN rate REAL")
                db.execSQL("ALTER TABLE transactions ADD COLUMN rateCurrency TEXT")
                db.execSQL("ALTER TABLE transactions ADD COLUMN rateSource TEXT NOT NULL DEFAULT 'NONE'")
            }
        }

        // v8 keeps the bank's sender ID and makes smsKey unique, so one SMS can't be saved twice.
        // Copies already saved twice are removed first, keeping the earliest
        internal val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN sender TEXT")
                db.execSQL("DELETE FROM transactions WHERE smsKey IS NOT NULL AND id NOT IN (SELECT MIN(id) FROM transactions WHERE smsKey IS NOT NULL GROUP BY smsKey)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_transactions_smsKey` ON `transactions` (`smsKey`)")
            }
        }

        // v9 keeps subscriptions in a table of their own; expenses are left exactly as they are
        internal val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `subscriptions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uid` TEXT NOT NULL, `name` TEXT NOT NULL, `amount` REAL NOT NULL, `currency` TEXT NOT NULL, `category` TEXT NOT NULL, `cycle` TEXT NOT NULL, `cycleDays` INTEGER NOT NULL, `anchor` TEXT NOT NULL, `freeTrial` INTEGER NOT NULL, `paidBy` TEXT NOT NULL, `remindDays` INTEGER NOT NULL, `status` TEXT NOT NULL, `cancelledOn` TEXT, `lastRecorded` TEXT, `noticeFor` TEXT, `noticeStage` INTEGER NOT NULL, `bankNoticeOn` TEXT)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_subscriptions_uid` ON `subscriptions` (`uid`)")
            }
        }

        @Volatile private var INSTANCE: SpendlyDatabase? = null

        fun getDatabase(context: Context): SpendlyDatabase {
            // Checked again inside the lock: two first callers would otherwise open two databases
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(context, SpendlyDatabase::class.java, "spendly_database")
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
