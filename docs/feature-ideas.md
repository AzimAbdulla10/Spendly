# Feature ideas from six open-source expense trackers

Compiled on 25 Dec 2026 from [Expenso](https://github.com/Spikeysanju/Expenso), [MyExpenses](https://github.com/mtotschnig/MyExpenses), [jakubgarfield/expenses](https://github.com/jakubgarfield/expenses), [ExpenseOwl](https://github.com/Tanq16/ExpenseOwl), [Dime](https://github.com/rafsoh/dimeApp) and [ezBookkeeping](https://github.com/mayswind/ezbookkeeping). Each idea was checked against Spendly's code, so nothing listed as missing is something Spendly already does. None of the six tracks subscriptions or reminds you to cancel them; that feature has its own design in [subscriptions-design.md](subscriptions-design.md).

## Recommended, in order

1. **Automatic daily backups to a folder you pick** (Dime, MyExpenses, ExpenseOwl). Months of SMS history live in one file on one phone, and the only copy is a CSV you have to remember to export. Restoring already works through Import.
2. **Mark a debit as not spending: card bill, transfer to your own account, ATM cash** (MyExpenses, Dime, ezBookkeeping). These bank debits are saved as spending today, which can count card spending twice and drops big lumps into one month.
3. **Month-end forecast and a daily allowance** (Dime, MyExpenses, ezBookkeeping). One line under the budget bar, e.g. "On track for ₹58,400 by 31 Dec · ₹1,240 a day left", from figures Home already has.
4. **Notes you can type and read on an expense** (all six). The column, CSV support and SMS snippets already exist; only the screen is missing.
5. **App lock with fingerprint or the phone's PIN** (Dime, MyExpenses, ezBookkeeping). Payees and amounts from SMS are personal; the phone's own lock means no new password.
6. **Fix a payee everywhere: "Also move the 12 earlier Swiggy expenses to Dining?"** (ezBookkeeping, MyExpenses, ExpenseOwl). Changing a category today only teaches future SMS; past expenses stay as they were.
7. **Who owes you, by name, with a message to send them** (MyExpenses, Expenso, Dime). Turns "₹1,100 owed to you" into who owes what, and a share-sheet reminder.
8. **More built-in categories: Rent, EMIs, Insurance, Family** (all six). Large fixed costs land in Other today and can lead the month in Home's ring.

Quick wins too: the installed version in Settings (Expenso), the bank balance read from the latest SMS (ezBookkeeping), app shortcuts and a Quick Settings tile (MyExpenses, Dime), and a year view in Insights (ExpenseOwl, Dime, MyExpenses, ezBookkeeping).

## Gaps found in the first five

### Automatic backups to a folder you choose

Every day, Spendly writes a copy of all expenses, plus the settings that shape them, without being asked, and keeps the last two weeks of copies. A reset, a lost phone or a failed APK install then doesn't lose the history. Seen in: Dime, MyExpenses, ExpenseOwl.

- Fit: strong · effort: medium
- How they do it: Dime backs up on the device once a day (whenever the newest copy is over 20 hours old) and keeps 14 copies. It has a Back Up Now button, a restore that only adds what's missing, and it offers a restore when the transaction count drops below a backup's. MyExpenses runs a daily WorkManager job at a chosen time, only when data has changed. It writes to a folder you pick, can encrypt with a passphrase, and keeps the newest N files. ExpenseOwl's ZIP backup holds settings, rules and receipts as well as entries, and its restore checks every file before replacing anything.
- Spendly today: Partly there. Paths are under app/src/main/kotlin/com/example/spendly/ unless they start with app/ or docs/. Settings > Data writes a CSV only when you tap Export (data/CsvBackup.kt, through the CreateDocument launcher in SettingsScreen). app/src/main/AndroidManifest.xml sets allowBackup to false, and data_extraction_rules excludes everything, so Android keeps no copy. The CSV leaves out settings that took time to build: the monthly budget, the category learned for each payee (merchant_category_ keys) and trusted SMS senders (SpendlyPreferences). Restoring is already handled: Import adds only expenses that aren't there yet (CsvBackup.newOnes). Spendly's own code schedules nothing, although WorkManager already ships inside the APK through Glance (androidx.glance.session.SessionWorker).
- Value: High. Spendly fills itself from bank SMS, so months of history build up with no effort, and all of it sits in one Room file on one phone. Release APKs are signed with the laptop's debug key. If that key is ever regenerated, the next APK won't install over the old one, and uninstalling wipes every expense.
- Risks: Use the system folder picker with a persistable permission, so no storage permission is needed. If the user picks a cloud-synced folder, the file leaves the phone by their choice; the screen should say so. Backups carry the SMS snippets kept in notes (docs/ecc-review.md flagged the same thing for exports). Samsung's battery saving can delay a daily job, so show when the last backup ran. An optional passphrase means writing encryption code carefully.

### Mark a debit as not spending (card bill, transfer to your own account, ATM cash)

A way to keep a bank debit on record without counting it, for money that only moved: paying the credit card bill, sending money to your own savings account or wallet, or withdrawing cash that you then log as you spend it. Seen in: MyExpenses, Dime.

- Fit: strong · effort: small
- How they do it: Both treat this as a transfer between accounts. MyExpenses links two rows (transfer_peer), can turn an ordinary transaction into a transfer, has a default transfer category, and leaves transfers out of spending. Dime records a transfer as an expense in one account and income in another, linked by a shared transferID, and leaves it out of both spending and income totals.
- Spendly today: Missing. SmsParser records any debit that names an account and contains a debit word. 'withdrawn', 'sent to' and 'sent rs' are all debit words, so ATM withdrawals, CRED or card-bill payments and transfers to your own accounts are saved as spending: confirmed, or left for review when the payee isn't clear. No case in SmsParserTest covers them. There are two ways out today, and neither fits. Deleting the row loses the record (the SMS is then dismissed from future scans). 'Already paid back' counts nothing, but the row is labelled and filtered as paid back (Sharing in data/model/Transaction.kt).
- Value: Medium to high. If card purchases are typed in by hand, the card bill paid from the bank counts the same money again. Even if they aren't, the bill lands as one large expense in the month it is paid, which skews the budget bar and the category ring.
- Risks: It needs a stored flag, like paidBack in DB v5: a DB v9 migration, the exported schema and a MigrationTest. Every 'spend > 0' count must respect the flag. Remembering it per payee, the way learnCategory does, must not swallow real spending at that payee. If card purchases aren't logged at all, marking the bill as not spending removes that money from the totals, so the option should say what it does.

### Notes you can type and read on each expense

A line of free text on each expense for the why or the who, such as who was at dinner or what a warranty covers. Seen in: Expenso, ExpenseOwl, MyExpenses, Dime.

- Fit: strong · effort: small
- How they do it: Expenso has a note of up to 240 characters over three lines, shown on the details page, included in shares and exported. ExpenseOwl shows a preview of the note on list rows and searches it. MyExpenses indexes notes for full-text search. Dime's note is optional (up to 50 characters), and a row without one shows its category name.
- Spendly today: Stored but hidden. Transaction.notes exists, CsvBackup exports and imports it, and SmsParser fills it with 'From SMS: ' plus the first 60 characters of the message. AddTransactionScreen has no note field, the edit save in Navigation.kt never passes one, TransactionItem doesn't show it, and the search in ActivityScreen skips it.
- Value: Medium. Notes make old expenses understandable months later and give split and owed expenses their context. No database change is needed.
- Risks: Add expense must fit on one screen without scrolling (the squeeze, up to MaxSqueeze), so the note probably belongs in a chip that opens a sheet, as 'Who is this for' does. SMS rows would show the raw snippet as their note. Either show the snippet as a separate read-only 'From the SMS' line, or stop storing it, which also keeps it out of exports.

### App lock with fingerprint or the phone's PIN

Spendly asks for your fingerprint, face or screen lock when it opens, or when it comes back after a while, so someone holding your unlocked phone can't read your spending. Seen in: Dime, MyExpenses.

- Fit: strong · effort: medium
- How they do it: Dime uses Face ID, Touch ID or the passcode, with a grace period of immediately, 1, 5 or 15 minutes. Links opened while it is locked wait until it is unlocked, and an option hides widget amounts. MyExpenses offers its own password or the device lock after an idle delay. It can block screenshots (FLAG_SECURE) and has separate switches for whether widgets and shortcuts work while locked. Expenso's open issues ask for a biometric lock too.
- Spendly today: Missing. app/build.gradle.kts has no androidx.biometric dependency, and MainActivity has no lock or FLAG_SECURE: it opens straight into MainNavigation. Two related protections exist: widget amounts can be hidden (SpendlyPreferences.widgetHideAmounts), and SMS notifications show a generic version on the lock screen (SmsNotifier, VISIBILITY_PRIVATE).
- Value: Medium to high. Payees, amounts and SMS snippets are personal, and a finance app is one of the first things people expect to be able to lock.
- Risks: androidx.biometric's BiometricPrompt needs a FragmentActivity, and MainActivity is a ComponentActivity. FragmentActivity extends ComponentActivity, so the change is small. Allow the phone's PIN as a fallback, so a changed fingerprint can't lock the user out. Taps from notifications and widgets (openTransactionId, widgetTarget) must wait until the app is unlocked, and the launch fade and LaunchGate must still run afterwards.

### Who owes you, by name, with a message to send them

A name on owed and split expenses, a total for each person (for example 'Rahul owes ₹1,200 from 3 expenses'), and a share button that sends them a short summary through any messaging app. Seen in: MyExpenses, Expenso, Dime.

- Fit: strong · effort: medium
- How they do it: MyExpenses keeps a debt for each person, with instalments and a running balance. A debt can be closed or reopened, and its statement can be shared as text or as an HTML table, or printed to PDF. Expenso shares one entry as text through the system share sheet, or as a picture of its details card with the app's name stamped on it. Dime saves a day's list as an image.
- Spendly today: Partly there. Sharing in data/model/Transaction.kt records split bills (myShare), owed and paid back. Activity has an Owed filter with a Paid pill on each row, and Home shows '₹X owed to you'. Nothing records who owes the money; a name can only go in the item text. There is no share action anywhere in the app (no ACTION_SEND).
- Value: Medium to high. 'Split the bill' and 'They'll pay me back' are features Spendly already has. A name turns a total into something you can act on, and a ready-made message saves typing the reminder.
- Risks: It needs a new nullable column: a DB v9 migration, the exported schema and a CSV column. Names are personal data but stay on the phone, and a share goes only where the user sends it. The number of people in a split isn't stored, so the message should state the share as saved rather than work it out again. A picture version needs a cache file and a FileProvider. Expenso saves to the gallery through MediaStore and asks for a storage permission, which appears to fail on Android 10 and later.

### More built-in categories (rent, EMIs, insurance and others), and later your own

Categories for the large fixed costs that have nowhere to go today, and eventually the ability to add or rename categories yourself. Seen in: jakubgarfield/expenses, ExpenseOwl, MyExpenses, Dime, Expenso.

- Fit: strong · effort: medium
- How they do it: Expenso's ten fixed tags include Housing, Insurance and Saving & Debts; custom labels are an open request. jakubgarfield/expenses reads its categories from a list in the spreadsheet. ExpenseOwl creates a category straight from the picker ('Add Pets'), renames and merges categories across every entry, and gives each one a colour by hashing its name. MyExpenses has a category tree with icons, colours and merging. Dime offers starter sets with an emoji and a colour for each, and asks where a deleted category's expenses should go.
- Spendly today: Fixed. Category in data/model/Transaction.kt is an enum of ten values stored by name: Food, Groceries, Transport, Shopping, Entertainment, Utilities, Health, Subscriptions, Travel and Other. Icons are in ui/theme/SpendlyIcons.kt, colours in ui/components/CategoryColors.kt, SMS keywords in SmsParser, and AddTransactionScreen shows them five to a row. Rent, loan EMIs, insurance, education and personal care end up in Other or Utilities.
- Value: Medium. Rent is often the largest monthly payment, and today it lands in Other, which can then 'lead' the month in Home's ring. The separate bills and subscriptions work will also need somewhere to file rent, EMIs and insurance.
- Risks: Adding enum values needs no migration; only renaming or removing one does. If an older APK is installed again, it reads an unknown name as Other (Converters.fromCategory). A third row of tiles must still fit Add expense on one screen; a 'More' tile is the alternative. Each new category needs a vector icon, its own hue and SMS keywords that don't misfire (rent, emi, lic, insurance, school, salon). Fully custom categories are a large job: a new table and migration, plus every place Category is used, the CSV, learned payee keys and the widget shortcuts.

### Daily allowance and a month-end forecast

Two lines under the budget bar: how much is left to spend per day for the rest of the month, and where the month is heading at the current pace. Seen in: Dime, MyExpenses.

- Fit: strong · effort: small
- How they do it: Dime's budget tiles say how much you can spend a day for the N days left. Its forecast takes what has been spent so far and adds the daily pace of non-recurring spending times the days left. It appears only once there are at least 3 expenses and more than 2 days have passed. MyExpenses' budget widget shows the budget per day, spent per day so far and what's available per remaining day. Its bar turns yellow when spending is ahead of the time elapsed and red when over.
- Spendly today: Partly there. BudgetBar in HomeScreen.kt shows '₹X left of ₹Y', a 'Day N' pace mark and '₹Z over/under pace', but no figure per day and no forecast. The Today widget measures today against the month's own average (WidgetData: monthTotal / today.dayOfMonth), not against the budget.
- Value: Medium. 'You can spend ₹1,240 a day for the 6 days left' is easier to act on than a gap from the pace.
- Risks: One large payment early in the month, such as rent, inflates a straight-line forecast, so use the median day or leave out the largest expenses. Hide both lines in the first few days of the month, and keep the tile from getting crowded. A forecast that counts expected subscription charges should wait for that design.

### Version and install date in Settings

One muted line at the foot of Settings, for example 'Spendly 1.3.0 · installed 22 Dec'. Seen in: Expenso.

- Fit: strong · effort: small
- How they do it: Expenso's About page shows 'v1.0.0-alpha01 (1)' from BuildConfig, with a licence line and a link to the repository.
- Spendly today: Missing. app/build.gradle.kts sets versionName 1.3.0 and versionCode 4, but buildConfig is false and no screen shows the version.
- Value: Medium for a sideloaded app. It is the only way to tell, on the phone itself, which APK is installed and when it arrived.
- Risks: Hardly any. Read the version name and last update time from PackageManager, so BuildConfig can stay off. The line is only as useful as versionName is kept up to date.

### Budgets per category, with optional rollover

A monthly limit for chosen categories (for example Dining ₹6,000 and Shopping ₹5,000), each with its own bar, and optionally carrying what's left, or what was overspent, into the next month. Seen in: MyExpenses, Dime.

- Fit: strong · effort: medium
- How they do it: MyExpenses splits a budget across categories and checks the parts against the total. It shows budgeted, spent and remaining for each category, can carry leftovers over for the total or for each category, and draws a small donut in each month's header. Dime has one overall budget plus one per category, each with a reset day. It marks a budget as near its limit from 80%, draws a pace tick, and words the state plainly ('₹X over, resets Monday').
- Spendly today: Partly there. There is one overall figure, SpendlyPreferences.monthlyBudget, drawn by Home's BudgetBar. The category rows on Home, Insights and CategoriesScreen show only each category's amount and share.
- Value: Medium. Limits go where the money actually leaks, not just on the total. Rollover is a nice-to-have.
- Risks: Limits stored under category names are tied to the fixed enum; a later table of custom categories would have to carry them over. Owed and split amounts should count the same way the totals do (spend). More bars and a near-limit reminder chip could crowd Home's tiles.

### Search that understands amounts, dates and notes

Search that finds '1,250' or '₹450' as amounts, narrows results with words like 'yesterday', 'last week' or 'march', and also looks in notes. Seen in: Dime, ExpenseOwl, MyExpenses.

- Fit: strong · effort: small
- How they do it: Dime's TransactionSearchQuery turns phrases into a date range: today, last week, this weekend, month names, 'March to May', weekdays. It then matches the remaining words, exact amounts typed with a currency symbol or separators (to within half a cent), and three-letter currency codes. ExpenseOwl scores each word: an exact amount scores highest, a whole number is compared with the whole part of the amount, and other words are matched loosely, letters in order. MyExpenses keeps an SQLite FTS4 table and supports AND, OR, minus, quoted phrases and column prefixes.
- Spendly today: Basic. ActivityScreen.kt needs every word to appear in the item, the payee, the category name or the amount written with two decimals (String.format with %.2f). So '45' also finds 145.00 and 450.00, '1,250' and '₹450' find nothing, and notes and dates aren't searched.
- Value: Medium. Finding an old payment by its amount or its month becomes a common need once months of SMS imports pile up.
- Risks: Words that can also be dates or names, such as 'may' or 'sun', need care, and String.format follows the phone's locale. Keep matching predictable; no ranking is needed, since the list stays newest first.

### Flag unusually large expenses

A short list of expenses far above what is normal for their category, each labelled with how far above, for example '3.2× your usual ₹450'. Mistakes, fraud or a spoofed SMS then stand out. Seen in: ExpenseOwl.

- Fit: ok · effort: small
- How they do it: unusualItems in ExpenseOwl's internal/ledger/query.go looks at the same category's expenses in the 6 cycles before each one and needs at least 5 of them. It takes their median and spread (the median absolute deviation × 1.4826). It flags an expense that is at least 2.5 times the median and more than the median plus 3 spreads, skipping recurring entries, and lists the 10 with the highest ratio.
- Spendly today: Missing. The only check is the review step for SMS from a sender not yet trusted. docs/ecc-review.md notes that a spoofed 'Rs 99999 debited' SMS under a trusted-looking sender ID would go straight into the totals.
- Value: Medium. A cheap safety net for an app that saves bank SMS by itself.
- Risks: Broad categories (Shopping covers both ₹200 and ₹20,000) would flag too often; comparing by payee, once there is enough history, helps. Compare amounts in the display currency (spend) so AED expenses are judged fairly. Show it quietly, as an Insights card or a reminder chip on Home, not as a notification.

### A year view in Insights

A Yearly mode with twelve monthly bars, the year's total and monthly average, the split by category, and the change from last year. Seen in: ExpenseOwl, Dime, MyExpenses.

- Fit: ok · effort: small
- How they do it: ExpenseOwl has Cycle, 6M, YTD, 1Y and All presets, with average monthly spending. Dime has week, month, quarter, year and custom ranges, and you can drill down from any bar. MyExpenses can group its history by year.
- Spendly today: Missing. The switch in InsightsScreen.kt offers Monthly (a 6-month trend) and Weekly only. Activity's month headings give each month's total, but nothing adds up a year.
- Value: Low to medium, though timely at the end of the year.
- Risks: It adds a third option to GlassSegmentedControl. The shared selectedMonth decides which year is shown, and the charts and comparison can reuse existing code.

### Swipe or long-press a row to delete, mark paid or confirm

Acting on an expense straight from the list without opening it, with the same Undo as today. Seen in: Expenso, Dime.

- Fit: ok · effort: small
- How they do it: Expenso deletes a row swiped either way and offers Undo in a snackbar, but after Undo the row doesn't reappear in the list (bug #240). Dime's swipe has two thresholds: past 20% of the width it asks for confirmation when you let go, past 42% it deletes at once with a stronger haptic, as the trash icon grows and turns red. A long press opens a menu.
- Spendly today: Missing. A TransactionItem row only takes a tap, which opens the edit screen. Delete lives on that screen, and the 5-second Undo pill in Navigation.kt brings the expense back. The Confirm and Paid pills already work in place on the row.
- Value: Low to medium. It's a convenience for clearing duplicates or wrong SMS imports.
- Risks: Accidental deletes while scrolling, and clashes with the edge back gesture. The Undo state lives in Navigation.kt and has to be reachable from the list screens. The new-row flash in TransactionRows must not replay after Undo.

### App shortcuts and a Quick Settings tile

Long-press the Spendly icon for Add expense, Needs review or Search, and a Quick Settings tile that opens Add expense. Seen in: MyExpenses, Dime.

- Fit: strong · effort: small
- How they do it: MyExpenses has launcher shortcuts for a new transaction, transfer or split, plus a shortcut you can pin for each template. Dime has Add Expense and Search quick actions, and its Android port adds a Quick Settings tile and launcher shortcuts.
- Spendly today: Missing. There is no shortcuts XML in res/xml, and no ShortcutManager or TileService. The routing already exists: MainActivity reads the WidgetLaunch extras that the widgets send (home, week, review, activity, and add with a category).
- Value: Low to medium. It saves a step when adding a cash or card purchase.
- Risks: Small. Shortcut intents must be explicit and should reuse the widget extras. A tile needs a TileService entry in the manifest.

### One-tap logging of a frequent purchase from the widget

Quick add buttons that save a usual purchase straight away (chai ₹20, metro ₹40) instead of opening the form. Seen in: Dime, MyExpenses.

- Fit: ok · effort: medium
- How they do it: Dime keeps up to four Quick Add templates (amount, note, category, account and currency). Its interactive widget logs one in a single tap and shows a tick on that button for 2 seconds. MyExpenses' template widget either saves a template or opens it for editing, and templates can be pinned as launcher shortcuts.
- Spendly today: Partly there. The Quick add widget (QuickCategories in widget/SpendlyWidgets.kt) has four fixed category buttons and an Add button, and every one of them opens Add expense; nothing is saved from the widget. suggestItems in ui/transaction/ItemSuggestions.kt already knows your most-bought items.
- Value: Low to medium. Most spending arrives by SMS, so this only helps with cash or card purchases that repeat.
- Risks: A stray tap records real money, so it needs a visible confirmation and an easy undo. Glance actions run outside the app (an ActionCallback inserting through the repository). Prices change, so use the amount last paid. In MyExpenses, templates are also what recurring plans are built on, so if both features are built, share the model with the subscriptions design.

### Save and add another, and sums on the keypad

Keeping Add expense open after saving, ready for the next expense, and being able to type '120+80' as the amount. Seen in: ExpenseOwl, MyExpenses, Dime.

- Fit: ok · effort: small
- How they do it: ExpenseOwl's 'Add more' checkbox clears the name, amount and notes after saving but keeps the type, currency, category and date. MyExpenses has Save and new, and a calculator button in the amount field. Dime's optional calculator row does × and ÷ before + and −, rounds once at the end, and allows four decimal places for factors.
- Spendly today: Missing. Saving folds the Save button into a tick, and the screen closes 480 ms later (SavedHold). The keypad has digits, a point, backspace and Clear, but no operators.
- Value: Low. Useful when catching up on a trip's cash spending.
- Risks: Add expense must fit on one screen, so extra keys squeeze the keypad. MyExpenses' calculator (CalculatorInput, which came from Financisto) is GPL, so write it from scratch.

### Tags or trips

A label that cuts across categories, such as 'Dubai, Jan 2027', so a trip's flights, forex and AED spending add up in one place. Seen in: MyExpenses, ExpenseOwl.

- Fit: ok · effort: medium
- How they do it: MyExpenses has coloured tags on transactions, tagging in bulk and a tag filter, and tags marked active on an account are added to new entries automatically. ExpenseOwl takes tags as chips with suggestions that tolerate typos, filters by tag, and adds or removes tags in bulk.
- Spendly today: Missing. Home lists the month's spending in each other currency (SpendlyViewModel.monthAbroad), which answers 'how much in AED'. A trip that mixes rupee and dirham expenses, or spans two months, can't be totalled.
- Value: Low to medium, mostly for the UAE trips.
- Risks: It needs a new column or table (a migration), a CSV column and a chip on an already crowded Add screen. A simple 'current trip' that tags new expenses until it is switched off would keep it light.

### Paid with: UPI or bank, card, or cash

Recording how each expense was paid, with a filter and a split by payment method, to check the card statement or see cash spending. Seen in: jakubgarfield/expenses, MyExpenses, Dime.

- Fit: ok · effort: medium
- How they do it: jakubgarfield/expenses tags each expense with an account picked from a list, and the spreadsheet keeps a balance for each. MyExpenses has payment methods (with reference numbers) tied to account types, on top of full accounts. Dime has accounts with icons, an account filter and a spending-by-account card.
- Spendly today: Partly there. Transaction.sender keeps the bank's SMS sender ID (for example HDFCBK) on SMS expenses, while manual expenses record nothing. Card alerts aren't read at all, because SmsParser needs an account to be named, so card purchases exist only if they are typed in.
- Value: Medium if card purchases are typed in, because they can then be matched against the card statement. Low otherwise.
- Risks: A migration, another chip on Add expense and a CSV column. It overlaps with the not-spending flag (card bills) and with account balances, which this deliberately leaves out.

### Import a bank statement or another app's CSV

Bringing in history from before Spendly, or from a bank's export, by matching up its columns once. Seen in: MyExpenses, ExpenseOwl, Dime.

- Fit: ok · effort: large
- How they do it: MyExpenses lets you set the encoding, delimiter and date format, assign each column to a field, and remembers that mapping for files with the same header. ExpenseOwl has presets for five apps, maps columns by itself, previews 8 rows, and counts the rows it dropped with the reason, skipping duplicates. Dime detects the delimiter and the header row, suggests date formats, reads debit and credit words, and links each category in the file to an existing one.
- Spendly today: Spendly's own format only. CsvBackup.readFile needs Spendly's column names and ISO dates, matches categories by enum name (anything else becomes Other), and otherwise says 'That isn't a Spendly CSV file'. Scan past SMS reaches back 90 days (SmsReader.ScanDays), so older history can't come in.
- Value: Low to medium. It's a one-time catch-up of older history.
- Risks: Indian banks often export XLS or PDF rather than CSV. A statement that overlaps expenses already recorded from SMS would count them twice, because statement rows have no smsKey; match on date and amount, and mark imported rows for review. Credits and card-bill payments in a statement also need the not-spending flag.

### Export one month or the current filter

A CSV (or PDF) of just one month, one category or Activity's current filter, for a reimbursement claim or to send to a friend. Seen in: Dime, MyExpenses.

- Fit: ok · effort: small
- How they do it: Dime offers all time, one year or one month, and shows how many transactions each choice includes. MyExpenses applies the current filter to exports and printing, and prints PDF statements with Android's own PDF engine, laid out in its own editor.
- Spendly today: Everything at once only. Export in SettingsScreen writes every stored expense (SpendlyViewModel.exportTo calls CsvBackup.write with getAllStored()).
- Value: Low to medium.
- Risks: Small for a CSV. A PDF is more work (android.graphics.pdf.PdfDocument) and can wait.

### Receipt photos on an expense

Attaching a photo of the bill or the warranty card to the expense it belongs to. Seen in: MyExpenses, ExpenseOwl.

- Fit: ok · effort: medium
- How they do it: MyExpenses attaches photos from the camera or gallery. It copies them into its own folder or just links to them, shrinks them to a set size, shows a paperclip with a count on rows, and has a cleanup for images left behind. ExpenseOwl accepts images and PDFs of up to 10 MB, compresses photos before saving, deletes them along with their entry, and includes them in its ZIP backup.
- Spendly today: Missing. There is no storage for attachments, and a CSV export can't carry files.
- Value: Low to medium, for warranties and returns.
- Risks: Storage use grows, and backups would have to become a ZIP. Undo after a delete must keep the photo. The system photo picker needs no permission.

### Scan a receipt to fill in the amount

Taking a photo of a paper receipt and having the total, date and shop filled in on the phone. Seen in: MyExpenses, Dime.

- Fit: weak · effort: large
- How they do it: MyExpenses runs ML Kit or Tesseract on the device. It looks for lines with the words that mark a total in each language, parses dates and times, and matches payees it already knows. Dime reads the text with Apple's Vision framework and picks out each expense with Apple Intelligence on the device, checking every total against the recognised text.
- Spendly today: Missing. Card and cash purchases are typed in by hand, because SmsParser skips card alerts.
- Value: Low to medium, since it only helps with paper receipts.
- Risks: Google's ML Kit terms say its APIs send usage metrics to Google, which clashes with Spendly's no-analytics rule and its rule that the internet is used only for rates. Tesseract is fully offline but adds megabytes to the APK and is less accurate on faded thermal receipts. MyExpenses' OCR module is GPL.

### Income and refunds

Recording money coming in, so the app can show what's left and how much is saved. The smallest useful part is refunds that cancel an earlier expense. Seen in: Expenso, MyExpenses, ExpenseOwl, Dime.

- Fit: ok · effort: large
- How they do it: Expenso marks each entry as income or expense and shows a balance across all time. MyExpenses marks categories as income or expense and charts income against spending. ExpenseOwl shows a strip of brought forward, gained and carried forward, and works out a savings rate. Dime tracks income in its own categories and shows net totals and cash flow.
- Spendly today: Missing by design. Every total adds up Transaction.spend, and SmsParser drops messages saying credited, deposited or refunded (CREDIT_PATTERNS), so a refund doesn't reduce spending either.
- Value: Medium. Refunds alone would correct shopping totals after returns.
- Risks: Income changes the meaning of every total, the budget, the charts and all five widgets. Credit SMS mix salary, refunds, cashback, reversals and transfers from your own accounts. A refund-only version is much smaller: match a credit to an earlier debit with the same payee and amount, and offer 'Refunded'.

### Fix many expenses at once

Changing the category of all of a payee's past expenses in one go, or selecting several rows to recategorise or delete them together. Seen in: MyExpenses, ExpenseOwl.

- Fit: ok · effort: small
- How they do it: MyExpenses lets you select several transactions, then delete, copy or tag them, set their status, or change their category, payee, account, date or amount. It can also copy them with the changes and leave the originals alone. ExpenseOwl has checkboxes, a select-all that covers every filtered row, and a bulk edit whose fields all start at 'Unchanged'.
- Spendly today: Partly there. Activity has Confirm all for SMS expenses waiting for review. Changing an expense's category teaches its payee's category for future SMS (SpendlyViewModel.updateTransaction calls learnCategory), but that payee's earlier expenses stay as they were.
- Value: Low to medium. Offering to change the payee's other expenses too ('Change the other 7 from Uber too?') covers most of the need.
- Risks: Undo covers one row today, so a bulk change needs its own undo or a confirmation.

## Gaps found in ezBookkeeping

### Month-end projection on Home

One line in Home's total tile for the current month, e.g. 'On track for ₹38,400 by 31 Dec · last month ₹35,100'. It warns early whether or not a budget is set. With a budget, it can also say how far over or under the budget the month will end.

- Fit: strong · effort: small
- How they do it: The Monthly Expense Progress widget (src/views/mobile/overview/widgets/MonthlyExpenseProgressWidget.vue) shows this month's expense and a 'Month elapsed' bar. Under it: 'Estimated month-end expense' = spent ÷ (day of month ÷ days in month), a straight-line projection, and 'Last month total' from transactionOverview.lastMonth. It needs no budget.
- Spendly today: Home's total tile shows the month's spend, count and daily average (homeTotal ÷ today.dayOfMonth in HomeScreen.kt). Only with a budget set does BudgetBar add a 'Day N' pace mark and '₹X over/under pace'. The Today widget compares today with the daily average (WidgetData: dailyAverage = monthTotal ÷ day of month). Insights compares with last month up to the same day (comparedDays). Nothing projects the month's end, and Home never shows last month's total.
- Value: High. It is the most useful forward-looking number for someone watching their spending, it works without a budget, and it is one line built from figures Home already has.
- Risks: A straight-line estimate swings wildly early in the month when rent or a big one-off lands on the 1st (on day 2 it multiplies by 15). Show it only after the first week, or leave the largest single expense out of the run rate, and call it an estimate. Use monthlyTotal (everything converted, as the budget bar does), not the display-currency-only headline. The tile already holds the budget bar and reminder chips, so it must stay one line.

### Payee rules, and re-sorting a payee's earlier expenses

When an SMS expense's category or item is changed, offer 'Also move the 12 earlier expenses from Swiggy Ltd to Dining?'. Remember the item as well as the category for that payee. Allow a 'payee contains' rule so variants such as 'Zomato Ltd' and 'Zomato Online' share one rule. A rule can also give a cut-off payee name from the SMS (e.g. 'Staff And Cu') a readable item name.

- Fit: strong · effort: medium
- How they do it: Named rules pair conditions with actions (src/core/rule.ts, matching in src/lib/rule.ts using NormalizedText, UI in src/views/desktop/transactions/import/dialogs/BatchApplyRulesDialog.vue). Conditions test category, account, tag, amount (greater, less, between) or description (is, contains, starts or ends with, regex), matched exactly, ignoring case or normalized. Actions set the category, accounts, amounts or tags. Rules apply to the selected rows or to all rows, and save to a file. The desktop Explorer can also change the category of all filtered rows at once (src/views/desktop/insights/dialogs/BatchUpdateCategoryDialog.vue).
- Spendly today: SpendlyPreferences.learnCategory/learnedCategory keeps one category per exact payee name (trimmed, lower-cased). It is learned when an expense is saved (SpendlyViewModel.updateTransaction) and used only for later SMS (SmsReceiver, SmsReader). Earlier expenses from that payee keep their old category, the item isn't learned, and 'Swiggy' and 'Swiggy Ltd' are separate keys. Built-in whole-word keywords (SmsParser.CATEGORY_KEYWORDS) cover the big brands. There is no multi-select or batch edit anywhere.
- Value: High. Most expenses arrive by SMS, and payments to people and small UPI merchants land in Other. Fixing one row and having the rest follow saves the most taps, and makes the category split, the ring and the budget reading trustworthy.
- Risks: A broad 'contains' rule can quietly move many rows, so show the count before applying and offer Undo. Narrower rules must win, the way CATEGORY_KEYWORDS puts Instamart before Swiggy. 'Unknown Merchant' rows have no payee to match. Rules would live in SharedPreferences like learned categories, so they aren't in the CSV export and don't move to a new phone.

### Notes on an expense

A free-text note on any expense ('birthday gift', 'warranty till 2028', 'claim from office'). It is added from Add or Edit, shown when the expense is opened, and found by search. SMS expenses could also show the stored SMS snippet, which helps work out who an 'Unknown Merchant' was.

- Fit: strong · effort: small
- How they do it: Each transaction has a short description shown on the row, plus an optional full note in its own table of up to 4 MiB (pkg/models/transaction_notes.go). The note is edited from an 'Add Notes' popup in src/views/mobile/transactions/EditPage.vue.
- Spendly today: Transaction.notes exists (Transaction.kt), and CsvBackup exports and imports it. Only SmsParser.toTransaction writes it ('From SMS: ' plus the first 60 characters). No screen shows or edits it: Add/Edit (AddTransactionScreen.kt) has only item, date, who it's for, amount and category, and Activity search checks item, payee, category and amount, not notes.
- Value: Medium. It adds context for gifts, reimbursements and warranties at little cost, since the column, export and import already exist.
- Risks: Add expense must fit one screen without scrolling (its squeeze logic), so the note belongs behind a small chip or sheet rather than on a new row. The SMS snippet uses the same column, so keep the user's note separate or add it after the snippet. The ECC review noted the snippet can carry a balance or masked account digits into exports.

### App lock with fingerprint or the phone's PIN

An optional switch in Settings. When it's on, Spendly asks for the fingerprint, face or phone screen-lock PIN when it opens, or when it comes back after a few minutes away, and blanks its thumbnail in Recents.

- Fit: strong · effort: medium
- How they do it: A 6-digit PIN is asked every time the app opens (src/views/mobile/ApplicationLockPage.vue, UnlockPage.vue), with optional WebAuthn fingerprint or face (src/lib/webauthn.ts). The PIN derives an AES key that encrypts the stored login token (src/lib/userstate.ts). 'Lock Application' locks on demand.
- Spendly today: There is no lock of any kind. MainActivity opens straight into Home, and there is no BiometricPrompt, KeyguardManager or FLAG_SECURE anywhere in the code. The only privacy measures today are notifications whose lock-screen version leaves out the amount and payee (SmsNotifier, VISIBILITY_PRIVATE) and the widgets' Hide amounts option.
- Value: Medium. The app holds every UPI payment read from SMS, and a lock keeps that from whoever borrows the phone. The native route uses the phone's own biometrics, so there is no extra PIN to remember.
- Risks: BiometricPrompt needs a FragmentActivity, and MainActivity is a ComponentActivity. Allow the device PIN as a fallback so a changed fingerprint can't lock the user out, and check which authenticator combinations Android 8 to 10 support. Taps on SMS notifications and widgets must open the expense only after unlocking. Widgets and notifications still show data unless Hide amounts is on. FLAG_SECURE would also block screenshots, which the README screenshots rely on, so prefer setRecentsScreenshotEnabled(false) on Android 13+ or make it a separate switch.

### Bank balance read from the latest SMS

Show the balance the bank itself states in its SMS ('Bal Rs 4958.03'), e.g. 'Bank balance ₹4,958 · 18:41 today'. It updates with each bank SMS, credits included, without ever recording credits as expenses. This is the offline, no-typing version of ezBookkeeping's account balances, and could later help spot a missed debit.

- Fit: ok · effort: small
- How they do it: Each Account keeps a Balance that every transaction updates (pkg/models/account.go). The account list shows net assets, total assets and total liabilities (src/views/mobile/accounts/ListPage.vue, AccountListPageBase.ts). Reconciliation stamps LastReconciledTime and lists the account's transactions with running opening and closing balances (TransactionWithAccountBalance in pkg/models/transaction.go, src/views/mobile/accounts/ReconciliationStatementPage.vue). It ends with 'Update closing balance', which posts an adjustment.
- Spendly today: The parser deliberately steps over the balance (SmsParser.BALANCE_BEFORE, so a balance is never taken as the amount) and returns nothing for credit SMS (CREDIT_PATTERNS), so no balance is stored anywhere. The only trace is the 60-character SMS snippet in notes, which no screen shows.
- Value: Medium-high. The person pays mostly by UPI from one bank account whose SMS already state the balance, so Spendly could answer 'how much is left in the bank' with no setup and nothing sent anywhere.
- Risks: Formats differ by bank (Bal, Avl Bal, Available Balance, Clear Bal), and a card's 'available limit' must not be read as a bank balance. The figure goes stale when a credit arrives without an SMS, so always show its time. Several accounts need keying by sender and masked digits. The figure is sensitive: keep it out of CSV exports, logs and widgets unless asked, and respect Hide amounts. Consecutive balances that don't add up can't tell a missed debit from an unrecorded credit on their own.

### Card purchases counted when made, card bill not counted as spending

Record credit-card purchases, from the card's SMS alert or typed by hand, as expenses marked 'card', in their real category and on the day they happened. Treat the bank debit that pays the card bill as a transfer that counts nothing. Optionally keep the card's statement day, to show 'this card cycle so far'.

- Fit: ok · effort: large
- How they do it: A credit card is an Account of the Credit card category, with CreditCardStatementDate and CreditCardLimit (AccountExtend in pkg/models/account.go). Purchases are expenses from that account. Paying the bill is a Transfer (TRANSACTION_TYPE_TRANSFER = 4 in pkg/models/transaction.go, with RelatedAccountId and RelatedAccountAmount), which never counts as expense. Date presets CurrentBillingCycle and PreviousBillingCycle (src/core/datetime.ts) and ChartDateAggregationType.BillingCycle (src/core/statistics.ts) follow the statement day.
- Spendly today: SmsParser records only debits that name an account (ACCOUNT_PATTERN), so card alerts are skipped (test parseCardSmsWithoutAccount_returnsNull, commit 1fbcc02). A bill payment from the bank account does name the account, so it is saved as one large expense. It usually lands in Other, because isValidMerchant rejects payees containing 'credit' or 'card'. Transaction has no payment-method field.
- Value: Medium-high, for accuracy. Card spending now shows up as one uncategorised lump in the month the bill is paid, not as Dining or Shopping when it happened. Card payments abroad (AED on UAE trips) aren't picked up at all. If the user also types card purchases in by hand, the bill payment counts them twice.
- Risks: Double counting if only one side is recognised: the purchases are read but the bill payment isn't excluded, or the reverse. Issuer formats vary, and card alerts often state an 'available limit' that must not be read as the amount. Card refunds and reversals need handling. Foreign card spends carry a forex markup that only appears on the statement. New card senders should go to review like new banks (isTrustedSender). It needs a database migration (v9) and a new CSV column.

### Tags, with a total per tag

Free-form labels on expenses ('UAE trip', 'Wedding', 'Claim from office') that cut across categories. Activity gets a tag filter with its count and total, so the whole of an event can be seen across months and currencies.

- Fit: ok · effort: medium
- How they do it: Tags, tag groups and an index of up to 10 tags per transaction (pkg/models/transaction_tag.go, transaction_tag_group.go, transaction_tag_index.go). List filters cover 'has any', 'has all', 'has none' and 'without tags' (TRANSACTION_TAG_FILTER_* in pkg/models/transaction.go). The picker can create a tag while typing (src/components/mobile/TransactionTagSelectionSheet.vue).
- Spendly today: There are no tags. An expense has one fixed category, a who-is-it-for state and a currency. Trips show up only by currency (Home's 'AED 150.00 ≈ ₹3,844' lines from SpendlyViewModel.monthAbroad), so the rupee side of a trip (flights, forex, visa) can't be grouped with the AED side, and a trip that spans two months is split in two. Activity's results line already sums whatever a filter shows.
- Value: Medium. It answers 'what did the UAE trip cost in total', and keeps one-off events apart from everyday spending.
- Risks: It needs a Room join table, a v9 migration with a newly exported schema, and a CSV column that round-trips. The Add screen has no spare row, so tags go behind a chip or sheet. Keep tags flat (no groups), and don't duplicate 'Who is this for'. SMS expenses arrive untagged, so trips may need a 'tag everything from these dates' action.

### Your own categories

Let the user add a few categories (e.g. Rent, Family, Personal care, Education, Gifts), and rename or hide built-in ones, picking an icon and a hue from Spendly's own palette. A single level is enough.

- Fit: ok · effort: large
- How they do it: Categories are database rows for each transaction type (pkg/models/transaction_category.go), with a parent for two levels, an icon, a colour, a hidden flag and a display order. A transaction must use a secondary category (ErrCannotUsePrimaryCategoryForTransaction in pkg/errs/transaction_category.go). Preset trees can be added at any time (src/consts/category.ts, e.g. Food & Drink > Food / Drink / Fruit & Snack). The UI is in src/views/mobile/categories/.
- Spendly today: Category is a fixed enum of ten, stored by name (Transaction.kt: 'rename or remove an entry only with a database migration'), with fixed hues (CategoryColors.kt), icons (SpendlyIcons.kt), widget icons and SMS keyword lists (SmsParser.CATEGORY_KEYWORDS). Anything else, including UPI payments to people, lands in Other. Add expense lays out exactly two rows of five.
- Value: Medium. Rent, money sent to family and other UPI payments to people all fall into Other, which blurs the category split, the leading-category ring and how the budget reads.
- Risks: Moving from an enum to a table touches every screen, the widgets (QuickCategories), CSV (which stores the category by name), SMS keyword inference, Converters and CategoryDetailDestination. The migration must map the old names. Add expense must still fit without scrolling with more than ten tiles, e.g. a scrolling row or a 'More' tile. New hues must fit the one-emerald palette. Two levels are overkill for one person.

### Calculator keys on the amount keypad

Add + − × keys so '120+45+30' becomes 195 in place, for a bill with several items or a tip.

- Fit: ok · effort: small
- How they do it: NumberPadSheet.vue adds × − + keys (setSymbol) and evaluates the expression in place. The evaluator in src/lib/evaluator.ts (infix to postfix) also enforces the minimum and maximum amount. EditPage.vue also offers 'Paste Amount' from the clipboard.
- Spendly today: The keypad is 1 to 9, '.', 0 and backspace, plus Clear and Save (the numpad list in AddTransactionScreen.kt), capped at nine digits and two decimals. There are no operators. 'Split between N people' in WhoIsThisForSheet covers dividing a bill, but nothing adds amounts up.
- Value: Low-medium. It helps for cash or card spending typed by hand; most UPI spending arrives by SMS with its amount.
- Risks: The screen is tuned to fit without scrolling, so the operators should go in a fourth column, not a new row. The amount display (RollingText, groupTyped) expects a number, so it has to show the expression and its result. Decide what Save does with a trailing operator, and keep the nine-digit cap on the result.

### Longer trends: a yearly view, and a category's own trend

A Yearly mode in Insights: twelve monthly bars, the year's total and categories, compared with the year before or the same month last year. Also a small six-month bar chart on a category's own screen.

- Fit: ok · effort: small
- How they do it: Trend analysis groups by day, month, quarter, year, fiscal year or billing cycle (ChartDateAggregationType in src/core/statistics.ts). Trend tables have year-over-year and month-over-month columns (src/components/desktop/TrendsChart.vue), and date presets reach 'Recent 36 months'. The statistics page filters by category, tag, account and description (src/views/mobile/statistics/TransactionPage.vue).
- Spendly today: Insights has Monthly (a six-month trend ending at the selected month, and 'more/less than' the month before up to the same day, via comparedDays) and Weekly (a rolling seven days and the time-of-day grid). CategoryDetailScreen (CategoriesScreen.kt) shows one month at a time. Activity's headings for earlier months total whatever filter is on, so a category or search already gets month totals as text, but nothing charts them, and there is no year total or same-month-last-year comparison.
- Value: Low now, medium later. The data starts in late 2026, so a year view pays off from next year, for a year-end review or a festival or travel month against last year's. The category trend answers questions like 'is food delivery creeping up?'.
- Risks: The Spent tile's Monthly/Weekly switch would get a third option, and the header a year stepper. Hide the comparisons until a previous year exists. Twelve bars must stay easy to tap. The category screen keeps its own hue.

### Savings rate from a monthly income figure

An optional monthly take-home figure in Settings, set like the budget. Home or Insights could then show 'Saved ₹X · Y% of income' for a finished month, and the projected saving for the current one.

- Fit: ok · effort: small
- How they do it: Income is its own transaction type (TRANSACTION_TYPE_INCOME = 2 in pkg/models/transaction.go). The Net income and savings rate widget (src/views/mobile/overview/widgets/PeriodNetIncomeAndSavingsRateWidget.vue, with src/views/base/overview/PeriodStatisticsWidgetBase.ts) shows income, expense and the savings rate for a period. The Explorer also offers savings rate and the expense-to-income ratio as metrics.
- Spendly today: Spendly records spending only. SmsParser drops credit SMS (CREDIT_PATTERNS: credited, deposited, refunded and so on), there is no income type, and the only target is SpendlyPreferences.monthlyBudget.
- Value: Low-medium. It gives one headline number for someone trying to save, and a single figure avoids turning Spendly into a full ledger.
- Risks: A fixed figure goes stale with raises, bonuses or irregular income. Recording real income, e.g. from salary credit SMS, would be a large change: every total sums Transaction.spend, and credits also include refunds, transfers and friends paying back. Home's total tile already carries the budget and reminders, so this belongs in Insights or as a single short line.

### Favourite expenses for one-tap repeats

Pin a few regular hand-typed expenses (item, amount, category, who it's for), e.g. 'Chai ₹20' or 'Auto ₹60'. Offer them on a long-press of the + button and as Quick add widget buttons. Add 'Duplicate' to an open expense, and 'Save and add another' for a run of purchases.

- Fit: ok · effort: small
- How they do it: A template is a TransactionTemplate with TemplateType 1 (pkg/models/transaction_template.go), holding type, category, account, amount, tags and description. Long-pressing the home + button opens a popover of templates (src/views/mobile/HomePage.vue), and the Add Transaction Button home widget can open one chosen template (src/views/mobile/overview/widgets/AddTransactionButtonWidget.vue). EditPage.vue offers Save, Save & New and Save & Duplicate (AfterSaveAction), and duplicate(withTime, withGeo).
- Spendly today: Partly there. Focusing the Item field shows the four most-bought items, and one tap fills item, category and amount (suggestItems in ItemSuggestions.kt). The Quick add widget has four fixed category shortcuts (QuickCategories in SpendlyWidgets.kt: Dining, Groceries, Transport, Shopping) that open Add with that category. AddTransactionDestination already takes prefillAmount, but nothing passes it. The + button has no long-press, an open expense has no Duplicate, and Save always closes the screen.
- Value: Low-medium. Suggestions already cover most repeats. This mainly saves the item-field step for cash purchases, and lets the widget show the user's own regulars.
- Risks: It overlaps with suggestions, so keep it to pinning (e.g. from a suggestion chip) rather than adding a template manager. A widget button should open Add filled in rather than save silently, or unchecked expenses slip in. Glance rows hold at most 10 children. Pinned items would live in preferences, outside the CSV export.

### Hide amounts inside the app

An eye toggle that masks every amount in the app (₹ ••••) until it's turned off, like the widgets' Hide amounts, for opening Spendly in front of other people.

- Fit: ok · effort: small
- How they do it: DISPLAY_HIDDEN_AMOUNT = '***' (src/consts/numeral.ts) is applied by formatAmount(amount, hideAmount, …) (src/views/base/transactions/TransactionListPageBase.ts). An eye toggle hides every account balance at once, and the home page has 'Show Amount'. Each transaction can also hide its own amount (the HideAmount column in pkg/models/transaction.go).
- Spendly today: Only the widgets can hide amounts: SpendlyPreferences.widgetHideAmounts makes WidgetData print '₹ ••••' and leave amounts out of TalkBack summaries. Inside the app every amount always shows.
- Value: Low-medium. An app lock covers part of the same need.
- Risks: formatMoney is a plain function with about 39 call sites in the UI, so the flag needs a CompositionLocal or a wrapper, and every site must be checked. Animated totals (animateAmountAsState), RollingText and TalkBack descriptions must be masked too. Bars and the ring still show proportions. If left on by mistake, it can look as if data is missing.

### Amount filter and largest-first in Activity

Filter for expenses over, under or between amounts, and a 'largest first' view, to find the big ones fast.

- Fit: weak · effort: small
- How they do it: AmountFilterPage.vue offers greater than, less than, equal, not equal, between and not between (AmountFilterType). Category and account filters take several selections at once. On the server the filters become SQL (buildTransactionQueryCondition in pkg/services/transactions.go).
- Spendly today: Activity search matches the amount as text (String.format('%.2f') contains the typed digits, so '500' also finds 1,500 and 5,000). The pills filter by Needs review, Owed, Paid back or one category at a time. The list is always newest first, and the screens rely on the DAO's order.
- Value: Low. Useful now and then; Insights' category split already shows where the big money went.
- Risks: The pill row is already long. A largest-first order must not break the newest-first grouping by day (CLAUDE.md: filter or group rather than re-sort), so it would have to be a separate flat list.

### Receipt or warranty photo on an expense

Attach a photo from the camera or the gallery to an expense, kept in Spendly's private storage, with a small mark on the row and a full-screen view.

- Fit: weak · effort: medium
- How they do it: Picture records (pkg/models/transaction_picture_info.go, pkg/services/transaction_pictures.go) are stored through pkg/storage. EditPage.vue uses a file input with capture=camera and an f7-photo-browser. A Gallery mode lists only transactions that have pictures (TransactionListPageType.Gallery in src/views/base/transactions/TransactionListPageBase.ts).
- Spendly today: No attachments: Transaction has no file field, there is no camera or photo-picker use, and data leaves the phone only through the CSV export.
- Value: Low-medium. UPI rarely produces paper receipts; this is mostly for warranties and the bills of bigger purchases.
- Risks: Photos wouldn't be in the CSV export, and Android backup is off (allowBackup false), so they'd be lost with the phone unless the export became a ZIP. Storage grows over time. EXIF location should be stripped. Deleting an expense must delete its file, but Undo needs the file for 5 seconds. The Photo Picker and the camera intent need no new permission; declaring CAMERA would.

### Import a bank or card statement with column mapping

Read another bank's statement file by mapping its columns (date and its format, narration, withdrawal amount). Keep only the debits, review them, and skip the ones already recorded from SMS.

- Fit: weak · effort: large
- How they do it: ImportDialog.vue steps through defining columns (ImportTransactionDefineColumnTab.vue: time format, amount format, type mapping), an optional custom JavaScript parser (ImportTransactionExecuteCustomScriptTab.vue) and a check step (ImportTransactionCheckDataTab.vue). A whole setup can be saved as an import preset (pkg/models/import_preset.go). Parsers for OFX, QIF, MT940, Camt and more are in pkg/converters.
- Spendly today: CsvBackup.readFile accepts any CSV that has 'date' and 'amount' columns, but it needs ISO dates (LocalDate.parse) and Spendly's own column names; other headers and date formats can't be mapped. Missed SMS are recovered with 'Scan past SMS', which reaches back 90 days (SmsReader.ScanDays).
- Value: Low-medium. It could backfill history from before Spendly or beyond 90 days, and bring in card statements while card SMS are skipped.
- Risks: Statement rows have no smsKey, so matching them against SMS expenses needs a date-plus-amount rule that can wrongly drop real repeat purchases. Indian banks often export XLS or PDF rather than CSV. dd/MM and MM/dd dates are ambiguous. The same file mixes in credits, reversals and card-bill payments.

## Already in Spendly

- **Edit or delete an expense, with Undo** (Expenso, jakubgarfield/expenses, MyExpenses, Dime): ui/transaction/AddTransactionScreen.kt opens filled in when given editing, with a delete button. Navigation.kt then shows an 'Expense deleted' pill with Undo for 5 seconds, longer if the phone's accessibility settings ask for more time. SpendlyViewModel.restoreTransaction puts the stored row back under its old id. This beats jakubgarfield/expenses' confirm dialog and avoids Expenso's Undo bug, where the row doesn't come back.
- **Themes, including dark** (Expenso, MyExpenses, ExpenseOwl, Dime): SpendlyPreferences.themeMode offers Auto, Light, Dark and Black (true black for OLED), chosen in Settings > Appearance. The status and navigation bars follow the chosen theme.
- **CSV export, and an import that skips duplicates** (Expenso, MyExpenses, ExpenseOwl, Dime): data/CsvBackup.kt writes 17 columns, with a byte order mark and protection against spreadsheet formulas, and reads them back. newOnes skips expenses already on the phone (identical ones are counted, not merged), much like Dime's restore that adds only what's missing and ExpenseOwl's 'Skip duplicates'. Only Spendly's own format can be imported (see the gap).
- **Expenses in several currencies, converted at each day's rate** (MyExpenses, ExpenseOwl, Dime): Each Transaction keeps its own currency, rate and rateSource (ESTIMATED, FETCHED or MANUAL). data/Rates.kt uses the same fawazahmed0 rates source as Dime, with open.er-api.com as a fallback, and TransactionRepository.settleRates replaces an estimate with that day's rate. CurrencySheet accepts a typed rate. Home adds a line for each other currency ('AED 150.00 ≈ ₹3,844'). Changing the display currency rewrites nothing, which avoids the problem behind Dime's relabel-or-convert question. ExpenseOwl never converts between currencies, so Spendly goes further.
- **Fast entry: a keypad, and past purchases in one tap** (MyExpenses, Dime, jakubgarfield/expenses): AddTransactionScreen has its own amount keypad. suggestItems in ui/transaction/ItemSuggestions.kt offers past items while you type, and one tap fills in the item, category, amount and currency. This covers MyExpenses' autofill and its copy of a transaction, and Dime's note suggestions.
- **Categories that pick themselves** (Dime, MyExpenses): SmsParser.inferCategory matches whole words from keyword lists of Indian merchants. SpendlyPreferences.learnCategory remembers the category you gave each payee and applies it to their later SMS. guessCategory gives a typed item the category it had last time, or else whatever its words suggest.
- **Expenses imported from the bank automatically** (MyExpenses): sms/SmsReceiver.kt and sms/SmsReader.kt read debit SMS on the phone, either as they arrive or by scanning the last 90 days. A sender's first SMS goes to review, and once you confirm one, that sender is trusted. This is Spendly's equivalent of MyExpenses' FinTS bank import, which works only with German banks.
- **Monthly budget with a pace mark** (MyExpenses, Dime): BudgetBar in HomeScreen.kt shows '₹X left of ₹Y', a 'Day N' pace mark and '₹Z over/under pace'. The Today widget's bar is green with room to spare, amber from 80% of the daily average and red once over (SpendlyWidgets.kt).
- **Split bills and money owed back** (MyExpenses): Sharing in data/model/Transaction.kt covers a split bill (myShare), money owed and money paid back, and every total adds up spend. Activity's Owed filter has a Paid pill on each row, and Home's total tile ends with '₹X owed to you'. What's missing is who owes it (see the gaps).
- **Search, filters and a total for what's shown** (Expenso, ExpenseOwl, MyExpenses, Dime): ActivityScreen.kt searches the item, payee, category and amount. It has filter pills for needs review, owed, paid back and each category, and while a search or filter is on, a line shows 'N expenses · ₹X', like ExpenseOwl's total for the rows shown.
- **History grouped by day, in order of when the money was spent** (MyExpenses, Dime, Expenso, jakubgarfield/expenses): ActivityScreen.kt groups expenses by day with a total for each day, and each earlier month opens with a heading showing its total. TransactionDao sorts by date, then time, then id, newest first, which avoids the problem in Expenso and jakubgarfield/expenses, where a back-dated entry still lands at the top.
- **This period against the last** (jakubgarfield/expenses, Dime, ExpenseOwl): comparedDays in InsightsScreen.kt says '₹X more/less than by 25 December', stopping at the same day of last month. That avoids jakubgarfield/expenses' flaw of comparing a part month with a whole one. Home's total tile doesn't show the comparison; adding it there would only be a placement change.
- **Category breakdown you can tap into** (MyExpenses, ExpenseOwl, Dime): Home has a ring tile and a By category card, Insights has its own By category list, and there are CategoriesScreen and CategoryDetailScreen. Tapping a category opens its expenses for the month.
- **Charts you can tap or drag to read** (MyExpenses, ExpenseOwl, Dime): Insights' trend chart covers 6 months or 7 days, and you can tap or drag across its bars to read one. Home's week tile works the same way. The weekly 'When you spend' grid shows a popup when you press and hold a square.
- **Home screen widgets, with amounts that can be hidden** (Dime, MyExpenses): widget/SpendlyWidgets.kt has five widgets: Overview, This week, Recent, Today and Quick add. The hide-amounts switch in WidgetSettingsActivity (SpendlyPreferences.widgetHideAmounts) shows '₹ ••' instead of amounts, like Dime's option to hide amounts on the Lock Screen.
- **Time of day kept apart from the date, and no future dates** (MyExpenses, ExpenseOwl, Expenso): SpendlyViewModel.addTransaction sets Transaction.time for an expense added for today and leaves it empty for a back-dated one, much as ExpenseOwl does. The date picker in AddTransactionScreen doesn't allow future dates (SelectableDates), as in Expenso.
- **Data kept on the phone, with no accounts** (MyExpenses, Expenso): The internet permission in AndroidManifest.xml is there only for Rates.kt. allowBackup is false and data_extraction_rules excludes everything. SpendlyApplication logs only the type of an error, never its message, and SmsNotifier shows a generic version of each notification on the lock screen.
- **Delete everything, behind a warning** (Dime): SettingsScreen asks 'Delete all data?' and warns that it can't be undone before 'Delete all' removes everything.
- **Empty states that say what to do next** (Expenso, ExpenseOwl, Dime): Home shows a 'Start tracking' tile with 'Set up bank SMS', Activity says 'Tap + to add your first expense', and each filter has its own message ('Everyone has paid you back').
- **Confirm SMS expenses one at a time or all at once** (MyExpenses, ExpenseOwl): Rows waiting for review have a Confirm pill (TransactionItem), and the Needs review filter has 'Confirm all N' (ActivityScreen). Both trust the sender (SpendlyViewModel.confirmAllReviews). Wider bulk editing is a gap.
- **Monthly budget (ezBookkeeping has no budgets)** (ezBookkeeping): SpendlyPreferences.monthlyBudget, set in SettingsScreen. HomeScreen.kt BudgetBar draws the bar, a 'Day N' pace mark in the current month, '₹X left of ₹Y' or '₹X over your budget', and '₹Z over/under pace'.
- **Description suggestions, and a category that follows the item (ezBookkeeping has neither)** (ezBookkeeping): ItemSuggestions.kt: suggestItems shows the most-bought items when nothing is typed, and word-prefix matches while typing; one tap in AddTransactionScreen fills item, category and amount. guessCategory uses the item's last category, else SmsParser.inferCategory.
- **Bank SMS import (ezBookkeeping has none)** (ezBookkeeping): SmsParser records debits that name an account and skips failed, reversed and upcoming debits, credits, card, wallet and FASTag alerts. SmsReceiver handles new SMS and SmsReader's 'Scan past SMS' covers 90 days. The first SMS from a sender goes to review (SpendlyPreferences.isTrustedSender), and SmsNotifier posts an alert that opens the expense.
- **Duplicate protection by content (ezBookkeeping only blocks double submits)** (ezBookkeeping): For SMS: a unique smsKey index (DB v8, MIGRATION_7_8 in SpendlyDatabase.kt), TransactionDao.countSmsAlreadyRecorded and SmsParser.isSameMessage. For CSV: CsvBackup.newOnes skips expenses already on the phone, so importing a file twice adds nothing. ezBookkeeping's guard is only a client session id against double submission (pkg/api/transactions.go).
- **Quick-add templates (partly)** (ezBookkeeping): Item suggestions work as automatic templates: one tap fills item, category and amount. The Quick add widget opens Add with a category (QuickCategories in SpendlyWidgets.kt), and Calendar's 'Add an expense for this day' fills in the date. Named, pinned templates are the remaining gap.
- **Calendar view of the list** (ezBookkeeping): CalendarScreen.kt: a month grid with each day shaded in four steps by its spend, the selected day's expenses and total, the month total, and 'Add an expense for this day'. The cells show shading rather than printed amounts.
- **Heatmap that one big purchase can't wash out (ezBookkeeping's outlier colour mode)** (ezBookkeeping): heatLevels in InsightsScreen.kt ranks days or time slots by quartile 'so one huge figure doesn't wash the rest out'. Calendar and the Weekly 'When you spend' grid both use it.
- **Month and day totals in the list, search and filters** (ezBookkeeping): ActivityScreen.kt: day headings with day totals, and a heading with the total for each earlier month (of whatever is filtered). Search covers item, payee, category and amount; pills filter by Needs review, Owed, Paid back and each category; a results line reads 'N expenses · ₹X'.
- **Month-over-month comparison and trend chart** (ezBookkeeping): InsightsScreen.kt: the Spent tile with daily average, top category and '₹X more/less than' the month before up to the same day (comparedDays, ComparedDaysTest). Also a six-month or seven-day trend you tap or drag across, and the weekly time-of-day grid.
- **Category ranking and drill-down** (ezBookkeeping): Home's By category tile (top three, shaded with rankShade) and the ring, which opens the leading category. CategoriesScreen ranks every category, and CategoryDetailScreen lists one category's month.
- **Multiple currencies, each expense with its own rate** (ezBookkeeping): Transaction.currency, rate, rateCurrency and rateSource. Rates.onDate fetches the day's rate, and TransactionRepository.settleRates replaces estimates with it. CurrencySheet takes a typed rate (MANUAL). Fx.inDisplay converts for display, and Home lists other currencies ('AED 150.00 ≈ ₹3,844', monthAbroad).
- **Totals never undercount for a missing rate (ezBookkeeping's '+' marker)** (ezBookkeeping): Fx.Bundled in Rates.kt holds a rate for every supported currency, so totals always convert. A CSV row in an unknown currency becomes the display currency and goes to review (CsvBackup.readFile).
- **Quick currency conversion (partly)** (ezBookkeeping): Add expense shows '≈ ₹X in INR' live while a foreign amount is typed, and CurrencySheet shows and edits '1 AED = ₹…'.
- **Leaving reimbursable spending out of the totals** (ezBookkeeping): Sharing in Transaction.kt: a split counts only myShare, 'They'll pay me back' counts until paid, and 'Already paid back' counts nothing. Every total sums Transaction.spend. Home shows '₹X owed to you', and Activity has Owed and Paid back filters with a Paid pill.
- **Hiding amounts on widgets and the lock screen (partly)** (ezBookkeeping): SpendlyPreferences.widgetHideAmounts makes WidgetData show '₹ ••••' and leave amounts out of spoken summaries. SmsNotifier uses VISIBILITY_PRIVATE with a public version that has no amount or payee. Hiding amounts inside the app is listed as a gap.
- **CSV export and import, with the record count** (ezBookkeeping): CsvBackup.write adds a UTF-8 BOM and guards against spreadsheet formulas; CsvBackup.readFile reads it back. The Settings Export row reads 'Save all N as a CSV file'.
- **Clearing all data, and undoable deletes** (ezBookkeeping): SettingsScreen's 'Delete all data' asks for confirmation ('It cannot be undone'). It has no Undo, contrary to the inventory. Deleting a single expense shows an Undo pill for 5 seconds (Navigation.kt, SpendlyViewModel.restoreTransaction).
- **Keeping a half-entered expense (partly)** (ezBookkeeping): AddTransactionScreen keeps the form in rememberSaveable through rotation, a theme change or Android closing the app, and Save writes on the tap, so leaving early never loses a saved expense.
- **Number formats, themes and text size** (ezBookkeeping): formatMoney in Currency.kt groups rupees the Indian way (1,13,511). Themes are Auto, Light, Dark and Black. Layouts adapt to the phone's font size (fontScale handling and TextAutoSize in HomeScreen.kt and InsightsScreen.kt).
- **Choosing what appears on the phone's home screen** (ezBookkeeping): Five Glance widgets (Overview, This week, Recent, Today, Quick add). WidgetSettingsActivity sets the base, transparency, colour style and hidden amounts.
- **Save within thumb reach** (ezBookkeeping): AddTransactionScreen keeps the keypad and Save at the bottom of the screen by design ('within thumb reach'), so ezBookkeeping's button-placement options aren't needed.

## Not a fit for Spendly

- **Cloud sync and shared household ledgers** (MyExpenses, ExpenseOwl, jakubgarfield/expenses, Dime): They need accounts, a server or a cloud service (WebDAV, Dropbox, Drive, Google Sheets, iCloud). Spendly's rules allow no cloud and use the internet only for exchange rates, and it has one user. The part worth having offline, a copy that survives losing the phone, is the automatic backups gap.
- **A web interface on the local network, API tokens, and a way for other apps to add expenses** (MyExpenses, ExpenseOwl, Dime): A web server or token API opens a network door that the privacy rule doesn't allow. An exported intent that adds expenses (MyExpenses' TransactionsContract, Dime's Shortcuts actions) would let any installed app add expenses, on top of the spoofed-SMS risk docs/ecc-review.md already describes. Bank SMS import already captures spending automatically.
- **Sign-in, multiple users, two-factor login and admin tools** (ExpenseOwl, jakubgarfield/expenses): Spendly has one user and no accounts by design. Keeping other people out of the app is covered by the app lock gap.
- **Bank import through FinTS** (MyExpenses): It works only with German banks and needs the network. Spendly's on-device SMS import plays that role for Indian banks.
- **Accounts with balances, net worth, a balance sheet and investment portfolios** (MyExpenses, Dime): That turns an expense tracker into bookkeeping. Spendly sees only debits (credits are skipped), so any balance would be a guess. The parts that matter here are the lighter 'Paid with' and 'not spending' gaps.
- **Savings goals and loan payoff projections with interest** (Dime, MyExpenses): Both mean little without income and accounts. Loan EMIs and reminders about them belong to the bills and subscriptions design.
- **Reconciliation, voiding and archiving** (MyExpenses): SMS import records each bank debit once, and the review and Confirm steps already cover checking them. There's too little data for archiving to help.
- **Encrypting the database with SQLCipher** (MyExpenses): Android's file-based encryption already protects the app's private storage on the phone. SQLCipher adds a native library and a risky migration for little gain over an app lock.
- **Translations into other languages** (Dime, MyExpenses): The only user reads English, and every string is written into the code, so it would be a large job with no benefit today.
- **Onboarding tours, What's new sheets, feature tips and help pages** (Dime, MyExpenses): The only user is the person asking for the features. Empty states already explain the first steps (Home's 'Start tracking' tile).
- **Customisable menus, start screen, fonts, app icons, haptics levels and a cents switch** (MyExpenses, Dime): Spendly's look is a fixed design chosen on purpose (the dark bento direction in CLAUDE.md), and totals already leave out paise.
- **A watch app and keyboard shortcuts** (Dime, jakubgarfield/expenses): There's no watch or desktop keyboard in this person's setup. App shortcuts (a gap) are the phone's equivalent.
- **Months that start on payday** (ExpenseOwl, MyExpenses, Dime): Every screen, the Calendar grid and the widgets work in calendar months (YearMonth throughout SpendlyViewModel), so this touches everything. It's only worth revisiting if pay arrives mid-month.
- **A separate time for when an entry was recorded** (Expenso): Little value. Spendly already keeps the time of spending for today's expenses, and the id shows the order they were entered in. It would cost a migration, and Expenso itself resets this time on every edit.
- **Patterns to avoid** (Expenso, jakubgarfield/expenses): Required notes, lists ordered by when entries were typed, rows edited and deleted by their position, a confirm dialog instead of Undo, a hard-coded '$', failures hidden behind a spinner that never stops, and allowBackup left on. Spendly already avoids all of these.
- **Full accounts, net worth, assets and liabilities** (ezBookkeeping): Every inflow, transfer and balance would have to be entered and kept accurate, which makes a different and much bigger app than a single-user expense tracker. The parts worth having offline are listed as gaps: the bank balance from SMS, and card spending counted properly.
- **Reconciliation statements, balance adjustments, 'move all' and 'clear all' per account, locking entries before the last reconciled time** (ezBookkeeping): All of these need accounts. The bank's own SMS balance is the light version, listed as a gap.
- **Transfers, and the Sankey overview of income through accounts into categories** (ezBookkeeping): Both need income and accounts. The one transfer that matters here, paying the card bill, is covered by the card-spending gap.
- **Locking past transactions (editable range)** (ezBookkeeping): It protects a multi-user server. For one person it only adds friction: edits are deliberate and deletes have Undo.
- **Location on transactions, and map heatmaps** (ezBookkeeping): Map tiles come over the network, which the privacy rule forbids, and it would need the location permission. SMS expenses already name the payee.
- **Per-transaction timezone** (ezBookkeeping): Spendly stores the local clock time at the moment of spending (SmsReceiver converts SMS times with ZoneId.systemDefault()), which is already right on UAE trips. Storing offsets adds complexity for no visible gain.
- **AI receipt and text recognition** (ezBookkeeping): It sends images and personal data to OpenAI, Anthropic, Google or a self-hosted model, which breaks the rule that no request carries user data. On-device OCR libraries would need a privacy audit, and SMS already captures most spending.
- **Insights Explorer (query builder, about 28 chart types, statistical metrics, AI chart code)** (ezBookkeeping): A desktop power-user tool, too heavy for a phone app with one user. Its batch re-categorising is taken up in the payee-rules gap.
- **Customisable home dashboard (widget list, per-widget colours, layouts as JSON)** (ezBookkeeping): Home's bento grid is a deliberate fixed design (the design decisions in CLAUDE.md). The five home-screen widgets already let the user choose what sits on the phone's home screen.
- **Account security and sessions (2FA, OIDC, email verification, login limits, session list)** (ezBookkeeping): Logins for a multi-user server. Spendly has no accounts; the app-lock gap covers local protection.
- **API and MCP tokens, and the agent skill** (ezBookkeeping): They open the ledger to network clients, which conflicts with the rule against network access.
- **Settings sync across devices** (ezBookkeeping): It needs a server account. CSV export is how data moves between phones.
- **PWA install and cache control** (ezBookkeeping): Specific to web apps; Spendly is native.
- **Batch-add grid (desktop)** (ezBookkeeping): Catching up is already handled by Scan past SMS (90 days) and Calendar's 'Add an expense for this day'.
- **Import from about 20 app and bank formats (Alipay, WeChat Pay, Feidee, JD.com, GnuCash, Firefly III, Beancount, OFX, QIF, MT940, Camt) and custom JavaScript parsers** (ezBookkeeping): These formats aren't used by an Indian UPI user. A generic statement import with column mapping is listed as a weak gap.
- **28 languages, alternate calendars, numeral systems, swapped expense and income colours** (ezBookkeeping): There is one English-speaking user, and Indian digit grouping is already done (formatMoney).
- **Fiscal year and first day of the week settings** (ezBookkeeping): Calendar's Sunday-first grid matches Indian wall calendars, and Weekly is a rolling last 7 days. India's April-to-March fiscal year matters for tax filing, not for daily spending.
- **Chart colour schemes, colour picker with eyedropper, uploaded custom icons, animation switch** (ezBookkeeping): They conflict with the curated one-emerald design system. Animations already follow the system animation setting.
- **Draft auto-save after closing the form** (ezBookkeeping): An entry is only a few fields. rememberSaveable already keeps the form through rotation or Android closing the app, and Save writes on the tap.
- **Paste an amount from the clipboard** (ezBookkeeping): Amounts arrive by SMS, so there is rarely anything to paste.
- **Swipe actions on rows (duplicate, edit, delete)** (ezBookkeeping): Rows already have inline Confirm and Paid pills, and delete lives in the edit screen with Undo. Swiping to delete invites accidents. Duplicate is part of the favourites gap.
- **Save button placement options** (ezBookkeeping): Save already sits at the bottom within thumb reach, by design.
- **Export to TSV, Markdown or Mermaid, and exporting chart data** (ezBookkeeping): The CSV export (with a BOM and a formula guard) already opens in any spreadsheet.
- **Hiding and drag-reordering lists, 'Show hidden'** (ezBookkeeping): Spendly has no user-managed lists of accounts, templates or tags to hide or reorder.
- **Confirming destructive actions with a password or by retyping a name** (ezBookkeeping): There is no password. A confirmation dialog, plus Undo for single deletes, covers it.

## How they handle recurring payments

None of the five has a subscription record, a free-trial end date or a 'cancel by' reminder. What they have is recurring entries, and two of them also warn before a charge.

Expenso: nothing. It has one table and no notification, alarm or WorkManager code. Feature request #158 (one saved item with a dated history, for monthly expenses that repeat) was never built. Its Insurance and Saving & Debts tags are its only nod to fixed bills.

jakubgarfield/expenses: nothing in the app. The README sends you to Zapier, where a monthly schedule adds a fixed row to the sheet. The app can't tell those rows apart, can't pause, skip or end them, and never warns before one.

MyExpenses: templates plus plans. A template is a complete transaction, and its plan is a repeat rule (an RRULE) stored as an event in a private calendar on the phone, which needs the calendar permission. Plans can be one-time, daily, weekly, monthly, on the last day of the month (BYSETPOS=-1), yearly or custom. A daily WorkManager job (PlanExecutor) looks 30 days ahead:
- An automatic plan posts the transaction dated on the due day and notifies you.
- A manual plan posts a notification that can't be swiped away, with Cancel, Edit and Apply.
- Each plan can act 0 to 30 days early, so a manual plan doubles as a 'renews in N days' warning, and a one-time manual plan works as a dated reminder.
- Each occurrence is keyed as year × 1000 + day of year in planinstance_transaction (a transaction id means applied, null means skipped), so nothing is applied twice.
- A planner lists this month's and next month's occurrences so several can be applied at once, and each plan has a month calendar to skip or reset one occurrence.
- The nearest thing to a cancel reminder is its licence-expiry prompt: in the last 7 days, a dialog at most once a day says it expires in N days, tomorrow or today.
It lacks a subscription list, a monthly cost total, trial or cancel-by dates, price-change tracking and detection of repeating charges.

ExpenseOwl: recurring rules stored with the ledger. A rule has a name, amount, currency, category, start date, interval (daily, every N days, weekly, monthly, quarterly or yearly), an optional end date, a pause flag and a lastGeneratedDate cursor.
- Occurrences are always counted from the original start date, so the 31st goes Jan 31, Feb 28, Mar 31. Each is keyed 'ruleId|date' and posted on or after its due day, never early, with missed ones filled in.
- Editing asks whether to change only this one, this and future ones, or all. Pausing keeps history, resuming restarts from a new date, and deleting keeps history unless you tick otherwise.
- Tiles show 'Expenses per month' as monthly equivalents: yearly ÷ 12, quarterly ÷ 3, weekly × 52/12, daily × 365/12, every N days × 365/12/N. A Next column shows a date, Ended or Paused.
- The Overview's Regular tab works as a subscription finder. It lists items with the same name and category in at least max(2, ⌈live × 4/6⌉) of the last 6 complete cycles, where live is how many of those cycles fall after the first entry. It shows each item's average monthly cost and a repeat icon when a rule already covers it.
- The Unusual flags ignore entries made by rules.
There are no notifications at all, and an end date simply stops posting without a word.

Dime: the schedule sits on the newest occurrence of an ordinary transaction: daily, weekly, monthly, or every N (2 to 30) days, weeks or months, where every 12 months shows as yearly. On launch it logs every occurrence that has come due.
- The Log opens with an Upcoming section (the next charge of each series plus future-dated entries, with a net total). There are Recurring and Upcoming filters, and Stop Recurring is in the long-press menu and on swipe.
- Upcoming Charges notifications warn 0 to 7 days ahead: one lead time for everything, 1 day by default, at 8 AM, 8 PM or a set time.
- The scheduler clears every pending notification and rebuilds them from current data: on launch, on returning to the app, when a setting changes, and 1.5 s after any change to transactions or accounts. It schedules up to 60 one-off reminders covering the next 62 days, with an id per transaction and day, and skips income and transfers. Titles say due today, tomorrow or in N days, with the amount.
- A Daily Check-in nudge and monthly reminders for goals and debts use the same scheduler.
- The Insights Recurring card shows the monthly cost (daily × 30.4375 ÷ N, weekly × 30.4375 ÷ 7 ÷ N, monthly ÷ N), the yearly total and the next three charges. The forecast adds charges still scheduled instead of extrapolating them.
It lacks trial or cancel-by dates, a lead time per item, pause, end dates, price history and an active or cancelled status.

What this means for Spendly's design, from its code:
- AutoPay pre-debit notices are discarded today. SmsParser's UPCOMING_DEBIT drops 'will be debited ... towards Netflix AutoPay mandate' (SmsParserTest.parseUpcomingDebit_returnsNull). Indian banks typically send these about a day before a UPI AutoPay or card e-mandate charge, naming the merchant, the amount and the date. They are the best offline 'renews tomorrow' signal available.
- The charge itself usually arrives as a debit SMS, so posting expected charges automatically, as all three apps do, would count each one twice. Matching an expected charge to the SMS debit (same payee and amount within a few days) avoids that. Card-billed subscriptions never arrive, because SmsParser skips card alerts, so for those the expected entry has to stand in.
- Category.SUBSCRIPTIONS and SmsParser's keyword list (netflix, spotify, hotstar, jiocinema, sonyliv, zee5, youtube premium, prime video, amazon prime, apple.com/bill, google one, icloud, disney, patreon), together with payee names, give an ExpenseOwl-style Regular finder something to work on across months of SMS history.
- Spendly's code schedules nothing yet, but WorkManager already ships in the APK through Glance (androidx.glance.session.SessionWorker). The built manifest already includes RECEIVE_BOOT_COMPLETED, WAKE_LOCK, ACCESS_NETWORK_STATE and FOREGROUND_SERVICE from it. The README's privacy section lists only the SMS and notification permissions, so it misses these.
- Notifications: there is one channel ('sms_expenses' in SmsNotifier). POST_NOTIFICATIONS is requested only together with SMS reading (in Settings, or at launch through SmsNotifier.needsPermission), and CLAUDE.md limits its use to SmsNotifier. Reminders therefore need their own channel, their own permission request and an update to CLAUDE.md.
- Add expense doesn't allow future dates (SelectableDates), so upcoming entries can't be typed in today.
- Work out each date from the start, as ExpenseOwl does (start.plusMonths(n)). Chaining plusMonths drifts: Jan 31, Feb 28, Mar 28.
- Key each occurrence by rule and date, the way smsKey is unique, so a reminder or a match can't fire twice.
- Dime's approach of rebuilding every reminder from data is simpler than tracking individual alarms.

ezBookkeeping: ezBookkeeping has scheduled (auto-posting) transactions, but no subscription concept, no reminders and no notifications of any kind. I checked: nothing in src uses notifications, and 'Subscriptions' exists only as a preset expense category (src/consts/category.ts:170, under Entertainment).

HOW IT WORKS
- Data model (pkg/models/transaction_template.go): a schedule is a transaction_template row with TemplateType 2; type 1 is a plain quick-add template. It carries the normal fields (type, category, account, amount, tags, description) plus the schedule fields below.
  - ScheduledFrequencyType: 0 none (paused), 1 weekly, 2 monthly, 3 daily, 4 yearly, 5 every N days.
  - ScheduledFrequency, a comma list whose values depend on the type: weekdays 0-6; month days 1-28 plus -1, -2 and -3 for the last, 2nd-last and 3rd-last day (resolved against the month's length, so a bill on the 31st never skips a short month); yearly dates as month*100+day (no 29 Feb); every N days takes a single N from 1 to 180 and needs a start date.
  - Optional ScheduledStartTime and ScheduledEndTime, an IANA timezone, and ScheduledAt (the UTC minute that equals local midnight).
  - Status is worked out on read: Active, Disabled (frequency none) or Expired (end date passed). The API adds NextScheduledTime, found by searching up to 8 years ahead.
- Posting is entirely server-side. A 15-minute gocron job (CreateScheduledTransactionJob in pkg/cron/cron_jobs.go) calls CreateScheduledTransactions (pkg/services/transactions.go). That inserts an ordinary transaction for the full amount at 00:00 local time, with ScheduledCreated=true.
- What that means in practice:
  - No catch-up: a missed window is only logged.
  - No 'due, confirm when paid' state, and no skipping a single occurrence.
  - No link from a schedule to the rows it created.
  - ScheduledCreated never reaches the UI, so auto-posted rows look like manual ones.
  - An end date silently stops posting. Nothing warns before a charge, a trial ending or a cancel-by date, and there is no monthly or yearly total of recurring costs.
- UI: Settings > Scheduled Transactions (src/views/mobile/schedules/ListPage.vue).
  - The title switches between Active, Disabled and Expired.
  - Rows give the frequency in words ('Every 1st, last day of month', 'Every 30 days') and 'Next posting: <date>'. Swipe for Edit or Delete; long-press to reorder or hide.
  - A calendar view (src/components/common/ScheduledTransactionCalendar.vue) puts names on the days they post, shows '+N more' on busy days and dims past days. It covers only now to the end of the month and also works as a home widget.
  - Editing reuses the transaction editor with Frequency, Start date, End date and Timezone rows. ScheduleFrequencySheet.vue has types on the left and checkbox values on the right.
  - A schedule can't be made from an existing transaction.

WORTH BORROWING
- The frequency model: a type plus a list of values, negative month days, every N days with a start date, and optional start and end dates. 'Every N days' suits Indian prepaid mobile plans (28, 56 or 84 days), and yearly suits annual plans.
- The next-date calculation, pausing instead of deleting, the frequency line in plain words, and the month calendar of upcoming charges.

SPENDLY HOOKS FOUND IN THE CODE
- There is already a Subscriptions category: Category.SUBSCRIPTIONS ('Subs'), with keywords in SmsParser.CATEGORY_KEYWORDS (netflix, spotify, hotstar, jiocinema, sonyliv, zee5, youtube premium, prime video, amazon prime, apple.com/bill, google one, icloud, disney, patreon, subscription).
- SmsParser.UPCOMING_DEBIT already recognises the bank's pre-debit notices and throws them away, e.g. 'Rs 199.00 will be debited from your A/c ... towards Netflix AutoPay mandate' (test parseUpcomingDebit_returnsNull). That discarded message is a free 'charge coming' signal and a source for the list of active mandates.
- SMS debits already arrive on their own, so ezBookkeeping-style auto-posting would double count anything paid from the bank account. A subscription charge should stay 'due' until it is matched to an SMS expense (payee, amount within a tolerance, a date window) or confirmed by hand. Any row Spendly creates itself needs a visible mark; it could reuse NEEDS_REVIEW and Home's 'N to check' chip.
- WorkManager is already in the APK through Glance. The merged release manifest has WorkManagerInitializer, SystemJobService, RescheduleReceiver and RECEIVE_BOOT_COMPLETED, so a daily check needs no new dependency.
- One UI puts apps that aren't opened for a while to sleep, which delays background work. So also run the check when the app opens, the way rescanSmsIfNeeded does, to catch up on missed days. Avoid exact alarms, which need special access.
- POST_NOTIFICATIONS is already declared, but CLAUDE.md and the README limit it to the SMS-expense alert, and SmsNotifier.needsPermission asks only once SMS reading is allowed. Reminders need that wording and a separate way to ask for the permission. Copy SmsNotifier's VISIBILITY_PRIVATE plus public version, so amounts stay off the lock screen.
- Sharing.myShare already covers a family plan where only the user's share counts. Per-expense currency and rates already cover subscriptions billed in USD or AED.

## Licences

Ideas, features and UI patterns aren't protected by copyright, so building any of these in Spendly's own code from the descriptions above carries no obligation. Copying code is different:
- Expenso: Apache-2.0. Copied code would need the licence text, the original notices and a note of what changed; there is no NOTICE file. Its icons come from tablericons, which is MIT. Its two Lottie animations have no stated licence, so don't reuse them. Its old Views and Fragments code isn't worth copying anyway.
- MyExpenses: GPL-3.0-or-later. Copying any of its code, or translating it closely, would oblige Spendly to publish all of its source under GPLv3 once Spendly is distributed, and the README's APK download on GitHub Releases counts as distribution. There are exceptions: about 99 files derived from Android's own source are Apache-2.0 and can be reused with attribution, for example the EventRecurrence RRULE parser and its formatter. The Financisto-derived CalculatorInput, QifParser and WhereFilter are GPL. Don't reuse the My Expenses name or artwork.
- jakubgarfield/expenses: MIT. It's JavaScript, so take ideas only.
- ExpenseOwl: MIT. Its median-and-spread outlier test, its Regular finder and its recurrence stepping can be ported, as long as a close translation keeps the MIT notice; a line on an open-source licences screen would do.
- Dime: GPL-3.0, and that includes its Kotlin and Compose Android port in android/. That port is the tempting one because it uses Spendly's own stack, so read it only for behaviour and write the code fresh. Its bundled fonts are under the separate SIL Open Font License. Its Sentry crash reporting is ruled out by Spendly's no-analytics rule.

ezBookkeeping is MIT.

