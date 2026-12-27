package com.example.spendly.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.util.UUID

/**
 * One plan paid again and again. It describes the plan and is never spending: a renewal counts
 * only once it's an expense (see [PaidBy]).
 */
@Entity(tableName = "subscriptions", indices = [Index(value = ["uid"], unique = true)])
data class Subscription(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    // The same across CSV export and import; an import skips a uid already here
    val uid: String = UUID.randomUUID().toString(),
    val name: String,
    // One charge, as billed: 649.0, or 20.0 for a USD plan
    val amount: Double,
    val currency: String,
    // The renewal expense's category (a gym: Health)
    val category: Category = Category.SUBSCRIPTIONS,
    val cycle: Cycle = Cycle.MONTHLY,
    // Cycle.DAYS only, 7 to 365; otherwise 0
    val cycleDays: Int = 0,
    // One real charge date; every charge is counted from it, never stepped on from the last
    val anchor: LocalDate,
    // The charge on the anchor is the first paid one
    val freeTrial: Boolean = false,
    val paidBy: PaidBy,
    // 0 is off; otherwise 1, 3 or 7 days before a charge
    val remindDays: Int = 0,
    val status: SubscriptionStatus = SubscriptionStatus.ACTIVE,
    val cancelledOn: LocalDate? = null,
    // Latest charge that's in the expenses, or was skipped
    val lastRecorded: LocalDate? = null,
    // Charge date and stage of the last reminder posted (0 none, 1 first reminder, 2 last call, 3 add ask)
    val noticeFor: LocalDate? = null,
    val noticeStage: Int = 0,
    // Day a bank AutoPay notice named it while marked to cancel or cancelled
    val bankNoticeOn: LocalDate? = null
)

// Stored by name: rename or remove an entry only with a migration that rewrites old rows
enum class Cycle { WEEKLY, MONTHLY, QUARTERLY, YEARLY, DAYS }

/** Who records each renewal: the bank's SMS, the card bill paid from the bank, or the user when asked. */
enum class PaidBy { BANK, CREDIT_CARD, OTHER }

/** TO_CANCEL is "Remind me to cancel". */
enum class SubscriptionStatus { ACTIVE, TO_CANCEL, CANCELLED }
