# Subscriptions and reminders to cancel: design

Drafted on 25 Dec 2026 and built in 1.4.0 on 27 Dec 2026. One thing was added on request while building: a dismissible "Looks like a subscription" suggestion for a payee with three steady charges at about the same amount (`subscriptions/Suggestions.kt`), which this design had left out as guessing. It only suggests; nothing is tracked until you tap Track. Two independent designs were checked against the code and merged; this is the result. Mock-ups: [screens](mockups/subscriptions-screens.png) and [adding one, and the reminders](mockups/subscriptions-adding-and-reminders.png).

One change from the merged design, made while drawing: for a plan marked "Remind me to cancel", its sheet opens with the deadline, "I've cancelled it" and "Keep it" at the top, above the fields, because that is the decision the sheet is opened for.

## Summary

Subscriptions get a table of their own. It only describes each plan:
- its name, and its price as billed
- how often it renews, and one real charge date that every later date is counted from
- whether it starts with a free trial
- how it's paid
- whether you mean to cancel it

A plan never adds to Spent, the budget bar, the charts, Calendar, Insights or the widgets. The Subscriptions screen shows its own estimate, ₹4,654 a month and ₹55,846 a year, marked as not added to Spent.

A renewal becomes money only as an expense, and only once. How depends on Paid by:
- UPI or bank: the bank's debit SMS records it, exactly as today. SmsParser.parse and its 36 tests don't change.
- Credit card: the card bill you pay from your bank already records it, so Spendly adds nothing.
- Other (debit card, cash, or anything else nothing records): Spendly asks on the renewal day. There's an Add expense button on the notification and a green Add pill in the app. It's one tap, never automatic.

One guarded write inside a Room transaction makes sure you end up with one expense when there's a double tap, when the notification and the app pill are both tapped, or when you already typed the renewal yourself.

Reminders to cancel:
- Every free trial gets a first reminder, then a last call the day before it ends.
- Any plan can be marked 'Remind me to cancel' and gets the same before its next charge.
- Yearly and quarterly plans get a heads-up a week ahead by default.

Notification buttons act without opening the app: I've cancelled, Keep it, Remind me to cancel, Add expense and Skip.

A WorkManager job runs every 6 hours. It uses 2.7.1, the version the widgets already run, does the date maths offline, and posts private notifications between 08:00 and 21:00. Reboots, Doze and days with the phone off are covered three ways:
- every reminder window is a day or more wide
- the app shows every reminder too, as a Home chip and amber rows
- a card says when reminders are off, or when the phone is holding Spendly back

As a safety net, when a bank's AutoPay pre-debit SMS names a plan you mean to cancel or have cancelled, Spendly alerts you at once. That path only reads: it never creates or changes an expense.

On screen:
- one new Subscriptions screen and one sheet
- a Subscriptions tile and chip on Home
- a repeat button in Edit expense's header, which turns any expense into a plan in two taps
- a Settings row
- CSV export and import that carry plans

The DB v9 migration only creates a table. Every date, reminder and matching rule is a pure function with JUnit tests. Nothing new goes over the network.

## Why this design

Build on design A (dependable) and take five things from B. A is the stronger base. Its v9 migration only adds a table, so no expense row is touched. Spendly never creates money on its own. Exactly-once rests on one guarded UPDATE inside a Room transaction. Its screens are specified closely enough to draw.

Cut from B: detection from history, linking expenses to plans, auto-recorded renewals, re-anchoring and price-rise alerts. Each one guesses or changes money for little gain. The linking also needs a new unique index on transactions, and REPLACE inserts (Undo, Add) would settle a clash on it by silently deleting another expense.

Take from B:
1. A Credit card choice that adds nothing, because the card bill paid from the bank is already an expense. A's Card would count those renewals twice.
2. Renewal expenses saved at the latest rate under a new RateSource.LATEST, which settleRates never fetches. A's ESTIMATED would send the plan's charge date to Rates.onDate.
3. WorkManager declared at 2.7.1, the version the widgets already run, not 2.10.x.
4. A read-only alert when a bank's AutoPay pre-debit SMS names a plan you mean to cancel, or have cancelled.
5. A 'Reminders may be late' card, and quick picks for common names.

Fix three details in A:
- Names match as whole words. A's first-word rule makes Amazon Prime match any Amazon order.
- Add asks get their own notification tag, so a heads-up can't replace them.
- Saving a plan never swallows its last call.

About 7 working days.

Base: design A (dependable). From it come:
- the separate subscriptions table and the schedule counted from an anchor
- Paid by
- one-tap Add with the guarded recordRenewal
- the reminder stages and markers, and the notification buttons
- the Subscriptions screen, the sheet, and the Home tile and chip
- the Edit expense repeat button
- subscriptions in the CSV

From design B:
- the credit card bill rule (B's CARD_BILL, here PaidBy.CREDIT_CARD)
- RateSource.LATEST for renewals Spendly adds
- WorkManager pinned at Glance's 2.7.1
- the bank AutoPay pre-debit notice, narrowed to a read-only alert, on the live receiver only, for plans marked to cancel or cancelled
- the 'Reminders may be late' card, with its own prefs file
- name quick picks in the sheet
- the Home tile only in the current month
- 'Remind me to cancel' as the name for A's 'Plan to cancel'

Changed from A:
- names match as whole words
- add asks get their own notification tag
- saving never marks a last call as seen
- no Paid by is preselected for a typed expense
- Edit expense's title stays on one line

## Data model

New file data/model/Subscription.kt. The transactions table, the Transaction class and SpendlyPreferences stay as they are.

// One plan paid again and again. It describes the plan; it is never spending
@Entity(tableName = "subscriptions", indices = [Index(value = ["uid"], unique = true)])
data class Subscription(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uid: String = UUID.randomUUID().toString(),   // the same across CSV export and import; an import skips a uid already here
    val name: String,                                 // "Netflix"
    val amount: Double,                               // 649.0, or 20.0 for a USD plan: one charge, as billed
    val currency: String,                             // one of supportedCurrencies
    val category: Category = Category.SUBSCRIPTIONS,  // the renewal expense's category (a gym: HEALTH)
    val cycle: Cycle = Cycle.MONTHLY,
    val cycleDays: Int = 0,                           // Cycle.DAYS only, 7..365; otherwise 0
    val anchor: LocalDate,                            // one real charge date; every charge is counted from it
    val freeTrial: Boolean = false,                   // the charge on the anchor is the first paid one
    val paidBy: PaidBy,                               // no default: the sheet makes you choose
    val remindDays: Int = 0,                          // 0 is off; otherwise 1, 3 or 7 days before a charge
    val status: SubscriptionStatus = SubscriptionStatus.ACTIVE,
    val cancelledOn: LocalDate? = null,
    val lastRecorded: LocalDate? = null,              // latest charge that's in the expenses, or was skipped
    val noticeFor: LocalDate? = null,                 // charge date of the last reminder posted
    val noticeStage: Int = 0,                         // 0 none, 1 first reminder, 2 last call, 3 add ask
    val bankNoticeOn: LocalDate? = null               // day a bank AutoPay notice named it while marked to cancel or cancelled
)
enum class Cycle { WEEKLY, MONTHLY, QUARTERLY, YEARLY, DAYS }
// Who records each renewal: the bank's SMS, the card bill paid from the bank, or the user when asked
enum class PaidBy { BANK, CREDIT_CARD, OTHER }
enum class SubscriptionStatus { ACTIVE, TO_CANCEL, CANCELLED }   // TO_CANCEL is 'Remind me to cancel'

No field has @ColumnInfo(defaultValue). The table is new and Room writes every column, so the migration needs no DEFAULT and Room's schema check has nothing to disagree with.

Converters.kt gets three pairs, stored by name. Each falls back on an unknown name, so a rolled-back app can still read the rows:
- Cycle falls back to MONTHLY.
- PaidBy falls back to OTHER, which asks before adding and never assumes an SMS or a bill.
- SubscriptionStatus falls back to ACTIVE, which keeps reminding.

data/db/SubscriptionDao.kt:
- @Query("SELECT * FROM subscriptions ORDER BY name COLLATE NOCASE, id") fun all(): Flow<List<Subscription>>
- @Query("SELECT * FROM subscriptions ORDER BY id") suspend fun allOnce(): List<Subscription>  (export)
- @Query("SELECT * FROM subscriptions WHERE status != 'CANCELLED'") suspend fun notCancelled(): List<Subscription>  (worker)
- @Query("SELECT * FROM subscriptions WHERE status != 'ACTIVE'") suspend fun cancellingOrCancelled(): List<Subscription>  (bank notices)
- @Query("SELECT * FROM subscriptions WHERE id = :id LIMIT 1") suspend fun byId(id: Long): Subscription?
- @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(s: Subscription): Long  (save, and Undo with the old id)
- @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertNew(list: List<Subscription>): List<Long>  (import)
- @Query("UPDATE subscriptions SET lastRecorded = :charge WHERE id = :id AND (lastRecorded IS NULL OR lastRecorded < :charge)") suspend fun markRecorded(id: Long, charge: LocalDate): Int  (only ever moves forward; this is the exactly-once guard)
- @Query("UPDATE subscriptions SET noticeFor = :charge, noticeStage = :stage WHERE id = :id") suspend fun markNoticed(id: Long, charge: LocalDate, stage: Int)
- @Query("UPDATE subscriptions SET status = :status, cancelledOn = :cancelledOn WHERE id = :id") suspend fun setStatus(id: Long, status: SubscriptionStatus, cancelledOn: LocalDate?)
- @Query("UPDATE subscriptions SET bankNoticeOn = :day WHERE id = :id") suspend fun setBankNotice(id: Long, day: LocalDate?)
- @Query("DELETE FROM subscriptions WHERE id = :id") suspend fun delete(id: Long)
- @Query("DELETE FROM subscriptions") suspend fun deleteAll()

TransactionDao gets one read, for matching:
- @Query("SELECT * FROM transactions WHERE date BETWEEN :from AND :to") suspend fun between(from: LocalDate, to: LocalDate): List<Transaction>
- Dates are ISO text, so text order is date order.

Rates.kt: RateSource gets const val LATEST = "LATEST", commented: the latest rate on the phone when a renewal was added from Subscriptions; never fetched, so no request names that day. CsvBackup's rateSources set gets it too.

A small SharedPreferences file of its own, "spendly_subscriptions", holds one key: last_check, the worker's last run in epoch millis. It's kept apart from spendly_prefs so the worker's writes don't redraw the widgets. Delete all clears it.

SubscriptionRepository(database, rates, context) wraps the DAO. Its recordRenewal(id, charge, now) returns Added(expenseId), Found(expense), Already or Gone, and runs inside database.withTransaction.

The rules are pure functions, with no Android imports:
- subscriptions/Renewals.kt: chargeOn, nextCharge, lastCharge, isOnTrial, deciding, cancelBy, perMonth, the cycle and schedule captions, namesMatch, likelyRecorded, fromExpense, renewalExpense, summarize and attention.
- subscriptions/Reminders.kt: dueNotice, quiet hours, the Home chips, and every notification's exact text.

AUTOINCREMENT means a deleted plan's id is never used again, so a stale notification can't point at another plan.

## Migration

SpendlyDatabase changes:
- @Database(entities = [Transaction::class, Subscription::class], version = 9, exportSchema = true)
- abstract fun subscriptionDao(): SubscriptionDao
- .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
- still no fallbackToDestructiveMigration

// v9 keeps subscriptions in a table of their own; expenses are left exactly as they are
internal val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `subscriptions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uid` TEXT NOT NULL, `name` TEXT NOT NULL, `amount` REAL NOT NULL, `currency` TEXT NOT NULL, `category` TEXT NOT NULL, `cycle` TEXT NOT NULL, `cycleDays` INTEGER NOT NULL, `anchor` TEXT NOT NULL, `freeTrial` INTEGER NOT NULL, `paidBy` TEXT NOT NULL, `remindDays` INTEGER NOT NULL, `status` TEXT NOT NULL, `cancelledOn` TEXT, `lastRecorded` TEXT, `noticeFor` TEXT, `noticeStage` INTEGER NOT NULL, `bankNoticeOn` TEXT)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_subscriptions_uid` ON `subscriptions` (`uid`)")
    }
}
It's internal, like MIGRATION_7_8, so the instrumented test can reach it.

Exported schema:
1. Bump the version and build once. KSP writes app/schemas/com.example.spendly.data.db.SpendlyDatabase/9.json.
2. Copy 9.json's createSql for subscriptions into the migration word for word, replacing ${TABLE_NAME}. The SQL above is what Room generates for the entity as written (field order, NOT NULL for non-null types, no defaults), but the JSON is the source of truth.
3. Commit 9.json. Its transactions table and index must match 8.json exactly, so the diff shows only the new table and its index.

MigrationTest additions, using the same MigrationTestHelper and insert() helper:
- migrate8To9_keepsEveryExpenseAndAddsAnEmptySubscriptionsTable:
  - createDatabase(name, 8), then raw INSERTs of an SMS expense (merchant 'Spotify', category 'SUBSCRIPTIONS', smsKey '1000:42', sender 'FEDBNK') and a manual USD one (item 'ChatGPT Plus', rate 94.11, rateCurrency 'INR', rateSource 'FETCHED'), then close().
  - runMigrationsAndValidate(name, 9, true, SpendlyDatabase.MIGRATION_8_9).
  - Both rows come back unchanged, column for column, and SELECT COUNT(*) FROM subscriptions is 0.
  - A second subscriptions row with the same uid throws SQLiteConstraintException.
  - Inserting smsKey '1000:42' again still throws, so the v8 index survived.
- migrate7To9_runsBothSteps: createDatabase(name, 7) with the 7→8 test's duplicate SMS rows, then runMigrationsAndValidate(name, 9, true, MIGRATION_7_8, MIGRATION_8_9). Ids 1, 3, 4 and 5 survive, as before.

New instrumented SubscriptionDaoTest (Room.inMemoryDatabaseBuilder with runBlocking, like TransactionDaoTest):
- two recordRenewal calls for one charge insert exactly one expense
- recordRenewal with a 'Netflix' expense 2 days from the charge inserts nothing and returns Found
- markRecorded never moves lastRecorded back
- insertNew skips a uid that's already here
- deleteAll empties the table and leaves expenses alone

Run them with ./gradlew connectedDebugAndroidTest. On the phone, export a CSV before installing 1.4.0 over 1.3.0.

## Renewal dates

Schedule. Every charge date is counted from one stored anchor, never by stepping on from the last charge. For n ≥ 0:
- WEEKLY: anchor.plusWeeks(n)
- MONTHLY: plusMonths(n)
- QUARTERLY: plusMonths(3n)
- YEARLY: plusYears(n)
- DAYS: plusDays(cycleDays × n), 7 to 365 days, default 28 (mobile recharges)

java.time moves a missing day to the month's last day. Because every date counts from the anchor, the original day comes back:
- 31 Jan 2027 monthly: 28 Feb, 31 Mar, 30 Apr, 31 May.
- 30 Nov 2026 every 3 months: 28 Feb 2027, 30 May, 30 Aug, 30 Nov, 29 Feb 2028.
- 29 Feb 2028 yearly: 28 Feb 2029, 2030 and 2031, then 29 Feb 2032.

Finding charges:
- nextCharge(on) is the first charge on or after the date. It estimates n from the months (or days) between the anchor and the date, then checks upward from n − 1, so it never counts from the anchor however long the app went unused. Before the anchor, it's the anchor.
- lastCharge(on) is the latest charge on or before the date, and null before the anchor.
- cancelBy(D) = D − 1 day: Spendly assumes you can cancel up to the day before a charge.

The anchor:
- In the sheet, the 'Renews on' date becomes the anchor only when you pick a date yourself. A filled-in or recomputed date leaves the stored anchor alone, so a plan billed on the 31st keeps its day.
- For a plan made from an expense, the expense's date is the anchor.
- The sheet's picker allows today up to two years ahead, unlike Add expense's.

The monthly figure is for display only: amount × factor × fx.rate(currency), from the latest rates on the phone.
- Factors: weekly 30.4375/7, monthly 1, every 3 months 1/3, yearly 1/12, every n days 30.4375/n.
- So ₹100 weekly is about ₹435, ₹1,499 yearly ₹125, ₹349 every 28 days ₹379, and USD 20 ₹1,882.
- Figures are added at full precision and shown in whole rupees. The yearly figure is the monthly one × 12.

Free trials:
- freeTrial = true means the charge on the anchor is the first paid one. isOnTrial(today) = freeTrial && today < anchor.
- Nothing is written when the trial converts. From the anchor on it's an ordinary plan, and the sheet shows the trial switch off and saves false.
- While on trial, a plan is left out of the monthly figure and the active count, and gets a line of its own.
- A charge D is 'deciding' when it's a trial's first charge (freeTrial && D == anchor), or when the plan is marked 'Remind me to cancel'. Deciding charges get the last call.

A renewal that passed while the phone was off or the app went unused:
- No next date is stored, so the next charge is right whenever the app or the worker works it out.
- Only the latest passed charge of an Other plan can be waiting to be added. Notifications ask about it for up to 7 days. The app keeps its Add pill until it's added or skipped, or until the next charge passes. Older charges are never queued.
- Creating, importing or rescheduling a plan sets lastRecorded = lastCharge(today − 1 day). A plan made from an expense uses at least that expense's date. So Spendly never asks about charges from before it knew about the plan, yet a plan entered on its renewal day can still be added that day.
- When a plan is saved, a first reminder that's already due counts as seen, because you've just looked at the date. A last call or an add ask never does. A schedule change clears the marker first.

Time zones and travel:
- Everything is a LocalDate in the phone's current zone. Today is LocalDate.now(), and the view model refreshes it on resume, as it does now. No Instant is stored, and no clock pattern touches a date.
- Dubai is 1 h 30 min behind India. Every reminder window is a day or more wide, so that shift doesn't matter. Quiet hours follow local time.
- A charge billed in the US can post a day later in India. Matching looks 3 days either side.

Cancelled plans get no reminders and no add asks:
- While the paid period runs, the row reads 'Cancelled 25 Dec · until 20 Jan'. The 'until' date is nextCharge(cancelledOn + 1 day), which for a trial is the trial's end.
- After that, it reads 'Cancelled 25 Dec'.

## How renewals count in spending

1. A plan describes; it isn't spending.
- Adding, editing, cancelling or deleting one changes nothing on Home's total, the budget bar, the week bars, Calendar, Insights, Categories or the widgets. They all keep summing Transaction.spend over expenses only.
- The Subscriptions screen's '₹4,654 every month' is an estimate from the latest rates on the phone. It's never stored, and its footnote says 'These amounts aren't added to Spent.'

2. Who records each renewal depends on Paid by.
- UPI or bank (BANK): Spendly never adds it.
  - The bank's debit SMS is recorded by the existing import, with its usual rules, trusted senders and review. Pre-debit notices still make parse() return null.
  - If nothing likely has turned up 2 days after the charge, the row says 'No bank SMS seen for 28 Dec'.
  - Only the plan's sheet then offers 'Add ₹119.00 yourself' and 'Skip, it wasn't charged'. There's never a notification for it, because an SMS read later would make it two.
- Credit card (CREDIT_CARD): Spendly never adds it.
  - Card alerts aren't read, but the bill you pay from your bank is an expense, for example 'Sent Rs.25000 … to cred.club@axisbank', saved as Cred Club. The renewal is inside that bill, so adding it as well would count it twice.
  - The plan still shows its cost, its dates and its reminders.
- Other (OTHER): a debit card, cash, a wallet, or anything else nothing records.
  - Spendly asks every time: 'Add expense' on the renewal-day notification, the green 'Add' pill on the Subscriptions screen, or 'Add ₹649.00 for 20 Dec' in the sheet.
  - It never adds on its own, so a charge that was cancelled with the provider, failed or changed price can't become a wrong expense.

3. The expense a tap makes comes from renewalExpense(plan, charge, fx, now), a pure function:
- amount and currency as billed; merchant = ""; item = the plan's name; category = the plan's
- date = the charge date, with time = now only if the charge is today
- source MANUAL, status CONFIRMED
- In the display currency it has no rate. Otherwise it gets fx.rate(currency), with rateCurrency = the display currency and rateSource = LATEST.
- settleRates never picks up LATEST rows, so no request names the plan's currency and day.
- If you later edit its currency or day, it becomes an ordinary edited expense (ESTIMATED), like anything typed.

4. Exactly once. SubscriptionRepository.recordRenewal(id, charge) runs in one database.withTransaction:
- If the plan is gone, it returns Gone.
- If lastRecorded is on or after the charge, it returns Already and adds nothing.
- If likelyRecorded finds a matching expense within 3 days either side, it marks the charge recorded, adds nothing, and says 'Netflix is already in your expenses'.
- Otherwise it runs the guarded markRecorded(id, charge), and inserts the expense only if that UPDATE changed a row.
So a notification button and the in-app pill tapped together, or a renewal already typed by hand, still end up as one expense.

5. Skip ('Skip', or 'Skip, it wasn't charged') sets lastRecorded = charge and adds no expense. On the Subscriptions screen, the Undo pill reverses an Add (it deletes the added expense and puts back the stored plan row) or a Skip.

6. Making a plan from an expense marks that charge as recorded: lastRecorded = max(expense date, lastCharge(today − 1)). So it's never asked about.

7. A USD plan's expense is USD 20.00 at the latest rate on the phone. The bank's own rupee figure, with its markup, isn't known. Edit the expense to INR for the exact amount.

8. Cancelled plans ask nothing. Expenses they already made stay. A bank SMS still records any charge that happens because a cancellation didn't go through, so it can't hide.

## What Spendly notices by itself

Nothing finds or creates a subscription, or an expense for one, by itself. There are two read-only checks.

1. likelyRecorded(plan, charge, expenses). It hides the Add pill, prevents a double, decides 'No bank SMS seen', and skips an add ask.
- Window: 3 days either side of the charge, over the stored expenses (TransactionDao.between).
- Name test, namesMatch(name, text): both are lowercased and split on anything that isn't a letter or a digit. It's a match when the name's words appear as consecutive whole words in the expense's item, payee or notes, or when the name's words run together appear as one word.
  - Netflix matches NETFLIX.COM, and spotify@hdfcbank gives spotify.
  - JioHotstar matches both JIOHOTSTAR and Jio Hotstar.
  - Amazon Prime doesn't match Amazon Pay or an Amazon order, and Gym doesn't match Gymkhana.
  - A name shorter than 3 letters never matches.
  - All three fields are read because manual expenses keep the name in item, and SMS ones in the payee or the 'From SMS:' notes.
- Other plans need the name test, so a ₹649 grocery bill near the date can't hide a renewal.
- UPI or bank plans also count an expense with the exact amount in the same currency, or an SMS expense from Unknown Merchant at between half and double the amount. That's because executed AutoPay debits worded 'towards NETFLIX' arrive as Unknown Merchant, with the name cut off the 60-character snippet.

2. AutopayNotice.read(body), added in the last build step. It runs only on the live SMS receiver, and only when parse() has already returned null.
- It needs a future phrase and a mandate word.
  - Future phrase: the existing UPCOMING_DEBIT, or 'upcoming debit', 'upcoming payment', 'pre-debit', 'will be processed' or 'will be executed'.
  - Mandate word: 'autopay', 'auto pay', 'e-mandate', 'mandate', 'standing instruction', 'recurring' or 'subscription'.
  - Anything worded like an OTP returns null.
- The amount is the first one that isn't a balance. It uses the parser's AMOUNT_PATTERN and BALANCE_BEFORE, made internal. No date is read.
- It's matched with namesMatch against plans marked 'Remind me to cancel', or cancelled in the last 62 days. On a match, Spendly sets bankNoticeOn = today and posts an alert.
- It never creates a plan, never changes a date, price or status, and never touches an expense.
- 'Scan past SMS' doesn't read notices, since old ones are out of date.

Limits, and why it does no more:
- Card-paid plans never appear in SMS: ACCOUNT_PATTERN drops card alerts and card standing instructions.
- 'Mandate set up' and 'mandate revoked' SMS have no debit keyword, so they aren't used. Bank wording varies, and formats Spendly doesn't know are missed quietly.
- Categories are unreliable: JioHotstar is filed as Other and Jio Cinema as Utilities, while YouTube, Google Play, Apple Media Services, Microsoft, Adobe and ChatGPT aren't listed at all.
- So finding recurring payees would be guessing. Instead, opening the Spotify SMS expense and tapping the repeat button makes a plan in two taps.
- Possible later, both read-only until you tap them: a dismissible 'Looks like a subscription' suggestion, and using pre-debit notices to confirm a known plan's next date.

## Reminders

Mechanism
- SubscriptionReminderWorker, a CoroutineWorker, runs as unique periodic work named "subscription-reminders": every 6 hours, with no constraints (no network, no charging), ExistingPeriodicWorkPolicy.KEEP. Its first run comes right after it's enqueued.
- It needs a direct dependency, at the version the widgets already run:
  - libs.versions.toml: work = "2.7.1", and androidx-work-runtime-ktx = { module = "androidx.work:work-runtime-ktx", version.ref = "work" }
  - app/build.gradle.kts: implementation(libs.androidx.work.runtime.ktx), under a // Subscription reminders comment
  - The resolved graph doesn't change: 2.7.1 already comes in through Glance and is in the Gradle cache, so the widgets' WorkManager stays where it is.
- It uses no expedited or foreground work, because 2.7.1's foreground service declares no type. No AlarmManager, SCHEDULE_EXACT_ALARM or USE_EXACT_ALARM.
- SubscriptionReminders.schedule(context, on) is driven by a collector in SpendlyApplication.onCreate, on subscriptions.all().map { any plan not CANCELLED }.distinctUntilChanged().
  - It enqueues the work when there's a plan that isn't cancelled, and calls cancelUniqueWork when there's none. So a phone with no plans runs nothing, and Delete all stops the work.
  - The first time it enqueues, if spendly_subscriptions has no last_check, it writes now. That way a job that never runs still shows the 'Reminders may be late' card after 36 hours.
- A second collector removes posted subscription notifications whose plan is gone or cancelled.

Each run:
1. It writes last_check = now.
2. Quiet hours: before 08:00 or from 21:00 local time, it posts nothing. With four runs a day, at least two fall in waking hours.
3. If it can't post (the Android 13+ permission is missing, notifications are off for the app, or the channel's importance is NONE), it marks nothing. So reminders still post once they're allowed, if they're still due.
4. It reads notCancelled(), and the stored expenses from 14 days back to 3 days ahead. For each plan, dueNotice(plan, today, expenses) gives at most one notice; the worker posts it and calls markNoticed(id, charge, stage).
5. It removes any add-ask notification whose renewal has since turned up in the expenses.
6. It returns Result.success(). Exceptions are logged by class name only.

When each notice is due. D is the next charge, or the trial's end; for add asks, it's the latest passed charge after lastRecorded.
- Stage 1, the first reminder: only when remindDays > 0. It runs from D − remindDays to D − 2 for a deciding charge, or to D − 1 otherwise. For an ordinary plan it's a heads-up; otherwise it's a trial reminder or a cancel reminder.
- Stage 2, the last call: deciding charges only, on D − 1 and D.
- Stage 3, the add ask: Other plans whose charge isn't recorded and isn't likelyRecorded. It runs from D (D + 1 for a deciding charge) to D + 7. UPI or bank and Credit card plans never get one.
- A notice posts only when its (charge, stage) is later than the stored (noticeFor, noticeStage). Each run takes, per plan, the earliest charge and its highest due stage. So nothing repeats, and a phone that was off posts one notification, not three.
- Saving a plan marks a first reminder that's already due as seen, but never a last call or an add ask. 'Keep it' on a trial sets the marker to (D, 2), so its last call doesn't come.

Reboot, Doze and a phone that was off:
- WorkManager keeps its work in its own database. Its RescheduleReceiver reschedules it after BOOT_COMPLETED, TIME_SET and TIMEZONE_CHANGED, and it's already in the merged manifest along with RECEIVE_BOOT_COMPLETED. Spendly adds no boot receiver of its own. After a force-stop, WorkManager reschedules on the next app start.
- In Doze and App Standby the job waits for a maintenance window. That's why every notice has a window of a day or more: the first reminder spans remindDays days, the last call 2 days, and the add ask 8 days.
- After the phone has been off, anything still in its window posts on the first run. A cancel deadline that has already passed isn't announced late; the row shows the next 'Cancel by' date.
- One UI's sleeping apps can hold the job back. When last_check is over 36 hours old and a plan isn't cancelled, the Subscriptions screen shows 'Reminders may be late'.

Android 13 and later:
- POST_NOTIFICATIONS is already declared. The manifest comment changes to say it's for SMS expense alerts and subscription reminders, and the manifest gets <receiver android:name=".subscriptions.SubscriptionActionReceiver" android:exported="false" />.
- MainNavigation gets one RequestPermission launcher. It asks the first time a plan is saved in a launch (a rememberSaveable flag) while the permission isn't granted, whether or not SMS is allowed. MainActivity's SMS-tied ask stays as it is.
- If it's denied, nothing breaks.
  - The Subscriptions screen shows 'Reminders are off' with 'Allow'. That asks again, or opens Settings.ACTION_APP_NOTIFICATION_SETTINGS once Android won't ask any more.
  - Every reminder still shows in the app: the Home chip, the Home tile and the amber rows.
- Android 8 to 12 need no runtime ask.

The channel: id "subscription_reminders", name 'Subscription reminders', description 'Before a subscription renews or a free trial ends, and when a renewal can be added', IMPORTANCE_DEFAULT.

Every notice:
- Small icon ic_stat_spendly, BigTextStyle, CATEGORY_REMINDER, setAutoCancel(true).
- VISIBILITY_PRIVATE, with a public version titled 'Subscription reminder', so no name or amount shows on the lock screen.
- Ids:
  - Reminders and bank alerts use notify(tag "subscription", id = the plan's id), so a later stage replaces an earlier one.
  - Add asks use the tag "subscription_add", so a heads-up can't replace them.
  - SmsNotifier posts with no tag, so none of these can replace an SMS expense alert.
- Tapping the body uses PendingIntent.getActivity(requestCode = the plan's id) with flags FLAG_IMMUTABLE | FLAG_UPDATE_CURRENT. It opens MainActivity with data spendly://subscription/<id>, the extra EXTRA_SUBSCRIPTION_ID = "com.example.spendly.SUBSCRIPTION_ID", and NEW_TASK | CLEAR_TOP | SINGLE_TOP. That opens the plan's sheet. The data URI keeps it apart from SmsNotifier's intents, which have no data, and from the widgets' spendly://widget/… ones.
- Buttons use PendingIntent.getBroadcast to SubscriptionActionReceiver, with data spendly://subscription/<id>/<action>/<yyyy-MM-dd>. The receiver works like SmsReceiver (goAsync and Dispatchers.IO).
  - It re-reads the plan, and ignores a date that's no longer one of its charges.
  - It acts, then closes or replaces the notification.
  - It logs class names only.

Exact texts. Dates use the pattern 'EEE, d MMM'. A single amount shows its paise, through formatMoney; foreign amounts go through foreignSymbol; approximations are in whole rupees.
1. Heads-up:
   - Title: 'Amazon Prime renews in 7 days', or for 1 day 'Amazon Prime renews tomorrow'
   - Text: '₹1,499.00 on Fri, 1 Jan'
   - Button: [Remind me to cancel]
2. Trial, first reminder:
   - Title: 'SonyLIV trial ends in 3 days'
   - Text: 'Cancel by Sun, 27 Dec, or it's ₹399.00 a month from 28 Dec'
   - Buttons: [I've cancelled] [Keep it]
3. Trial, last call:
   - The day before: 'Last day to cancel SonyLIV' / 'The free trial ends tomorrow, then it's ₹399.00 a month'
   - On the day, only if the day before was missed: 'SonyLIV trial ends today' / 'Cancel now if you don't want to pay ₹399.00 a month'
   - Buttons: [I've cancelled] [Keep it]
4. Remind me to cancel, first reminder:
   - Title: 'Cancel Spotify by Sun, 27 Dec'
   - Text: 'It renews on Mon, 28 Dec for ₹119.00'
   - Buttons: [I've cancelled] [Keep it]
5. Remind me to cancel, last call:
   - The day before: 'Last day to cancel Spotify' / 'It renews tomorrow for ₹119.00'
   - On the day: 'Spotify renews today' / 'Cancel now if you still mean to. It's ₹119.00'
   - Buttons: [I've cancelled] [Keep it]
6. Add ask (Other plans):
   - Title on the day: 'Netflix renews today'. Afterwards: 'Netflix renewed on 20 Dec'
   - Text: '₹649.00. Add it to your expenses?' For a USD plan: 'USD 20.00, about ₹1,882. Add it to your expenses?'
   - Buttons: [Add expense] [Skip]
7. Bank notice, plan marked to cancel:
   - Title: 'Your bank is about to take ₹119.00 for Spotify'
   - Text: 'Its AutoPay notice came today. Cancel now if you still mean to'
   - Buttons: [I've cancelled] [Keep it]
8. Bank notice, cancelled plan:
   - Title: 'Zee5's AutoPay is still on'
   - Text: 'Your bank says it will take ₹99.00, though you cancelled. Stop the AutoPay in your UPI app'
   - No buttons
The amount in 7 and 8 is the one in the bank's notice; if it has none, the plan's.

Short confirmations replace the notification silently for 4 seconds (setTimeoutAfter):
- 'Added ₹649.00 for Netflix' / 'Dated 20 Dec, under Subscriptions'
- 'Netflix is already in your expenses' / '₹649.00 on 20 Dec'
- 'Spotify marked cancelled' / 'No more reminders for it'
- 'Spendly will remind you to cancel Amazon Prime' / 'On Thu, 31 Dec, the last day'

What the buttons do:
- I've cancelled: sets CANCELLED and cancelledOn = today.
- Keep it: ends a trial's reminders (marker (D, 2)), or turns 'Remind me to cancel' back to ACTIVE. Either way it clears bankNoticeOn.
- Remind me to cancel: sets TO_CANCEL, so the last call follows.
- Add expense: recordRenewal(id, D).
- Skip: sets lastRecorded = D.

With the example data, on Fri 25 Dec 2026:
- Today, Amazon Prime's heads-up, Spotify's 'Cancel by' and SonyLIV's trial reminder post.
- On Sun 27 Dec, the two last calls post.
- Netflix's add ask already posted on Sun 20 Dec.

The CLAUDE.md privacy section changes:
- POST_NOTIFICATIONS is declared for two local alerts, both private on the lock screen:
  - SmsNotifier: a bank SMS expense was recorded.
  - SubscriptionNotifier: a renewal or a trial's end is near, a renewal can be added, or a bank AutoPay notice names a plan you're cancelling.
- On Android 13+ it's asked for when SMS is allowed, and when a subscription is first saved.
- Subscription reminders are SubscriptionReminderWorker, WorkManager 2.7.1 periodic work every 6 hours with no constraints and no network. It reads the database and posts local notifications. There are no exact alarms.

## Reminders to cancel, and cancelling

What 'remind me to cancel' means here. These are the moments money is lost by forgetting, chosen so there isn't a notification every week for every plan:
1. A free trial ends.
   - Always on for a trial: a first reminder remindDays before (3 by default), then a last call the day before.
   - Most forgotten cancellations are trials.
2. 'Remind me to cancel' (status TO_CANCEL), for 'I mean to drop this before it charges again'.
   - You set it from the sheet, or from a heads-up's button.
   - The same first reminder and last call come before each charge, until it's marked cancelled or you tap 'Keep it'.
   - Its row and the Home chip say 'Cancel by 27 Dec' in amber.
3. A heads-up before a renewal, optional for any plan: Off, 1, 3 or 7 days.
   - On at 7 days by default for yearly and every-3-months plans: big, rare charges such as Amazon Prime's ₹1,499.
   - Off by default for weekly, monthly and custom plans, where it would be noise.
   - Its one button is 'Remind me to cancel'.
4. A safety net from the bank. When a bank's AutoPay pre-debit SMS names a plan marked to cancel, or one cancelled in the last 62 days, Spendly alerts at once. The money usually goes within a day, and a mandate can outlive the plan.

Left out: a monthly 'review your subscriptions' notification. The screen's '₹55,846 a year' does that job without a ping.

Marking a plan cancelled:
- 'I've cancelled it' in the plan's sheet, followed by a 5-second Undo pill: 'Netflix marked cancelled · Undo'.
- Or 'I've cancelled' on any trial, cancel or bank-notice reminder.
- Either sets CANCELLED and cancelledOn = today.
- For a UPI or bank plan marked to cancel, the sheet adds: 'Cancelling in Spotify, or stopping the AutoPay in your UPI app, both end it'.

What stops:
- Every reminder and add ask for it. The worker skips CANCELLED plans, and the collector removes posted notifications at once.
- Its share of the monthly and yearly figures, and of the active count.
- Its Home chip and its row on Home's tile.

Where it goes: to the Cancelled tile. It reads 'Cancelled 25 Dec · until 20 Jan' while the paid period runs, then 'Cancelled 25 Dec'.

What stays:
- Every expense it already recorded, since that was real money.
- Spending totals, which plans never drove.
- The bank SMS import. A charge that still happens is recorded, and a pre-debit notice within 62 days brings the alert 'Zee5's AutoPay is still on' and, for 3 days, the amber Home chip 'Zee5 AutoPay is still on'.

Other actions:
- 'Keep it' removes a 'Remind me to cancel' mark, or ends a trial's reminders.
- 'I've subscribed again', on a cancelled plan's sheet, makes it active again. 'Renews on' is set to the next charge from its old schedule, and you can change it before saving.
- 'Delete subscription' removes the plan after a confirm dialog. Its expenses stay.

## Ways in

New nav key in NavigationKeys.kt:
- @Serializable data class SubscriptionsDestination(val openId: Long = 0, val addNew: Boolean = false) : NavKey
- Navigation.kt gets an entry<SubscriptionsDestination> with the default slide motion.
- It isn't a tab. The dock stays, and lights the root of the back stack: Home, when it's opened from Home or Settings.

Ways in:
- Home's Subscriptions tile, in the current month:
  - “View all” opens SubscriptionsDestination().
  - A row opens SubscriptionsDestination(openId = id).
  - The empty-state pill opens SubscriptionsDestination(addNew = true).
- The chips on Home's total tile:
  - A one-plan chip (“Cancel Spotify by 27 Dec”, “SonyLIV trial ends 28 Dec”, “Zee5 AutoPay is still on”) opens that plan.
  - “2 to cancel soon” opens the screen.
- Edit expense's repeat button opens the filled-in sheet right over Edit expense. When a live plan matches, it opens Subscriptions on that plan instead.
- Settings › General › Subscriptions.
- Notification taps:
  - MainActivity reads EXTRA_SUBSCRIPTION_ID in onCreate (on a fresh start) and in onNewIntent into openSubscriptionId. It ignores launches from Recents, as transactionIdExtra already does.
  - MainNavigation then pushes SubscriptionsDestination(openId) once the plans have loaded. If the plan was deleted, it shows the toast “That subscription was deleted” instead.
- Notification buttons act without opening the app.

What doesn't change:
- Calendar: no renewal marks. MonthHeader and selectedMonth stay backward-looking.
- Insights and Categories.
- Activity rows: CLAUDE.md allows only the SMS mark, so a renewal expense reads like any typed one: “Netflix” with the Subscriptions dot.
- The five widgets: they read expenses only. A renewal expense shows in them like any other, and redraws them through the existing collector.
- Add expense for a new expense, and Quick add.
- SmsParser.parse and SmsReader.

## Screens

### Subscriptions screen (new), with plans

Example data: Fri 25 Dec 2026, display currency INR, the phone's rate ₹94.11 to the dollar. The plans:
- Netflix ₹649 monthly, paid by Other; renewed 20 Dec, not added yet
- Spotify ₹119 monthly, UPI or bank; Remind me to cancel, renews 28 Dec, remind 3 days before
- SonyLIV ₹399 monthly, UPI or bank; free trial until 28 Dec
- Amazon Prime ₹1,499 yearly, UPI or bank; renews 1 Jan, remind 7 days before
- YouTube Premium ₹149 monthly; renews 2 Jan
- Gym ₹1,500 monthly, category Health; renews 5 Jan
- Google One ₹130 monthly, Credit card; renews 9 Jan
- JioHotstar ₹299 every 3 months; renews 15 Jan
- ChatGPT Plus USD 20 monthly, Credit card; renews 18 Jan
- Zee5 ₹99 monthly; cancelled 12 Nov

Frame: Scaffold(containerColor = Color.Transparent, contentWindowInsets = WindowInsets(0.dp)). A LazyColumn with statusBarsPadding, 16dp sides and 16dp gaps. The dock shows, with Home lit.

1. Header: ScreenHeader(“Subscriptions”, onBack), with the round 40dp back button and the 26sp Space Grotesk Bold title. Trailing: a round 40dp colors.container button with Icons.Default.Add at 18dp (contentDescription “Add subscription”). It opens the New subscription sheet.

2. At most one charcoal card here: a SpendlyCard in colors.quiet.background, 24dp corners, 20dp padding. Its text is a polite live region.
   a. When notifications can't be posted and a plan isn't cancelled:
      - “Reminders are off” (14sp Medium)
      - “Android isn't letting Spendly show notifications, so trial and renewal reminders only appear here and on Home.” (13sp textSecondary, 20sp line height)
      - A pill “Allow” (14sp Medium, onPrimary on primary, CircleShape, 16 × 10dp padding)
   b. Otherwise, when the last background check is over 36 hours old and a plan isn't cancelled:
      - “Reminders may be late”
      - “Spendly last checked for reminders on Tue, 22 Dec. Your phone may be putting it to sleep: in Settings > Apps > Spendly > Battery, choose Unrestricted.”
      - A pill “Open settings”, which opens Spendly's app info

3. The screen's one emerald tile: TintedTile(colors.tint(Emerald)), 20dp padding.
   - “Every month” (13sp textSecondary)
   - “₹4,654” (Space Grotesk Bold, autoSize 20–40sp, tabular figures; counts up with animateAmountAsState)
   - “₹55,846 a year · 8 active” (13sp textMuted)
   - 12dp gap, a 1dp divider, then a 6dp gap
   - One row per other currency: “USD 20.00 a month” (Space Grotesk 15sp Medium) on the left, “≈ ₹1,882” (13sp textSecondary) on the right
   - One line per trial: “SonyLIV is free until 28 Dec, then ₹399.00 a month” (13sp textSecondary). With two or more: “2 free trials, then ₹798 a month”
   - The currency and trial lines show only when there's something to show.
   - TalkBack reads “Subscriptions cost about ₹4,654 a month, ₹55,846 a year, 8 active”.

4. A charcoal tile “Next renewals”: TintedTile(colors.quiet), 20dp padding.
   - The heading is Space Grotesk 16sp Medium, marked as a heading, then an 8dp gap. Rows have dividers starting at 56dp, as in TransactionRows.
   - Each row:
     - at least 56dp tall
     - a 40dp containerHigh circle with the category icon (Category.getIcon(), 18dp, textSecondary)
     - the name, 14sp Medium, on one line
     - under it, a 6dp category-colour dot and a 12sp caption
     - on the right, the amount as billed (Space Grotesk 14sp Medium, tabular, with paise) over a 12sp textSecondary caption
   - Rows, soonest first by the date that needs you:
     - Netflix: “Renewed 20 Dec · not added yet” (amber). Right: “₹649.00” over “a month”, then a green “Add” pill (12sp Medium, OnTintSafe text on TintSafe, CircleShape, 10 × 2dp padding, like Paid)
     - Spotify: “Cancel by 27 Dec · renews 28 Dec” (amber). Right: “₹119.00” / “a month”
     - SonyLIV: “Free trial · cancel by 27 Dec” (amber). Right: “₹399.00” / “a month from 28 Dec”
     - Amazon Prime: “Renews in 7 days · 1 Jan”. Right: “₹1,499.00” / “a year”
     - YouTube Premium: “Renews in 8 days · 2 Jan”. Right: “₹149.00” / “a month”
     - Gym (Health icon and dot): “Renews in 11 days · 5 Jan”. Right: “₹1,500.00” / “a month”
     - Google One: “Renews 9 Jan”. Right: “₹130.00” / “a month”
     - JioHotstar: “Renews 15 Jan”. Right: “₹299.00” / “every 3 months”
     - ChatGPT Plus: “Renews 18 Jan”. Right: “USD 20.00” / “≈ ₹1,882 a month”
   - Caption rules:
     - “Renews today”, “Renews tomorrow”, or “Renews in N days · d MMM” under 14 days; otherwise “Renews d MMM”, with the year added beyond 180 days (“Renews 3 Mar 2028”).
     - Amber is used only for a cancel deadline inside its reminder window, a renewal not added yet, or a bank AutoPay notice in the last 3 days (“Bank AutoPay notice today · cancel by 27 Dec”).
     - A UPI or bank plan with nothing found 2 days after its charge reads “No bank SMS seen for 28 Dec” (textSecondary).
   - Tapping a row opens its sheet; “Add” records the renewal.
   - TalkBack per row: “Netflix, ₹649.00 a month, renewed 20 December, not added yet”, with an “Add expense” custom action.

5. A charcoal tile “Cancelled”, only if there are any, most recent first.
   - Zee5: “Cancelled 12 Nov”. Right: “₹99.00” / “a month”, with the amount in textSecondary.
   - A plan cancelled today reads “Cancelled 25 Dec · until 20 Jan”.
   - After a bank notice in the last 3 days, an amber caption: “Bank says AutoPay is still on”.

6. A footnote, 12sp textMuted, 4dp side padding: “These amounts aren't added to Spent. A renewal counts once it's an expense: from your bank's SMS, in your card bill, or when you tap Add.”

7. Spacer(Modifier.navigationBarsPadding().height(DockClearance)).

Undo pill: bottom centre, above the dock, styled like “Expense deleted” (colors.popup, 1dp border, polite live region). It stays 5 seconds, or the accessibility timeout. Messages, each with “Undo”: “Netflix marked cancelled”, “Added ₹649.00 for Netflix”, “Skipped Netflix's 20 Dec renewal”.

### Subscriptions screen before any plan

1. The same header, with its + button.
2. Emerald tile:
   - “Every month” (13sp textSecondary)
   - “₹0” (Space Grotesk Bold, 40sp)
   - “No subscriptions yet” (13sp textMuted)
3. Charcoal card, 20dp padding:
   - “Track a subscription” (Space Grotesk 16sp Medium)
   - “Add the plans you pay for. Spendly shows what they cost each month and reminds you before a renewal or a free trial ends, so you can cancel in time.” (14sp textSecondary, 20sp line height)
   - a 12dp gap, then a pill “Add subscription” (primary with onPrimary text, 14sp Medium, CircleShape, 16 × 10dp padding)
   - an 8dp gap, then “Or open an expense and tap the repeat button at the top.” (12sp textMuted)
4. The DockClearance spacer.

### Subscription sheet: new plan

Frame: ModalBottomSheet(sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = colors.popup). Its Column has verticalScroll, navigationBarsPadding and imePadding, 20dp sides, 16dp bottom padding and 14dp gaps. Its state lives in rememberSaveable.

1. “New subscription” (Space Grotesk 22sp Bold).

2. Name: an OutlinedTextField with popupFieldColors() and 14dp corners. Label “Name”, placeholder “e.g. Netflix”, words capitalised, one line.
   While it's empty, a FlowRow of quick picks shows under it (8dp gaps; 14sp Medium pills on containerHigh): “Netflix”, “Spotify”, “YouTube Premium”, “JioHotstar”, “Amazon Prime”, “Google One”. A tap fills in the name only.

3. Price row:
   - A currency pill, “₹ INR ▾” (containerHigh, CircleShape, 14sp Medium). It opens a colors.popup DropdownMenu: “₹ INR”, “AED”, “$ USD”, “€ EUR”, “£ GBP”, “¥ JPY”, “$ CAD”, “$ AUD”, “$ SGD”, “CHF”. A new plan starts in the display currency.
   - An OutlinedTextField labelled “Price”, with a decimal keyboard and GroupedAmount(symbol); up to 9 digits and 2 decimals.
   - In another currency, a line under it: “≈ ₹1,882 at today's rate” (12sp textSecondary).

4. “How often” (13sp textSecondary), then a FlowRow of radio pills (selectableGroup, Role.RadioButton, 14sp Medium; the selected one is primary with onPrimary text, the rest containerHigh with textPrimary):
   - “Weekly”, “Monthly” (the default), “Every 3 months”, “Yearly”, “Custom”
   - Custom reveals “Every [28] days”, a 3-digit field whose error reads “Between 7 and 365 days”.

5. “Renews on” (13sp textSecondary). It reads “Free trial ends” while the trial switch is on.
   - A date pill like Add expense's: a calendar icon, then “Choose a date” until one is picked, then for example “Fri, 1 Jan 2027”.
   - It opens a DatePickerDialog that allows today up to two years ahead, with “Done” and “Cancel”.
   - A caption under it (12sp textSecondary):
     - Monthly: “Then every month on the 20th”
     - The 29th to 31st: “Then every month on the 31st, or the last day of shorter months”
     - Yearly: “Then every year on 1 Jan”
     - 29 Feb: “Then every year on 29 Feb, or 28 Feb”
     - Weekly: “Then every Friday”
     - Every 3 months: “Then every 3 months on the 20th”
     - Custom: “Then every 28 days”

6. A Free trial row. The whole row toggles (Role.Switch), with the Switch colours from Settings.
   - “Free trial” (14sp Medium)
   - “Nothing to pay until the date above. Spendly reminds you before it ends and on the last day” (12sp textSecondary)

7. “Paid by” (13sp textSecondary), then the pills “UPI or bank”, “Credit card”, “Other”. None is selected for a new plan. The caption under them (12sp textSecondary):
   - before a choice: “Choose one, so Spendly knows how each renewal gets counted”
   - UPI or bank: “Your bank's SMS adds each renewal to your expenses”
   - Credit card: “Counted when you pay the card bill from your bank, so Spendly adds nothing”
   - Other: “Debit card, cash or anything else: Spendly asks you to add each renewal”

8. “Remind me before it renews” (13sp textSecondary), then the pills “Off”, “1 day”, “3 days”, “7 days”.
   - It starts on Off. It moves to 7 days when Yearly or Every 3 months is picked, and to 3 days when Free trial is turned on. It stops following those once you tap a pill.
   - With Free trial on, the caption reads “Plus a last reminder the day before”.

9. A row: “Category” (14sp) on the left; on the right, a pill with the category's icon, “Subscriptions” and ▾. It opens a DropdownMenu of the 10 categories, each with its icon and name.

10. “Save subscription”: full width, 16dp corners, colors.primary with onPrimary text, 15sp Medium, 14dp vertical padding. It's disabled, at alpha 0.4, until there's a name, a price above 0, a date and a Paid by choice (and custom days between 7 and 365).

Example, filled in:
- Name “Amazon Prime”
- “₹ INR” and “1,499”
- “Yearly” selected
- “Fri, 1 Jan 2027”, with “Then every year on 1 Jan”
- Free trial off
- “UPI or bank”, with its caption
- Remind me “7 days” (set by Yearly)
- Category “Subscriptions”
- Save is enabled

After saving:
- The sheet closes, and a Toast says “Amazon Prime added to subscriptions”.
- On the first save in a launch, on Android 13+ without the permission, the system asks for notifications.

### Subscription sheet: from an expense (Edit expense, repeat button)

The same sheet, with these differences:
- Title: “Track as a subscription”. Under it (12sp textSecondary): “Filled in from your expense on 20 Dec”.
- Filled in from the expense:
  - Name: “Netflix”, from the item, or else the payee unless it's Unknown Merchant. With neither, the field is empty and focused, and the quick picks show.
  - Price: “₹ INR” and “649”.
  - How often: “Monthly”.
  - Renews on: “Wed, 20 Jan 2027”, with “Then every month on the 20th”.
  - Free trial: off.
  - Paid by: “UPI or bank” for an SMS expense. For a typed expense, nothing is chosen, and Save stays dimmed until you pick one.
  - Remind me before it renews: “Off”.
  - Category: the expense's.
- Tap “Save subscription”: two taps in all, for an SMS expense.
- The expense's own charge counts as recorded and is never asked about.
- A Toast: “Netflix added to subscriptions”. On the first save in a launch, Android 13+ may then ask for notifications.
- The repeat button in Edit expense's header turns green.

### Subscription sheet: an existing plan

Example: Netflix, paid by Other, with its 20 Dec renewal not added; opened on Fri 25 Dec 2026.

1. Title: “Netflix” (Space Grotesk 22sp Bold).

2. A renewal block, only while a charge is waiting:
   - Other plan:
     - “Renewed on 20 Dec” (13sp textSecondary)
     - A full-width green button, “Add ₹649.00 for 20 Dec” (OnTintSafe text on TintSafe, 16dp corners, 15sp Medium, 14dp vertical padding, like “They've paid me back”)
     - A centred text button, “Skip, it wasn't charged” (13sp textSecondary)
   - UPI or bank plan with nothing found 2 days after its charge:
     - “No bank SMS seen for 28 Dec” (13sp textSecondary)
     - Two centred text buttons: “Add ₹119.00 yourself” and “Skip, it wasn't charged”

3. The new plan's fields, filled in. “Renews on” shows the next charge, “Wed, 20 Jan 2027”, with “Then every month on the 20th”.

4. “Save changes”, styled like “Save subscription”, dimmed until something changes.

5. Status block for an active plan:
   - A full-width secondary button, “Remind me to cancel” (containerHigh with textPrimary, 16dp corners, 15sp Medium)
   - Caption (12sp textSecondary): “Spendly reminds you on 17 Jan and on 19 Jan, the last day to cancel”. With Remind me before it renews off: “Spendly reminds you on 19 Jan, the last day to cancel”
   - A text button, “I've cancelled it” (14sp Medium, textPrimary)
   - A text button, “Delete subscription” (14sp, colors.error)

   For a plan marked to cancel (Spotify, UPI or bank):
   - Under the title, in amber at 13sp: “You plan to cancel this by Sun, 27 Dec”
   - After a bank notice in the last 3 days, also amber at 13sp: “Your bank sent an AutoPay notice for it today”
   - At 12sp textSecondary: “Cancelling in Spotify, or stopping the AutoPay in your UPI app, both end it”
   - Buttons: a full-width “I've cancelled it”, then text buttons “Keep it” and “Delete subscription”

   A plan still on its free trial shows under the title (13sp textSecondary): “Free until 28 Dec, then ₹399.00 a month”.

6. Delete confirmation: an AlertDialog in colors.popup.
   - Title: “Delete Netflix?”
   - Text: “It's removed from your subscriptions. Expenses already recorded stay.”
   - Buttons: “Delete” (colors.error) and “Cancel”

### Subscription sheet: a cancelled plan

1. Title: “Zee5” (Space Grotesk 22sp Bold).
2. “Cancelled 12 Nov” (13sp textSecondary). While the paid period runs: “Cancelled 25 Dec · access until 20 Jan”. After a bank notice in the last 3 days, in amber at 13sp: “Your bank says AutoPay is still on. Stop it in your UPI app”.
3. The plan's fields.
4. A full-width secondary button, “I've subscribed again”. It turns the sheet into an active plan, with “Renews on” set to the next charge from the old schedule (which you can change), and the button becomes “Save subscription”.
5. A text button, “Delete subscription” (colors.error).

### Home (changed)

Example: Fri 25 Dec 2026, December 2026 shown, 3 SMS expenses to check, ₹1,100 owed to you.

1. Header (MonthHeader and the Settings button): unchanged.

2. The emerald total tile: unchanged except its foot.
   - The chips' Row becomes FlowRow(horizontalArrangement = spacedBy(8.dp), verticalArrangement = spacedBy(8.dp)), so a third chip wraps onto a new line instead of being cut off. The chips show when any of them has something to say.
   - In order: “3 to check”, “₹1,100 owed to you”, then the new subscription chips. They're the existing TileReminder: an amber dot, 13sp Medium, on containerHigh.
   - A cancel chip shows from a trial's (or a 'Remind me to cancel' plan's) first reminder day through its charge day:
     - for one plan: “Cancel Spotify by 27 Dec”, or for a trial “SonyLIV trial ends 28 Dec”
     - for two or more: “2 to cancel soon” (today's example)
   - For 3 days after a bank AutoPay notice for a cancelled plan: “Zee5 AutoPay is still on”.
   - A one-plan chip opens that plan's sheet; “2 to cancel soon” opens Subscriptions.

3. The ring and week tiles: unchanged.

4. By category: unchanged.

5. A new charcoal tile, shown only in the current month and not while “Start tracking” is showing.
   - TintedTile(colors.quiet), 24dp corners, 20dp padding, Modifier.softRise(rise[3]). rememberSoftRise(tiles = 5), and Recent expenses becomes rise[4].
   - Heading row: “Subscriptions” (Space Grotesk 16sp Medium, a heading) on the left; “View all” (14sp textSecondary) and a 16dp ChevronRight on the right, read as “View all subscriptions”.
   - A 4dp gap, then “₹4,654” (Space Grotesk 15sp Medium, tabular figures) followed by “ a month · 8 active” (13sp textSecondary), on the same baseline.
   - An 8dp gap, then up to three SubscriptionRows: read-only, without the Add pill, showing what needs you or renews in the next 14 days, in the screen's order:
     - Netflix: “Renewed 20 Dec · not added yet”, ₹649.00 / a month
     - Spotify: “Cancel by 27 Dec · renews 28 Dec”, ₹119.00 / a month
     - SonyLIV: “Free trial · cancel by 27 Dec”, ₹399.00 / a month from 28 Dec
   - With nothing in the next 14 days: “Nothing renews in the next 2 weeks” (14sp textSecondary).
   - With only cancelled plans: “No active subscriptions · 1 cancelled” (14sp textSecondary).
   - Before any plan: the heading without View all; “Add the plans you pay for to see what they cost and get a reminder before they renew.” (14sp textSecondary); a 12dp gap; then a pill “Add subscription” (primary with onPrimary text, 14sp Medium, CircleShape, 16 × 10dp padding).
   - A row opens its plan's sheet. View all opens Subscriptions. The pill opens the New subscription sheet.

6. Recent expenses: unchanged.

7. The DockClearance spacer: unchanged.

### Edit expense (header only)

The header row becomes: “Edit expense”, then [repeat], [delete], [close].
- The title stays 26sp Space Grotesk Bold with weight 1f, and gains maxLines = 1 with autoSize 20–26sp, so it can't wrap beside three buttons.
- Each button is a 36dp IconButton with a 20dp icon in textSecondary.
- The new repeat button goes before Delete and shows Category.SUBSCRIPTIONS.getIcon() (the loop arrows).
  - When no live plan's name matches this expense's item or payee, its contentDescription is “Track as a subscription”, and it opens the “Track as a subscription” sheet over this screen.
  - When one does, it's tinted TintSafe, its contentDescription is “Open Netflix subscription”, and it opens Subscriptions on that plan's sheet.
- Nothing else moves and the row's height doesn't change, so the screen still fits without scrolling.
- Add expense, for a new expense, gets no button.

### Settings (changed rows only)

1. General card: after “Monthly budget” and a divider, a new SettingsRow.
   - Icon: Category.SUBSCRIPTIONS.getIcon(). Title: “Subscriptions”.
   - Subtitle: “Track plans and get reminded before they renew” when there are none, otherwise “8 active · ₹4,654 a month”.
   - It opens Subscriptions.
2. Data card:
   - Export expenses: subtitle “Save all 412 expenses and 10 subscriptions as a CSV file, SMS snippets included”. The “and 10 subscriptions” part shows only when there are some. It's enabled when either count is above 0, and reads “Nothing to export yet” when both are 0. The result line: “Exported 412 expenses and 10 subscriptions”.
   - Import expenses: subtitle “Add expenses and subscriptions from a Spendly CSV file”. The result line: “Imported 12 expenses · 10 subscriptions”, followed as today by “· 1 to check” or “· skipped 2 rows it couldn't read” when they apply.
   - Delete all data: subtitle “Removes every expense and subscription from this phone”. The dialog: “This removes every expense and subscription from this phone. It cannot be undone.”
Everything else is unchanged: the currency, appearance, widgets and SMS rows.

### Notifications (shade and lock screen)

The channel shows as “Subscription reminders” in Spendly's notification settings.

Each notification, top to bottom:
- Spendly's small icon, with “Spendly · now”
- the title, on one line
- the text, which wraps (BigTextStyle)
- its buttons, in a row
Tapping the body opens the plan's sheet. On the lock screen, with notifications set to private, only “Subscription reminder” shows.

The shade on Fri 25 Dec 2026, newest first:
1. “SonyLIV trial ends in 3 days” / “Cancel by Sun, 27 Dec, or it's ₹399.00 a month from 28 Dec” / [I've cancelled] [Keep it]
2. “Cancel Spotify by Sun, 27 Dec” / “It renews on Mon, 28 Dec for ₹119.00” / [I've cancelled] [Keep it]
3. “Amazon Prime renews in 7 days” / “₹1,499.00 on Fri, 1 Jan” / [Remind me to cancel]
4. Posted on Sun 20 Dec, if it's still there: “Netflix renews today” / “₹649.00. Add it to your expenses?” / [Add expense] [Skip]

What the buttons show:
- Add expense on 4 turns it, silently for 4 seconds, into “Added ₹649.00 for Netflix” / “Dated 20 Dec, under Subscriptions”, and then it goes.
- I've cancelled on 2 shows “Spotify marked cancelled” / “No more reminders for it” for 4 seconds.
- Remind me to cancel on 3 shows “Spendly will remind you to cancel Amazon Prime” / “On Thu, 31 Dec, the last day”.

On Sun 27 Dec, two more arrive, each replacing its plan's earlier one:
- “Last day to cancel Spotify” / “It renews tomorrow for ₹119.00”
- “Last day to cancel SonyLIV” / “The free trial ends tomorrow, then it's ₹399.00 a month”

## Files

- `app/src/main/kotlin/com/example/spendly/data/model/Subscription.kt`: New: the Subscription entity and the Cycle, PaidBy and SubscriptionStatus enums, stored by name, as set out in dataModel.
- `app/src/main/kotlin/com/example/spendly/data/db/SubscriptionDao.kt`: New:
- the all() Flow, allOnce, notCancelled, cancellingOrCancelled and byId
- upsert (REPLACE) and insertNew (IGNORE by uid)
- the guarded markRecorded, markNoticed, setStatus and setBankNotice
- delete and deleteAll
- `app/src/main/kotlin/com/example/spendly/data/db/SpendlyDatabase.kt`: entities gains Subscription; version 9; subscriptionDao(); an internal MIGRATION_8_9, added to addMigrations.
- `app/src/main/kotlin/com/example/spendly/data/db/Converters.kt`: Converters for Cycle, PaidBy and SubscriptionStatus, falling back to MONTHLY, OTHER and ACTIVE.
- `app/src/main/kotlin/com/example/spendly/data/db/TransactionDao.kt`: Adds between(from, to): the stored expenses in a date range, for matching.
- `app/src/main/kotlin/com/example/spendly/data/TransactionRepository.kt`: Adds storedBetween(from, to), a pass-through to the DAO.
- `app/src/main/kotlin/com/example/spendly/data/SubscriptionRepository.kt`: New:
- all(), and save(plan, dateTouched, today), which applies the lastRecorded and marker rules
- recordRenewal and skipRenewal inside database.withTransaction
- remindToCancel, keepIt, markCancelled and resubscribe
- delete, and restore for Undo
- onBankNotice(notice, text, today) and importPlans
- clearAll, which empties the table and the spendly_subscriptions prefs file, and lastCheck()
- `app/src/main/kotlin/com/example/spendly/data/Rates.kt`: RateSource.LATEST = "LATEST", commented as the latest rate on the phone when a renewal was added, never fetched.
- `app/src/main/kotlin/com/example/spendly/data/CsvBackup.kt`: The header gains kind, cycle, cycle_days, anchor, free_trial, paid_by, remind_days, sub_status, cancelled_on, last_recorded and uid, for 28 columns. Expense rows leave them blank.

A plan's row:
- kind 'subscription', with date and time blank, so Spendly 1.3 and older skip it
- amount, currency, category, item = the plan's name (guarded), and its own columns

write(transactions, subscriptions = emptyList()) keeps existing calls compiling.

Reading:
- readFile returns File(expenses, subscriptions, skipped).
- A plan row needs a name, an amount above 0 and below 1e12, a known currency and a valid anchor, plus 7–365 days for a custom cycle. Otherwise it's skipped and counted.
- An unknown cycle, paid_by or status falls back as the converters do.

rateSources gains LATEST. ImportResult gains subscriptions, and its message names them. Old files import exactly as before.
- `app/src/main/kotlin/com/example/spendly/subscriptions/Renewals.kt`: New, pure Kotlin with no Android imports:
- schedule: chargeOn, nextCharge, lastCharge, isOnTrial, deciding, cancelBy
- money: perMonth, summarize
- the cycle and schedule captions
- matching: namesMatch, likelyRecorded
- fromExpense, renewalExpense (LATEST), and attention, for the row and tile states
- `app/src/main/kotlin/com/example/spendly/subscriptions/Reminders.kt`: New, pure:
- dueNotice: windows, stages and markers
- isQuietHour
- the Home chips
- the exact text of every notification and confirmation
- `app/src/main/kotlin/com/example/spendly/subscriptions/SubscriptionReminderWorker.kt`: New:
- the CoroutineWorker: last_check, quiet hours, canPost, dueNotice, post, markNoticed, and removing stale add asks
- SubscriptionReminders.schedule(context, on), for the unique 6-hour periodic work
- `app/src/main/kotlin/com/example/spendly/subscriptions/SubscriptionNotifier.kt`: New:
- the subscription_reminders channel
- canPost: the permission, areNotificationsEnabled and the channel's importance
- posting with the tags subscription and subscription_add, with spendly://subscription/... PendingIntents
- EXTRA_SUBSCRIPTION_ID
- the 4-second confirmations, and cancelStale(plans)
- `app/src/main/kotlin/com/example/spendly/subscriptions/SubscriptionActionReceiver.kt`: New, not exported. Handles I've cancelled, Keep it, Remind me to cancel, Add expense and Skip with goAsync on Dispatchers.IO, then closes or replaces the notification. It logs class names only.
- `app/src/main/kotlin/com/example/spendly/sms/AutopayNotice.kt`: New, in the last step. A pure read(body) that returns the amount and currency of an AutoPay pre-debit notice, or null.
- `app/src/main/kotlin/com/example/spendly/sms/SmsParser.kt`: Visibility only: OTP_PATTERNS, UPCOMING_DEBIT, AMOUNT_PATTERN and BALANCE_BEFORE become internal, so AutopayNotice can reuse them. parse() and its decisions are untouched.
- `app/src/main/kotlin/com/example/spendly/sms/SmsReceiver.kt`: When parse() returns null, it tries AutopayNotice.read. On a notice, goAsync on IO runs subscriptions.onBankNotice and posts any alert. A failure there is logged by class name and doesn't set needsSmsRescan.
- `app/src/main/kotlin/com/example/spendly/ui/subscriptions/SubscriptionsScreen.kt`: New:
- the header with its + button
- the 'Reminders are off' or 'Reminders may be late' card
- the emerald summary tile, Next renewals and Cancelled
- the footnote and a local Undo pill
- SubscriptionRow, which Home's tile reuses
- `app/src/main/kotlin/com/example/spendly/ui/subscriptions/SubscriptionSheet.kt`: New ModalBottomSheet with four modes: new, from an expense, existing and cancelled. It has the quick picks, its own DatePickerDialog allowing today to two years ahead, the currency and category dropdowns, and the delete dialog.
- `app/src/main/kotlin/com/example/spendly/ui/SpendlyViewModel.kt`: - The constructor and provideFactory take the SubscriptionRepository.
- Flows: subscriptions, and subscriptionSummary = combine(subscriptions, transactions, fx, today) { summarize(...) }.
- Actions: saveSubscription, remindToCancel, keepIt, markCancelled, resubscribe, recordRenewal, skipRenewal, deleteSubscription, undoSubscription. No syncRates is needed after recordRenewal, since LATEST rows are never settled.
- clearAllData also clears subscriptions, and exportTo and importFrom carry plans.
- `app/src/main/kotlin/com/example/spendly/SpendlyApplication.kt`: val subscriptions by lazy { SubscriptionRepository(database, rates, this) }, plus appScope collectors that schedule or cancel the worker and remove stale notifications. It makes no SpendlyPreferences writes.
- `app/src/main/kotlin/com/example/spendly/MainActivity.kt`: The factory gets app.subscriptions. New openSubscriptionId state, read from EXTRA_SUBSCRIPTION_ID in onCreate and onNewIntent (ignored for Recents launches) and passed to MainNavigation.
- `app/src/main/kotlin/com/example/spendly/NavigationKeys.kt`: Adds SubscriptionsDestination(openId: Long = 0, addNew: Boolean = false).
- `app/src/main/kotlin/com/example/spendly/Navigation.kt`: - The fallback factory gets context.subscriptions.
- A new entry<SubscriptionsDestination>.
- Wiring for Home's tile and chips, the Settings row, and the Edit expense repeat button, with the sheet shown over Edit expense.
- One POST_NOTIFICATIONS RequestPermission launcher with a per-launch flag.
- Opening a plan from a notification.
- `app/src/main/kotlin/com/example/spendly/ui/home/HomeScreen.kt`: - New params: subscriptionSummary, onSubscriptionsClick, onSubscriptionClick, onAddSubscription.
- The Subscriptions tile after By category, in the current month only.
- rememberSoftRise(tiles = 5), with Recent expenses at rise[4].
- The subscription TileReminder chips, with the chips' Row changed to a FlowRow.
- `app/src/main/kotlin/com/example/spendly/ui/transaction/AddTransactionScreen.kt`: New params onTrack: (() -> Unit)? = null and tracked: Boolean = false. A 36dp repeat IconButton in the header, only when editing. The title gets maxLines = 1 with autoSize 20–26sp. MaxSqueeze and the one-screen fit are untouched.
- `app/src/main/kotlin/com/example/spendly/ui/settings/SettingsScreen.kt`: A Subscriptions SettingsRow in General, plus the new export, import and Delete all wording. New params: subscriptionCount, subscriptionsMonthly and onSubscriptionsClick.
- `app/src/main/AndroidManifest.xml`: Adds <receiver android:name=".subscriptions.SubscriptionActionReceiver" android:exported="false" />, and the POST_NOTIFICATIONS comment now covers SMS expense alerts and subscription reminders. No new permissions.
- `gradle/libs.versions.toml`: Adds work = "2.7.1" and androidx-work-runtime-ktx = { module = "androidx.work:work-runtime-ktx", version.ref = "work" }.
- `app/build.gradle.kts`: Adds implementation(libs.androidx.work.runtime.ktx) under a 'Subscription reminders' comment. At release, versionCode 5 and versionName 1.4.0. R8 and the signing config are unchanged.
- `app/schemas/com.example.spendly.data.db.SpendlyDatabase/9.json`: New. Generated by KSP on the first v9 build and committed. Its transactions table must match 8.json.
- `app/src/androidTest/kotlin/com/example/spendly/data/db/MigrationTest.kt`: Adds migrate8To9_keepsEveryExpenseAndAddsAnEmptySubscriptionsTable and migrate7To9_runsBothSteps.
- `app/src/androidTest/kotlin/com/example/spendly/data/db/SubscriptionDaoTest.kt`: New:
- two recordRenewal calls give one expense
- Found when a matching expense exists
- markRecorded never moves back
- insertNew skips a known uid
- deleteAll keeps the expenses
- `app/src/test/kotlin/com/example/spendly/subscriptions/RenewalsTest.kt`: New JUnit 4 tests: the schedules, captions, perMonth and summarize, namesMatch and likelyRecorded, fromExpense, and renewalExpense with LATEST.
- `app/src/test/kotlin/com/example/spendly/subscriptions/RemindersTest.kt`: New JUnit 4 tests: every window edge, the markers, the save and Keep it rules, quiet hours, the Home chips, and the exact notification text.
- `app/src/test/kotlin/com/example/spendly/sms/AutopayNoticeTest.kt`: New JUnit 4 tests: the notice formats, collect requests, 'mandate set up' and 'revoked' messages, OTPs, and the debit samples from SmsParserTest.
- `app/src/test/kotlin/com/example/spendly/data/CsvBackupTest.kt`: Adds:
- plans survive a write and read
- a plan row's date is blank
- an old 17-column file imports as before
- import dedupes by uid
- bad plan rows are counted as skipped
- LATEST survives a round trip
- the new message wording
- `app/src/test/kotlin/com/example/spendly/data/db/ConvertersTest.kt`: Known names and fallbacks for Cycle, PaidBy and SubscriptionStatus.
- `CLAUDE.md`: - The architecture tree gains the new files.
- The SpendlyDatabase line becomes 'transactions and, since v9, subscriptions; hand-written migrations', replacing 'pre-population'.
- A Subscriptions paragraph: the money rule, Paid by, exactly once, the reminders, and LATEST.
- The privacy POST_NOTIFICATIONS and WorkManager lines.
- WorkManager added to the stack.
- Home's five tiles.
- `README.md`: A short Subscriptions paragraph: track plans, add one from an expense in two taps, get reminders before trials end and renewals, and nothing is counted twice.

## Build steps

### Step 1

1. Data layer and migration.
- Add the Subscription entity and its enums, their converters, SubscriptionDao and TransactionDao.between.
- Bump SpendlyDatabase to v9 with an internal MIGRATION_8_9.
- Build once, copy createSql from the generated 9.json into the migration, and commit 9.json.

Files: `app/src/main/kotlin/com/example/spendly/data/model/Subscription.kt`, `app/src/main/kotlin/com/example/spendly/data/db/Converters.kt`, `app/src/main/kotlin/com/example/spendly/data/db/SubscriptionDao.kt`, `app/src/main/kotlin/com/example/spendly/data/db/TransactionDao.kt`, `app/src/main/kotlin/com/example/spendly/data/db/SpendlyDatabase.kt`, `app/schemas/com.example.spendly.data.db.SpendlyDatabase/9.json`, `app/src/androidTest/kotlin/com/example/spendly/data/db/MigrationTest.kt`, `app/src/androidTest/kotlin/com/example/spendly/data/db/SubscriptionDaoTest.kt`, `app/src/test/kotlin/com/example/spendly/data/db/ConvertersTest.kt`

Tests: - ConvertersTest: known names and the fallbacks (MONTHLY, OTHER, ACTIVE).
- connectedDebugAndroidTest:
  - migrate8To9_keepsEveryExpenseAndAddsAnEmptySubscriptionsTable
  - migrate7To9_runsBothSteps
  - SubscriptionDaoTest: markRecorded only moves forward; insertNew skips a known uid; deleteAll leaves expenses
- Diff 9.json against 8.json: only the subscriptions table and its index are new.

### Step 2

2. The pure rules.
- Renewals.kt: schedule, trials, cancel-by, monthly figures, captions, namesMatch, likelyRecorded, fromExpense, renewalExpense (LATEST), summarize, attention.
- Reminders.kt: dueNotice windows and markers, quiet hours, Home chips, and the exact notification text.

Files: `app/src/main/kotlin/com/example/spendly/subscriptions/Renewals.kt`, `app/src/main/kotlin/com/example/spendly/subscriptions/Reminders.kt`, `app/src/test/kotlin/com/example/spendly/subscriptions/RenewalsTest.kt`, `app/src/test/kotlin/com/example/spendly/subscriptions/RemindersTest.kt`

Tests: RenewalsTest:
- Schedules: 31 Jan monthly; 30 Nov every 3 months up to 29 Feb 2028; 29 Feb 2028 yearly; weekly; every 28 days.
- nextCharge on the renewal day, and after 400 days unused; lastCharge before the anchor.
- perMonth: 435, 125, 379 and 1,882; summarize on the example: ₹4,654, ₹55,846, 8 active.
- Captions, including ordinals and the 31st and 29 Feb wording.
- namesMatch: Netflix matches NETFLIX.COM; Amazon Prime doesn't match Amazon Pay; Gym doesn't match Gymkhana.
- likelyRecorded: the Other name rule, the UPI or bank amount rule, the ±3-day window.
- fromExpense, and renewalExpense with LATEST and time only for today.

RemindersTest:
- Every window edge, and that UPI or bank and Credit card plans never get an add ask.
- The marker stops repeats, and a phone off for days posts one notice.
- The save and Keep it rules.
- Quiet hours: 07:59, 08:00, 20:59, 21:00.
- The chips, and every notification string.

### Step 3

3. Repository, rates, CSV, view model and Delete all.
- Add SubscriptionRepository and RateSource.LATEST.
- CsvBackup carries plans.
- The view model gets its flows and actions, and clearAllData clears plans and their prefs file.

Files: `app/src/main/kotlin/com/example/spendly/data/SubscriptionRepository.kt`, `app/src/main/kotlin/com/example/spendly/data/TransactionRepository.kt`, `app/src/main/kotlin/com/example/spendly/data/Rates.kt`, `app/src/main/kotlin/com/example/spendly/data/CsvBackup.kt`, `app/src/main/kotlin/com/example/spendly/ui/SpendlyViewModel.kt`, `app/src/main/kotlin/com/example/spendly/SpendlyApplication.kt`, `app/src/test/kotlin/com/example/spendly/data/CsvBackupTest.kt`, `app/src/androidTest/kotlin/com/example/spendly/data/db/SubscriptionDaoTest.kt`

Tests: - CsvBackupTest:
  - plans round-trip
  - a plan row's date is blank
  - an old 17-column file imports exactly as before
  - import dedupes by uid
  - bad plan rows are counted as skipped
  - LATEST survives
  - the import and export wording
- SubscriptionDaoTest: recordRenewal twice gives one expense; Found when 'Netflix' sits 2 days off.
- All existing suites still pass.

### Step 4

4. Reminders.
- Declare WorkManager at 2.7.1.
- Add the worker, notifier and action receiver, and the manifest receiver.
- The application collectors schedule or cancel the work.
- Add the POST_NOTIFICATIONS ask on the first save, and open a plan from a notification tap.

Files: `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/main/kotlin/com/example/spendly/subscriptions/SubscriptionReminderWorker.kt`, `app/src/main/kotlin/com/example/spendly/subscriptions/SubscriptionNotifier.kt`, `app/src/main/kotlin/com/example/spendly/subscriptions/SubscriptionActionReceiver.kt`, `app/src/main/AndroidManifest.xml`, `app/src/main/kotlin/com/example/spendly/SpendlyApplication.kt`, `app/src/main/kotlin/com/example/spendly/MainActivity.kt`, `app/src/main/kotlin/com/example/spendly/Navigation.kt`

Tests: - ./gradlew :app:dependencies --configuration releaseRuntimeClasspath | grep androidx.work shows 2.7.1 only.
- RemindersTest covers which notice each run posts.
- On the emulator:
  - Find the job with adb shell dumpsys jobscheduler (or the WorkManager diagnostics broadcast), then force a run with adb shell cmd jobscheduler run -f com.example.spendly <jobId>.
  - adb shell dumpsys deviceidle force-idle, then a forced run.
  - adb reboot, and check the job is back.
  - Deny notifications on API 33+, and see the card and the in-app reminders.
  - Tap each button from the shade.
  - Delete all with notifications posted removes them and cancels the work.
  - Switch the time zone to Asia/Dubai.

### Step 5

5. Screens.
- Add the Subscriptions screen and sheet.
- Home gets its tile and chips, a FlowRow, and soft rise for 5 tiles.
- Add the Edit expense repeat button, with its title kept to one line.
- Add the Settings row and wording, and the navigation key and entry.

Files: `app/src/main/kotlin/com/example/spendly/ui/subscriptions/SubscriptionsScreen.kt`, `app/src/main/kotlin/com/example/spendly/ui/subscriptions/SubscriptionSheet.kt`, `app/src/main/kotlin/com/example/spendly/ui/home/HomeScreen.kt`, `app/src/main/kotlin/com/example/spendly/ui/transaction/AddTransactionScreen.kt`, `app/src/main/kotlin/com/example/spendly/ui/settings/SettingsScreen.kt`, `app/src/main/kotlin/com/example/spendly/NavigationKeys.kt`, `app/src/main/kotlin/com/example/spendly/Navigation.kt`

Tests: - The logic behind every caption and figure is already unit-tested in step 2. ContrastTest and the other suites still pass.
- On the emulator:
  - the example data renders as described
  - font scale 1.3: chips wrap, the Edit title stays on one line, the sheet scrolls, and Save sits above the keyboard
  - a short screen: Add and Edit expense still fit without scrolling
  - light and Black themes
  - TalkBack reads the summary, the rows and the 'Add expense' action

### Step 6

6. Bank AutoPay notice alerts.
- AutopayNotice.read, with SmsParser's patterns made internal.
- The SmsReceiver hook runs only when parse() returns null.
- onBankNotice sets bankNoticeOn and posts alerts 7 and 8.
- Rows, the sheet and the Home chip mirror it for 3 days.

Files: `app/src/main/kotlin/com/example/spendly/sms/AutopayNotice.kt`, `app/src/main/kotlin/com/example/spendly/sms/SmsParser.kt`, `app/src/main/kotlin/com/example/spendly/sms/SmsReceiver.kt`, `app/src/main/kotlin/com/example/spendly/data/SubscriptionRepository.kt`, `app/src/main/kotlin/com/example/spendly/subscriptions/SubscriptionNotifier.kt`, `app/src/main/kotlin/com/example/spendly/subscriptions/Reminders.kt`, `app/src/test/kotlin/com/example/spendly/sms/AutopayNoticeTest.kt`

Tests: AutopayNoticeTest:
- Notices with an amount:
  - 'Dear Customer, Rs 199.00 will be debited from your A/c XX1234 on 15-12-26 towards Netflix AutoPay mandate.'
  - 'Upcoming debit of Rs 199 towards Spotify via UPI AutoPay on 26-12-2026. -HDFC Bank'
  - 'Your e-mandate payment of INR 1,499.00 for AMAZON PRIME will be processed on 01-01-2027'
- null for the UBER collect request, 'mandate set up', 'mandate revoked', OTPs, and every debit sample in SmsParserTest.
- Matching: a cancelled plan alerts within 62 days, not after.
- SmsParserTest's 36 cases still pass unchanged.
- On the emulator: adb emu sms send VM-HDFCBK with a pre-debit notice raises the alert for a plan marked to cancel, and nothing for an active one.

### Step 7

7. Docs, version and release.
- Update CLAUDE.md and the README, and bump to versionCode 5 / 1.4.0.
- Run the full test suites, then on the phone: export a CSV, install over 1.3.0, and run the phone checks.

Files: `CLAUDE.md`, `README.md`, `app/build.gradle.kts`

Tests: - ./gradlew testDebugUnitTest
- ./gradlew connectedDebugAndroidTest
- ./gradlew assembleRelease
- Then the real-phone checks in the test plan.

## Test plan

- Unit, schedule (RenewalsTest): 31 Jan 2027 monthly gives 28 Feb, 31 Mar, 30 Apr, 31 May. 30 Nov 2026 every 3 months gives 28 Feb 2027, 30 May, 30 Aug, 30 Nov, 29 Feb 2028. 29 Feb 2028 yearly gives 28 Feb 2029, 2030 and 2031, then 29 Feb 2032. Weekly from Wed 20 Jan, and every 28 days.
- Unit: nextCharge on the renewal day returns that day. After 400 days unused it returns the right date without counting from the anchor. Before the anchor it returns the anchor. lastCharge is null before the anchor. isOnTrial is true only before the anchor. cancelBy is D − 1.
- Unit, money: ₹100 weekly → ₹435; ₹1,499 yearly → ₹125; ₹349 every 28 days → ₹379; USD 20 at 94.1106 → ₹1,882. summarize on the example plans gives ₹4,654 a month, ₹55,846 a year, 8 active, one USD line and one trial line. The trial and the cancelled plan are left out; Spotify, marked to cancel, is counted.
- Unit, captions:
- 'Then every month on the 20th'
- the 31st and 29 Feb wording
- 'Then every Wednesday'
- ordinals 1st, 2nd, 3rd, 4th, 11th, 12th, 13th, 21st, 22nd, 23rd, 31st
- 'Renews today', 'Renews tomorrow', 'Renews in N days · d MMM' under 14 days, 'Renews d MMM', and the year added beyond 180 days
- Unit, matching: Netflix matches NETFLIX.COM and spotify@hdfcbank's 'spotify' matches Spotify. Jio Hotstar matches JIOHOTSTAR. Amazon Prime doesn't match Amazon Pay or an Amazon order, Google One doesn't match Google Play, and Gym doesn't match Gymkhana. Two-letter names never match.
- Unit, likelyRecorded: an Other plan needs the name, so a ₹649 grocery bill doesn't hide Netflix. A UPI or bank plan matches the exact amount within ±3 days but not at 4, and matches an Unknown Merchant SMS at half to double the amount. A different currency never matches.
- Unit, renewalExpense: an INR plan gets no rate and NONE. A USD plan in an INR display gets rate 94.1106, rateCurrency INR and rateSource LATEST. Time is set only when the charge is today. Item is the name, merchant is blank, the category is the plan's, the source MANUAL and the status CONFIRMED.
- Unit, fromExpense: an SMS expense gives UPI or bank, with the name from the payee. A typed expense gives the name from its item and leaves Paid by unset. 'Unknown Merchant' never becomes the name. The anchor is the expense date, 'Renews on' is one cycle later, and lastRecorded covers the expense.
- Unit, dueNotice (RemindersTest):
- Heads-up at 7 days: posts at D−7, not at D−8, and not on D.
- Trial with a 3-day reminder: first reminder at D−3 and D−2, last call at D−1, and on D only if not already posted.
- Add ask from D to D+7, or D+1 to D+7 for a deciding charge.
- UPI or bank and Credit card plans get no add ask, and cancelled plans get nothing.
- The marker stops repeats, and a phone off from D−5 to D posts one notice.
- A first reminder due at save is pre-marked, but a last call isn't. Keep it suppresses the last call. A schedule change resets the marker.
- Quiet hours: 07:59 quiet, 08:00 not, 20:59 not, 21:00 quiet.
- Unit, copy: the exact strings of all eight notification kinds and the four confirmations with the example data, and the Home chips ('Cancel Spotify by 27 Dec', 'SonyLIV trial ends 28 Dec', '2 to cancel soon', and 'Zee5 AutoPay is still on', gone after 3 days).
- Unit, AutopayNoticeTest:
- Three notice formats give an amount.
- The collect request, 'mandate set up', 'mandate revoked' and OTPs give null.
- Every debit sample in SmsParserTest gives null.
- A plan cancelled more than 62 days ago isn't alerted.
- Unit, CSV and converters:
- Plans round-trip; a plan row's date is blank; an old 17-column file imports as before.
- Import dedupes by uid, counts bad plan rows as skipped, and keeps LATEST.
- The wording 'Exported 412 expenses and 10 subscriptions' and 'Imported 12 expenses · 10 subscriptions'.
- Converter fallbacks MONTHLY, OTHER and ACTIVE.
- Unit, existing suites: all 36 SmsParserTest cases and every other existing JVM test pass unchanged.
- Migration (connectedDebugAndroidTest):
- migrate8To9: both expense rows unchanged column for column, an empty subscriptions table, a duplicate uid rejected, and the smsKey index still enforced.
- migrate7To9 runs both steps, and ids 1, 3, 4 and 5 survive.
- Instrumented SubscriptionDaoTest:
- two recordRenewal calls give one expense
- Found when a 'Netflix' expense is 2 days off
- markRecorded never moves back
- insertNew skips a known uid
- deleteAll keeps the expenses
- Emulator: the dependency report shows androidx.work 2.7.1 only. Find the job (adb shell dumpsys jobscheduler, or the WorkManager diagnostics broadcast), then force runs with adb shell cmd jobscheduler run -f com.example.spendly <jobId>. Also: adb shell dumpsys deviceidle force-idle; adb reboot; a time zone change to Asia/Dubai; notifications denied on API 33+; every button from the shade; Delete all with notifications posted; adb emu sms send for a pre-debit notice and an AutoPay debit; font scale 1.3; light and Black themes; TalkBack.
- Only a real phone can confirm:
- installing 1.4.0 over 1.3.0 with real data, after exporting a CSV, keeps every expense
- reminders arrive over several days of normal use under One UI's battery settings, and the 'Reminders may be late' card appears after a long sleep
- the lock screen shows only 'Subscription reminder', and the buttons work from the shade
- a real UPI AutoPay renewal lands as an expense, so 'No bank SMS seen' never shows
- a real bank pre-debit notice for a plan marked to cancel raises the alert; if not, note the bank's wording for the parser
- all five widgets behave as before

## Risks

- A migration whose SQL differs from Room's schema crashes the app on open for the existing install, because there's no destructive fallback, on purpose. Copy the createSql from 9.json, run migrate8To9 and migrate7To9 on the emulator, and export a CSV on the phone before installing over 1.3.0.
- WorkManager stays at 2.7.1, from 2021. It already runs the widgets on this phone, but a later Glance upgrade will raise it, so reminders and widgets need retesting then. Never use expedited or foreground work with this version.
- One UI's battery management can hold back or stop the periodic job ('Put unused apps to sleep', 'Deep sleeping apps'). Day-wide windows, the in-app chip and rows, and the 'Reminders may be late' card soften this. If reminders arrive late, set Spendly's battery to Unrestricted, which the SMS receiver benefits from too.
- With notifications denied, or the channel turned off, reminders exist only in the app. The 'Reminders are off' card says so. After two refusals, Android only lets the phone's settings turn them back on.
- Choosing the wrong Paid by miscounts, and nothing can detect it.
- Other on a credit-card plan whose bill is recorded counts it twice if you tap Add.
- Credit card on a plan whose bill isn't recorded leaves it uncounted.
- UPI or bank on a card plan never asks at all.
That's why the choice is required, explained under the pills, and filled in only from an SMS expense. The open question below settles the credit card case.
- A UPI or bank renewal added by hand from the sheet would count twice if its SMS were imported later, for example by 'Scan past SMS'. It's kept rare: the add is only in the sheet, only 2 days after the charge, and only when nothing likely was found.
- Matching only reads, but it still has effects. A false positive (another expense with the plan's name within 3 days) hides an add ask, and that charge goes unrecorded. A false negative (the typed expense named differently, such as 'YouTube' for YouTube Premium) shows an Add that the guard can't catch. JVM tests pin the rules down.
- Bank notice wording varies by bank. Formats Spendly doesn't know are missed quietly, and the date-based reminders still run. A forged SMS from a bank-like sender could at most post an alert.
- A plan billed on the 29th to 31st but entered with a short month's date (28 Feb) is anchored on the 28th. The caption 'Then every month on the 28th' shows it, and picking 31 Mar instead fixes it.
- Plans that need more than a day's notice to cancel aren't modelled: 'Cancel by' is always the day before. Such plans should use 'Remind me before it renews' at 7 days.
- A USD plan's monthly figure moves with the phone's latest rates, or the bundled table when offline. Its renewal expense uses the latest rate (LATEST), not that day's rate or the card's markup. Edit it to INR for the exact figure.
- Home gets longer. A fifth tile pushes Recent expenses down, the chips must wrap, and rememberSoftRise must count 5. Check at font scale 1.3 and on a short phone.
- Edit expense's header gains a third 36dp icon. The title is kept to one line with autoSize so it can't wrap; check it at 1.3x.
- The sheet is long: name, quick picks, price, cycle, date, trial, Paid by, reminder and category. It needs verticalScroll and imePadding so Save stays reachable above the keyboard.
- Delete all must clear the table and the spendly_subscriptions file. The collector then cancels the job and removes posted notifications. A notification button tapped after a wipe finds no plan and only closes itself.
- Spendly 1.3 reading a new CSV says 'skipped N rows it couldn't read' for the plan rows. That's expected and harmless.
- A plan cancelled with the provider but not in Spendly keeps prompting. Every prompt needs a tap, so nothing is recorded by itself, and 'I've cancelled' is on every cancel reminder.
- The SMS receiver does a little more work for messages from bank senders that parse() turns down: a bounded regex on the main thread, as parse already does, and one small query on IO.

## Left out

- Recording renewal expenses by themselves on the charge date (B's rule for debit cards and cash). It could record a charge that was cancelled, failed or changed price, and it would count before anyone checked it. Adding stays one tap.
- Finding subscriptions from payment history (the same payee and amount about a month apart). That's guessing; a later version could show it as a dismissible suggestion.
- Linking expenses to plans (transactions.subscriptionId and billedFor). Exactly-once doesn't need it, and without it v9 touches no expense row. Per-plan payment history (₹7,788 paid this year) waits for it.
- Using bank notices to move a plan's date or price, creating plans from 'mandate set up' SMS, or marking plans cancelled from 'revoked' SMS.
- Price-rise alerts.
- A monthly 'review your subscriptions' notification.
- Notice periods (cancel 30 days before), choosing a reminder time of day, and exact alarms.
- Renewal marks on Calendar, a subscriptions trend in Insights, a subscriptions widget, and a marker on Activity rows.
- Sharing a plan's cost with family.
- Usage tracking (not opened in 30 days), which would need usage access.
- Links to each provider's cancel page.
- Sample plans in 'Load sample data', and a setting to hide the Home tile.
- Fixing SmsParser's category gaps (JioHotstar, YouTube, Google Play, Apple, ChatGPT), and reading 'towards NAME' as the payee of AutoPay debits. Both are worth doing, as their own tested change.
- Half-yearly and every-N-months cycles. Custom 'every N days' approximates them.

## Ideas rejected

- **B: finding subscriptions from payment history (SubscriptionFinder)** It's guessing. Executed AutoPay debits arrive as Unknown Merchant with the name cut off the snippet, so the most common case is invisible to it. Rent, EMIs and SIPs would be suggested, and dismissals aren't in the CSV. Opening an expense and tapping the repeat button covers the same need with no guessing.
- **B: linking expenses to plans with transactions.subscriptionId and billedFor, under a unique index** It changes the table every expense lives in. insertTransaction is REPLACE, used by both Undo and Add expense, so a clash on that index would silently delete whichever expense holds that renewal. A wrong link renames and recategorises an SMS row, and there's no way to unlink it. Exactly-once already works without it.
- **B: Spendly recording debit-card or cash renewals itself, the day after they fall due** It would record charges that were cancelled with the provider, failed or changed price. Every total sums every row, including ones still to review, so these would count before anyone checked them. It also needs the machinery that replaces a recorded renewal with the real charge. A one-tap Add on the notification is safer.
- **B: notices that move a plan's date and price, create suggested plans from 'mandate set up' SMS, or mark plans cancelled from 'revoked' SMS** Bank wording varies and a trusted sender ID can be imitated, so fuzzy parsing would be changing data. Only the read-only alert for plans being cancelled is kept.
- **B: re-anchoring the schedule from observed charges, with a stored nextCharge pointer** It's a complex rule with extra state that can drift. Counting every date from the anchor, plus lastRecorded, is enough.
- **B: price-rise notifications** They need linked charges or amounts parsed from notices, both cut above.
- **B: a daily one-time job at 09:00 that re-enqueues itself with APPEND_OR_REPLACE** It's a chain that reschedules itself. Periodic 6-hour work with quiet hours is one request WorkManager manages on its own, and it gives four chances a day instead of one.
- **B: a subscription detail screen with a list of charges** The charges list needs links. The sheet covers editing and status.
- **A: declaring WorkManager 2.10.x** It moves the runtime the five widgets run on, for no gain. 2.7.1 already runs on the phone.
- **A: saving renewal expenses as ESTIMATED** settleRates would then call Rates.onDate with the plan's currency and charge date. LATEST keeps the request off.
- **A: a single Card option that always asks to add each renewal** It double counts credit cards whose bill payment from the bank is already an expense. Credit card and Other are split instead.
- **A: matching on the plan's first word of 4 or more letters** 'Amazon Prime' would match any Amazon order and 'Google One' any Google Play charge, silently hiding add asks. Whole-word matching replaces it.
- **A: one notification id for both reminders and add asks** A heads-up for the next charge would replace a pending add ask. Add asks get their own tag.
- **A: marking every notice that's due as seen when a plan is saved** A trial saved the day before it ends would never get its last call. Only a due first reminder is marked.
- **A: choosing Card for a typed expense in the 'from an expense' sheet** Paid by decides how the renewal is counted, so it shouldn't be guessed.
- **A: showing the Home tile on every month** It's about what's coming, so it shows only in the current month, like the pace mark.
- **Both: a monthly 'review your subscriptions' notification, or counting plans in Spent or the budget** The notification would be noise. Counting plans would double count against the expenses that renewals become.

## Open question

- When you pay a credit card bill from your bank account, does that payment stay in Spendly as an expense? It comes in from the bank SMS, for example as 'Cred Club' or as an 'Unknown Merchant' to check. This design assumes it stays. In that case a plan paid by credit card (say ChatGPT Plus at $20, or Google One) adds nothing, because the bill already counts it. If you delete those bill payments and add your card spends one by one instead, card plans should ask you to add each renewal. You'd do that by choosing 'Other' for them, or the Credit card choice can be changed to ask.

## Effort

About 7 working days for one developer, in this order, each step with a check:
1. Model, converters, DAOs, MIGRATION_8_9, 9.json, and the migration and DAO tests (1 day).
   Check: connectedDebugAndroidTest passes, and 9.json differs from 8.json only by the new table and its index.
2. Renewals.kt and Reminders.kt, with RenewalsTest and RemindersTest (1.5 days).
   Check: testDebugUnitTest passes, including the 29th to 31st, 29 Feb, missed dates and every window edge. The 36 SmsParserTest cases pass untouched.
3. Repository, LATEST, view model, CSV and Delete all (0.5 day).
   Check: the CsvBackupTest round trip passes, and an old 1.3.0 export imports unchanged.
4. Worker, notifier, action receiver, manifest, permission flow, and WorkManager 2.7.1 declared (1 day).
   Check on the emulator: the dependency still resolves to androidx.work 2.7.1; then forced runs, Doze, a reboot, denied permission, each button, and Delete all with notifications posted.
5. The Subscriptions screen and sheet, Home's tile and chips, the Edit expense button, the Settings row, and the Navigation and MainActivity wiring (2 days).
6. AutoPay notice alerts, with AutopayNoticeTest (0.5 day).
   Check: adb emu sms send cases on the emulator.
7. On the phone (0.5 day):
   - export a CSV, then install over 1.3.0 with real data
   - all five widgets
   - One UI battery settings
   - font scale 1.3 and a short screen
   - light and Black themes
   Then update CLAUDE.md and the README, bump to versionCode 5 / 1.4.0, and build the release APK.

